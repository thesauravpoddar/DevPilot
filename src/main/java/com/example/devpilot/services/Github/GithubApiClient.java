package com.example.devpilot.services.Github;

import org.springframework.core.ParameterizedTypeReference;
import org.springframework.http.HttpHeaders;
import org.springframework.stereotype.Service;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.client.RestClient;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

@Service
@RestController
public class GithubApiClient {

    private static final String API_BASE = "https://api.github.com";
    private static final ParameterizedTypeReference<List<Map<String, Object>>> LIST_MAP =
            new ParameterizedTypeReference<>() {
            };
    private static final ParameterizedTypeReference<Map<String, Object>> MAP =
            new ParameterizedTypeReference<>() {
            };

    private RestClient client(String accessToken) {
        return RestClient.builder()
                .baseUrl(API_BASE)
                .defaultHeader(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken)
                .defaultHeader(HttpHeaders.ACCEPT, "application/vnd.github+json")
                .defaultHeader("X-GitHub-Api-Version", "2022-11-28")
                .defaultHeader(HttpHeaders.USER_AGENT, "DevPilot")
                .build();
    }

    public List<Map<String, Object>> listUserRepos(String accessToken) {
        int page = 1;
        List<Map<String, Object>> repos = new ArrayList<>();

        while (page <= 10) {

            final int currentPage = page;
            // client is the middleman that talks to GitHub api on our behalf and gets the repositories of the user.It uses the access token to authenticate the request and fetch the user's repositories from GitHub's API.The response is then stored in the pageRepos variable, which is a list of maps containing repository information.
            List<Map<String, Object>> pageRepos = client(accessToken)
                    // .get() is used to make a GET request to the GitHub API to retrieve the user's repositories. It constructs the request URL with query parameters for pagination and sorting, and then retrieves the response body as a list of maps containing repository information.
                    .get()
                    .uri(uriBuilder -> uriBuilder
                            .path("/user/repos")
                            .queryParam("affiliation", "owner,collaborator,organization_member")
                            .queryParam("sort", "updated")
                            .queryParam("per_page", 100)
                            .queryParam("page", currentPage)
                            .build())
                    .retrieve()
                    .body(LIST_MAP);

            if (pageRepos == null || pageRepos.isEmpty()) {
                break;
            }
            repos.addAll(pageRepos);
            if (pageRepos.size() < 100) {
                break;
            }

            page++;
        }
        return repos;
    }

    public String getFileContent(String accessToken, String owner, String repo, String path) {
        Map<String, Object> map =
                client(accessToken)
                        .get()
                        .uri("/repos/{owner}/{repo}/contents/{path}", owner, repo, path)
                        .retrieve()
                        .body(MAP);

        if (map == null) {
            return null;
        }
        Object encoding = map.get("encoding");
        Object content = map.get("content");
        if (content == null) {
            return null;
        }
        if ("base64".equals(String.valueOf(encoding))) {
            String raw = String.valueOf(content).replaceAll("\\s", "");
            return new String(java.util.Base64.getDecoder().decode(raw), StandardCharsets.UTF_8);
        }
        return String.valueOf(content);
    }

    public Map<String, Object> getRepoTree(String accessToken, String owner, String repo, String branch) {
        return client(accessToken)
                .get()
                .uri(
                        "/repos/{owner}/{repo}/git/trees/{branch}?recursive=1", owner, repo, branch
                ).retrieve()
                .body(MAP);
    }
}
