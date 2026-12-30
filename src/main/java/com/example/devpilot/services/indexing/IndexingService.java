package com.example.devpilot.services.indexing;

import com.example.devpilot.Entity.IndexStatus;
import com.example.devpilot.Entity.Repository;
import com.example.devpilot.Exceptions.BadRequestException;
import com.example.devpilot.Exceptions.ResourceNotFoundException;
import com.example.devpilot.Repository.RepositoryRepository;
import com.example.devpilot.services.Github.GithubApiClient;
import com.example.devpilot.services.UserService;
import com.example.devpilot.services.ai.RagSettings;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.document.Document;
import org.springframework.ai.vectorstore.VectorStore;
import org.springframework.ai.vectorstore.filter.FilterExpressionBuilder;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;

/**
 * Indexes a GitHub repo for RAG: list files → chunk → embed → store in pgvector.
 *
 * <p>See also {@link CodeFileFilter} (which files) and {@link CodeChunker} (how to split them).
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class IndexingService {

    private static final int VECTOR_BATCH_SIZE = 128;
    private static final int FILE_FETCH_BATCH_SIZE = 8;
    private static final int PROGRESS_EVERY_N_FILES = 25;

    private final RepositoryRepository repositoryRepository;
    private final UserService userService;
    private final GithubApiClient gitHubApiClient;
    private final CodeFileFilter fileFilter;
    private final CodeChunker codeChunker;
    private final VectorStore vectorStore;
    @Qualifier("githubFetchExecutor")
    private final Executor githubFetchExecutor;

    @Value("${app.indexing.max-file-bytes:102400}")
    private long maxFileBytes;

    @Transactional
    public Repository startIndexing(UUID repoId, UUID userId) {
        Repository repo = repositoryRepository.findByIdAndUserId(repoId, userId)
                .orElseThrow(() -> new ResourceNotFoundException("Repository not found"));

        if (repo.getIndexStatus() == IndexStatus.INDEXING) {
            throw new BadRequestException("Repository is already being indexed");
        }

        repo.setIndexStatus(IndexStatus.INDEXING);
        repo.setFilesProcessed(0);
        repo.setFilesTotal(0);
        repo.setChunkCount(0);
        repo.setErrorMessage(null);
        repo.setUpdatedAt(Instant.now());
        return repositoryRepository.save(repo);
    }

    @Async("indexingExecutor")
    public void indexAsync(UUID repoId, UUID userId) {
        try {
            doIndex(repoId, userId);
        } catch (Exception ex) {
            log.error("Indexing failed for repo {}", repoId, ex);
            markFailed(repoId, ex.getMessage());
        }
    }

    private void doIndex(UUID repoId, UUID userId) {
        Repository repo = repositoryRepository.findById(repoId)
                .orElseThrow(() -> new ResourceNotFoundException("Repository not found"));
        String token = userService.decryptAccessToken(userService.requiredById(userId));

        deleteExistingVectors(repoId.toString());

        Map<String, Object> tree = gitHubApiClient.getRepoTree(
                token, repo.getOwner(), repo.getName(), repo.getDefaultBranch());
        List<String> filePaths = listIndexableFiles(tree);

        updateProgress(repoId, filePaths.size(), 0, 0, IndexStatus.INDEXING, null);

        List<Document> batch = new ArrayList<>();
        int processed = 0;
        int totalChunks = 0;

        for (int start = 0; start < filePaths.size(); start += FILE_FETCH_BATCH_SIZE) {
            List<String> paths = filePaths.subList(start,
                    Math.min(start + FILE_FETCH_BATCH_SIZE, filePaths.size()));
            List<CompletableFuture<FileChunks>> futures = paths.stream()
                    .map(path -> CompletableFuture.supplyAsync(() -> fetchAndChunk(
                            token, repo, repoId, path), githubFetchExecutor))
                    .toList();

            for (CompletableFuture<FileChunks> future : futures) {
                FileChunks result = future.join();
                if (result.error() != null) {
                    log.warn("Skipping file {} in {}: {}", result.path(), repo.getFullName(),
                            result.error().getMessage());
                } else {
                    batch.addAll(result.chunks());
                    totalChunks += result.chunks().size();
                    while (batch.size() >= VECTOR_BATCH_SIZE) {
                        vectorStore.add(new ArrayList<>(batch.subList(0, VECTOR_BATCH_SIZE)));
                        batch.subList(0, VECTOR_BATCH_SIZE).clear();
                    }
                }

                processed++;
                if (processed % PROGRESS_EVERY_N_FILES == 0 || processed == filePaths.size()) {
                    updateProgress(repoId, filePaths.size(), processed, totalChunks,
                            IndexStatus.INDEXING, null);
                }
            }
        }

        if (!batch.isEmpty()) {
            vectorStore.add(batch);
        }

        markReady(repoId, filePaths.size(), processed, totalChunks, repo.getFullName());
    }

    private FileChunks fetchAndChunk(String token, Repository repo, UUID repoId, String path) {
        try {
            String content = gitHubApiClient.getFileContent(
                    token, repo.getOwner(), repo.getName(), path);
            return new FileChunks(path, codeChunker.chunkFile(repoId.toString(), path, content), null);
        } catch (Exception ex) {
            return new FileChunks(path, List.of(), ex);
        }
    }

    private record FileChunks(String path, List<Document> chunks, Exception error) {}

    /** GitHub tree API → paths of source files we want to embed. */
    @SuppressWarnings("unchecked")
    private List<String> listIndexableFiles(Map<String, Object> tree) {
        if (tree == null || tree.get("tree") == null) {
            return List.of();
        }

        List<Map<String, Object>> entries = (List<Map<String, Object>>) tree.get("tree");
        return entries.stream()
                .filter(entry -> "blob".equals(String.valueOf(entry.get("type"))))
                .filter(entry -> {
                    String path = String.valueOf(entry.get("path"));
                    long size = entry.get("size") instanceof Number n ? n.longValue() : 0L;
                    return fileFilter.isEligible(path, size, maxFileBytes);
                })
                .map(entry -> String.valueOf(entry.get("path")))
                .toList();
    }

    private void deleteExistingVectors(String repoId) {
        try {
            var filter = new FilterExpressionBuilder().eq(RagSettings.METADATA_REPO_ID, repoId).build();
            vectorStore.delete(filter);
        } catch (Exception ex) {
            log.warn("Could not delete existing vectors for repo {}: {}", repoId, ex.getMessage());
        }
    }

    @Transactional
    protected void updateProgress(
            UUID repoId,
            int total,
            int processed,
            int chunks,
            IndexStatus status,
            String error) {
        repositoryRepository.findById(repoId).ifPresent(repo -> {
            repo.setFilesTotal(total);
            repo.setFilesProcessed(processed);
            repo.setChunkCount(chunks);
            repo.setIndexStatus(status);
            repo.setErrorMessage(error);
            repo.setUpdatedAt(Instant.now());
            repositoryRepository.save(repo);
        });
    }

    @Transactional
    protected void markReady(UUID repoId, int totalFiles, int processedFiles, int totalChunks, String fullName) {
        repositoryRepository.findById(repoId).ifPresent(repo -> {
            repo.setIndexStatus(IndexStatus.READY);
            repo.setFilesTotal(totalFiles);
            repo.setFilesProcessed(processedFiles);
            repo.setChunkCount(totalChunks);
            repo.setIndexedAt(Instant.now());
            repo.setErrorMessage(null);
            repo.setUpdatedAt(Instant.now());
            repositoryRepository.save(repo);
        });
        log.info("Indexed {} files ({} chunks) for {}", processedFiles, totalChunks, fullName);
    }

    @Transactional
    protected void markFailed(UUID repoId, String message) {
        repositoryRepository.findById(repoId).ifPresent(repo -> {
            repo.setIndexStatus(IndexStatus.FAILED);
            repo.setErrorMessage(message != null && message.length() > 2000
                    ? message.substring(0, 2000)
                    : message);
            repo.setUpdatedAt(Instant.now());
            repositoryRepository.save(repo);
        });
    }
}
