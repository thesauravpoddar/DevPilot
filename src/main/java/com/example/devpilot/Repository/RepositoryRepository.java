package com.example.devpilot.Repository;

import com.example.devpilot.Entity.Repository;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

/// this is the repository interface for the GitHub repos
public interface RepositoryRepository extends JpaRepository<Repository, UUID> {
    List<Repository> findByUserIdOrderByFullNameAsc(UUID userId);

    Optional<Repository> findByIdAndUserId(UUID repoId, UUID userId);

    @Query("select r from Repository r where r.userId = :userId and r.githubRepoId = :githubRepoId")
    Optional<Repository> findByUserIdAndGithubRepoId(
            @Param("userId") UUID userId,
            @Param("githubRepoId") Long githubRepoId);
}
