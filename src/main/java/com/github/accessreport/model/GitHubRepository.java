package com.github.accessreport.model;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;

import lombok.Data;

/**
 * Represents a repository returned by the GitHub
 * GET /orgs/{org}/repos API endpoint.
 *
 * {@code @JsonIgnoreProperties(ignoreUnknown = true)} ensures that
 * any extra fields returned by the API do not cause deserialization errors.
 */
@Data
@JsonIgnoreProperties(ignoreUnknown = true)
public class GitHubRepository {

    /** Short repository name (e.g. "my-repo") */
    private String name;

    /** Full name including org (e.g. "my-org/my-repo") */
    @JsonProperty("full_name")
    private String fullName;

    /** Whether the repository is private */
    @JsonProperty("private")
    private boolean privateRepo;

    /** Optional human-readable description */
    private String description;

    /** HTML URL for display purposes */
    @JsonProperty("html_url")
    private String htmlUrl;
}
