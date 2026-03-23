package com.github.accessreport.controller;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.github.accessreport.model.AccessReport;
import com.github.accessreport.service.GitHubService;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import reactor.core.publisher.Mono;

/**
 * REST controller exposing the GitHub access report endpoint.
 *
 * <h3>Endpoint</h3>
 * <pre>
 *   GET /api/report?org={orgName}
 * </pre>
 *
 * <h3>Example</h3>
 * <pre>
 *   curl http://localhost:8080/api/report?org=my-github-org
 * </pre>
 */
@RestController
@RequestMapping("/api")
@RequiredArgsConstructor
@Slf4j
public class AccessReportController {

    private final GitHubService gitHubService;

    /**
     * Generates and returns a JSON access report for the given GitHub organization.
     *
     * @param org the GitHub organization login name (required)
     * @return {@code 200 OK} with an {@link AccessReport} body, or an error response
     */
    @GetMapping("/report")
    public Mono<ResponseEntity<AccessReport>> getAccessReport(
            @RequestParam(name = "org") String org) {

        if (org == null || org.isBlank()) {
            return Mono.error(new IllegalArgumentException(
                    "'org' query parameter must not be blank"));
        }

        log.info("Received access report request for org: '{}'", org);

        return gitHubService.generateReport(org.trim())
                .map(ResponseEntity::ok);
    }
}
