package com.github.accessreport.service;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.stream.Collectors;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.reactive.function.client.WebClient;
import org.springframework.web.reactive.function.client.WebClientResponseException;

import com.github.accessreport.config.GitHubConfig.GitHubProperties;
import com.github.accessreport.exception.GitHubApiException;
import com.github.accessreport.model.AccessReport;
import com.github.accessreport.model.Collaborator;
import com.github.accessreport.model.GitHubRepository;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;
import reactor.util.function.Tuples;

/**
 * Core service that orchestrates all GitHub API calls and assembles
 * the final access report.
 *
 * <h3>Scaling Strategy</h3>
 * <ul>
 *   <li>Repositories and collaborators are fetched with full pagination
 *       (100 items/page) to handle large orgs.</li>
 *   <li>Collaborator fetches for all repositories run <em>in parallel</em>
 *       (bounded by {@code maxConcurrency}) rather than sequentially,
 *       cutting total latency from O(repos) to roughly O(repos / concurrency).</li>
 *   <li>Each paginated call returns a {@code Flux} that automatically
 *       recurses to the next page when a full page is received.</li>
 * </ul>
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class GitHubService {

    private final WebClient gitHubWebClient;
    private final GitHubProperties props;

    // -------------------------------------------------------------------------
    // Public API
    // -------------------------------------------------------------------------

    /**
     * Generates an access report for the given GitHub organization.
     *
     * @param org the GitHub organization login (e.g. "my-company")
     * @return a {@link Mono} emitting the fully assembled {@link AccessReport}
     */
    public Mono<AccessReport> generateReport(String org) {
        log.info("Starting access report generation for org: {}", org);

        return fetchAllRepositories(org)
                .collectList()
                .flatMap(repos -> {
                    log.info("Found {} repositories in org '{}'", repos.size(), org);
                    return buildUserAccessMap(org, repos)
                            .map(userAccessMap -> buildReport(org, repos.size(), userAccessMap));
                });
    }

    // -------------------------------------------------------------------------
    // Repository Fetching
    // -------------------------------------------------------------------------

    /**
     * Returns a {@code Flux} of all repositories in the org, handling pagination.
     * Pagination stops when a page returns fewer than {@code perPage} items.
     */
    private Flux<GitHubRepository> fetchAllRepositories(String org) {
        return fetchRepositoriesPage(org, 1);
    }

    private Flux<GitHubRepository> fetchRepositoriesPage(String org, int page) {
        log.debug("Fetching repositories for org '{}', page {}", org, page);
        return gitHubWebClient.get()
                .uri(uriBuilder -> uriBuilder
                        .path("/orgs/{org}/repos")
                        .queryParam("type", "all")          // include forks, private, public
                        .queryParam("per_page", props.getPerPage())
                        .queryParam("page", page)
                        .build(org))
                .retrieve()
                .bodyToFlux(GitHubRepository.class)
                .collectList()
                .flatMapMany(repos -> {
                    if (repos.size() == props.getPerPage()) {
                        // Full page received — there may be more
                        return Flux.fromIterable(repos)
                                   .concatWith(fetchRepositoriesPage(org, page + 1));
                    }
                    // Partial page — this is the last page
                    return Flux.fromIterable(repos);
                })
                .onErrorMap(WebClientResponseException.class, ex ->
                        mapWebClientException("fetching repositories for org: " + org, ex));
    }

    // -------------------------------------------------------------------------
    // Collaborator Fetching
    // -------------------------------------------------------------------------

    /**
     * Returns a {@code Flux} of all collaborators for one repository,
     * handling pagination.
     *
     * Fetches with {@code affiliation=all} to include direct collaborators,
     * organization members, and team members.
     */
    private Flux<Collaborator> fetchAllCollaborators(String org, String repo) {
        return fetchCollaboratorsPage(org, repo, 1);
    }

    private Flux<Collaborator> fetchCollaboratorsPage(String org, String repo, int page) {
        log.debug("Fetching collaborators for {}/{}, page {}", org, repo, page);
        return gitHubWebClient.get()
                .uri(uriBuilder -> uriBuilder
                        .path("/repos/{org}/{repo}/collaborators")
                        .queryParam("affiliation", "all")
                        .queryParam("per_page", props.getPerPage())
                        .queryParam("page", page)
                        .build(org, repo))
                .retrieve()
                .bodyToFlux(Collaborator.class)
                .collectList()
                .flatMapMany(collabs -> {
                    if (collabs.size() == props.getPerPage()) {
                        return Flux.fromIterable(collabs)
                                   .concatWith(fetchCollaboratorsPage(org, repo, page + 1));
                    }
                    return Flux.fromIterable(collabs);
                })
                .onErrorResume(WebClientResponseException.class, ex -> {
                    // 403 on a specific repo means the token lacks admin rights for it
                    // — log a warning and continue rather than failing the entire report
                    if (ex.getStatusCode() == HttpStatus.FORBIDDEN) {
                        log.warn("No admin access to collaborators for {}/{} — skipping", org, repo);
                        return Flux.empty();
                    }
                    return Flux.error(mapWebClientException(
                            "fetching collaborators for " + org + "/" + repo, ex));
                });
    }

    // -------------------------------------------------------------------------
    // Report Assembly
    // -------------------------------------------------------------------------

    /**
     * Builds a map of username → list of RepoAccess entries.
     *
     * All repository collaborator fetches run concurrently (bounded by maxConcurrency).
     * Results are grouped by username on the client side, avoiding an extra API round-trip.
     */
    private Mono<Map<String, List<AccessReport.RepoAccess>>> buildUserAccessMap(
            String org, List<GitHubRepository> repos) {

        // Each repo fetch emits (username, RepoAccess) pairs.
        // flatMap with concurrency limit runs up to maxConcurrency repo fetches in parallel.
        return Flux.fromIterable(repos)
                .flatMap(repo ->
                    fetchAllCollaborators(org, repo.getName())
                        .map(collab -> Tuples.of(
                                collab.getLogin(),
                                AccessReport.RepoAccess.builder()
                                        .repository(repo.getName())
                                        .permission(collab.effectivePermission())
                                        .privateRepo(repo.isPrivateRepo())
                                        .build()
                        )),
                    props.getMaxConcurrency()   // ← parallel bound
                )
                // Collect all (username, RepoAccess) pairs and group by username.
                // TreeMap keeps usernames alphabetically sorted in the output.
                .collectMultimap(tuple -> tuple.getT1(), tuple -> tuple.getT2())
                .map(multimap -> {
                    Map<String, List<AccessReport.RepoAccess>> sorted = new TreeMap<>();
                    multimap.forEach((user, accesses) -> {
                        List<AccessReport.RepoAccess> sortedAccesses = accesses.stream()
                                .sorted((a, b) -> a.getRepository().compareTo(b.getRepository()))
                                .collect(Collectors.toCollection(ArrayList::new));
                        sorted.put(user, sortedAccesses);
                    });
                    return sorted;
                });
    }

    private AccessReport buildReport(
            String org,
            int totalRepos,
            Map<String, List<AccessReport.RepoAccess>> userAccessMap) {

        return AccessReport.builder()
                .organization(org)
                .generatedAt(Instant.now())
                .summary(AccessReport.Summary.builder()
                        .totalRepositories(totalRepos)
                        .totalUsersWithAccess(userAccessMap.size())
                        .build())
                .userAccessMap(userAccessMap)
                .build();
    }

    // -------------------------------------------------------------------------
    // Error Mapping
    // -------------------------------------------------------------------------

    private GitHubApiException mapWebClientException(
            String context, WebClientResponseException ex) {
        String message = String.format(
                "GitHub API error while %s — HTTP %d: %s",
                context, ex.getStatusCode().value(), ex.getMessage());
        return new GitHubApiException(message, HttpStatus.valueOf(ex.getStatusCode().value()));
    }
}
