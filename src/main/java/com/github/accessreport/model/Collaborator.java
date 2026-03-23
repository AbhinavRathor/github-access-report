package com.github.accessreport.model;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;

import lombok.Data;

/**
 * Represents a collaborator entry returned by
 * GET /repos/{org}/{repo}/collaborators?affiliation=all
 *
 * The {@code role_name} field is the simplest way to capture the effective
 * permission level. Possible values: "admin", "write", "maintain", "triage", "read".
 *
 * The nested {@code permissions} object is also mapped for cases where
 * role_name is absent (older API versions).
 */
@Data
@JsonIgnoreProperties(ignoreUnknown = true)
public class Collaborator {

    /** GitHub username */
    private String login;

    /** Numeric GitHub user ID */
    private Long id;

    /**
     * Human-readable permission level from the API.
     * Values: "admin" | "write" | "maintain" | "triage" | "read"
     */
    @JsonProperty("role_name")
    private String roleName;

    /** Detailed permission flags (fallback if role_name is absent) */
    private Permissions permissions;

    @Data
    @JsonIgnoreProperties(ignoreUnknown = true)
    public static class Permissions {
        private boolean admin;
        private boolean maintain;
        private boolean push;     // = "write" in older API versions
        private boolean triage;
        private boolean pull;     // = "read"
    }

    /**
     * Returns the effective permission level as a clean string.
     * Prefers the role_name field; falls back to deriving from the
     * permissions bitmap if role_name is unavailable.
     */
    public String effectivePermission() {
        if (roleName != null && !roleName.isBlank()) {
            return roleName;
        }
        if (permissions == null) return "read";
        if (permissions.isAdmin())    return "admin";
        if (permissions.isMaintain()) return "maintain";
        if (permissions.isPush())     return "write";
        if (permissions.isTriage())   return "triage";
        return "read";
    }
}
