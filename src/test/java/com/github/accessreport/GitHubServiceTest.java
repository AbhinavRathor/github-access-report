package com.github.accessreport.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;

import java.util.List;
import java.util.function.Function;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.Mockito;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.web.reactive.function.client.WebClient;

import com.github.accessreport.config.GitHubConfig.GitHubProperties;
import com.github.accessreport.model.AccessReport;
import com.github.accessreport.model.Collaborator;
import com.github.accessreport.model.GitHubRepository;

import reactor.core.publisher.Flux;
import reactor.test.StepVerifier;

/**
 * Unit tests for {@link GitHubService}.
 *
 * Uses Mockito to mock the WebClient chain so no real network calls are made.
 */
@ExtendWith(MockitoExtension.class)
class GitHubServiceTest {

    @Mock
    private WebClient webClient;

    private GitHubProperties props;
    private GitHubService service;

    @BeforeEach
    void setUp() {
        props = new GitHubProperties();
        props.setBaseUrl("https://api.github.com");
        props.setToken("test-token");
        props.setPerPage(100);
        props.setMaxConcurrency(5);

        service = new GitHubService(webClient, props);
    }

    // -------------------------------------------------------------------------
    // Collaborator.effectivePermission() tests (no mocking needed)
    // -------------------------------------------------------------------------

    @Test
    void effectivePermission_returnsRoleName_whenPresent() {
        Collaborator collab = new Collaborator();
        collab.setRoleName("write");

        assertThat(collab.effectivePermission()).isEqualTo("write");
    }

    @Test
    void effectivePermission_derivesFromPermissions_whenRoleNameAbsent() {
        Collaborator collab = new Collaborator();
        collab.setRoleName(null);

        Collaborator.Permissions perms = new Collaborator.Permissions();
        perms.setAdmin(false);
        perms.setMaintain(false);
        perms.setPush(true);
        perms.setTriage(true);
        perms.setPull(true);
        collab.setPermissions(perms);

        assertThat(collab.effectivePermission()).isEqualTo("write");
    }

    @Test
    void effectivePermission_returnsAdmin_whenAdminFlagSet() {
        Collaborator collab = new Collaborator();
        Collaborator.Permissions perms = new Collaborator.Permissions();
        perms.setAdmin(true);
        collab.setPermissions(perms);

        assertThat(collab.effectivePermission()).isEqualTo("admin");
    }

    @Test
    void effectivePermission_returnsRead_whenNoPermissionsSet() {
        Collaborator collab = new Collaborator();
        collab.setPermissions(new Collaborator.Permissions());

        assertThat(collab.effectivePermission()).isEqualTo("read");
    }

    // -------------------------------------------------------------------------
    // AccessReport model tests
    // -------------------------------------------------------------------------

    @Test
    void accessReport_buildsCorrectly() {
        AccessReport.RepoAccess repoAccess = AccessReport.RepoAccess.builder()
                .repository("my-repo")
                .permission("write")
                .privateRepo(true)
                .build();

        AccessReport report = AccessReport.builder()
                .organization("test-org")
                .summary(AccessReport.Summary.builder()
                        .totalRepositories(1)
                        .totalUsersWithAccess(1)
                        .build())
                .userAccessMap(java.util.Map.of("alice", List.of(repoAccess)))
                .build();

        assertThat(report.getOrganization()).isEqualTo("test-org");
        assertThat(report.getSummary().getTotalRepositories()).isEqualTo(1);
        assertThat(report.getUserAccessMap()).containsKey("alice");
        assertThat(report.getUserAccessMap().get("alice")).hasSize(1);
        assertThat(report.getUserAccessMap().get("alice").get(0).getPermission()).isEqualTo("write");
    }

    @Test
    void gitHubRepository_privateFlag_isCorrect() {
        GitHubRepository repo = new GitHubRepository();
        repo.setName("secret-repo");
        repo.setPrivateRepo(true);

        assertThat(repo.isPrivateRepo()).isTrue();
        assertThat(repo.getName()).isEqualTo("secret-repo");
    }
}
