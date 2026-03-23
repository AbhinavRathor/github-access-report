package com.github.accessreport.model;

import java.time.Instant;
import java.util.List;
import java.util.Map;

import lombok.Builder;
import lombok.Data;

/**
 * The top-level response body returned by GET /api/report.
 *
 * Example output:
 * <pre>
 * {
 *   "organization": "my-org",
 *   "generatedAt": "2024-05-01T10:30:00Z",
 *   "summary": {
 *     "totalRepositories": 12,
 *     "totalUsersWithAccess": 35
 *   },
 *   "userAccessMap": {
 *     "alice": [
 *       { "repository": "repo-a", "permission": "admin", "private": true },
 *       { "repository": "repo-b", "permission": "write", "private": false }
 *     ],
 *     "bob": [
 *       { "repository": "repo-a", "permission": "read", "private": true }
 *     ]
 *   }
 * }
 * </pre>
 */
@Data
@Builder
public class AccessReport {

    /** Organization name that was queried */
    private String organization;

    /** UTC timestamp of when this report was generated */
    private Instant generatedAt;

    /** High-level counts for quick overview */
    private Summary summary;

    /**
     * Primary data: maps each GitHub username to the list of
     * repositories they can access, along with their permission level.
     */
    private Map<String, List<RepoAccess>> userAccessMap;

    @Data
    @Builder
    public static class Summary {
        private int totalRepositories;
        private int totalUsersWithAccess;
    }

    /** A single repository-access entry inside userAccessMap */
    @Data
    @Builder
    public static class RepoAccess {
        private String repository;
        private String permission;
        private boolean privateRepo;
    }
}
