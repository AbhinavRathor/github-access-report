# GitHub Access Report Service

A Spring Boot REST API that shows which users have access to which repositories in a GitHub organization.

---

## Prerequisites

- Java 17+
- Maven 3.8+
- GitHub Personal Access Token (PAT) with `read:org` and `repo` scopes

---

## How to Run

```bash
# 1. Clone the repo
git clone https://github.com/your-username/github-access-report.git
cd github-access-report

# 2. Set your GitHub token
export GITHUB_TOKEN=ghp_your_token_here        # Linux/Mac
$env:GITHUB_TOKEN="ghp_your_token_here"        # Windows PowerShell

# 3. Run
mvn spring-boot:run
```

Server starts at `http://localhost:8080`.

---

## Authentication

The app reads the token from the `GITHUB_TOKEN` environment variable and sends it as:
```
Authorization: Bearer <token>
```
The token is never hardcoded. It must belong to an **org admin** to retrieve collaborator data — otherwise GitHub returns 403 for those endpoints (partial results are still returned for accessible repos).

---

## API Usage

```
GET /api/report?org={orgName}
```

**Example:**
```bash
curl "http://localhost:8080/api/report?org=my-org"
```

**Response:**
```json
{
  "organization": "my-org",
  "generatedAt": "2024-05-01T10:30:00Z",
  "summary": {
    "totalRepositories": 12,
    "totalUsersWithAccess": 35
  },
  "userAccessMap": {
    "alice": [
      { "repository": "backend-api", "permission": "admin", "privateRepo": true }
    ],
    "bob": [
      { "repository": "backend-api", "permission": "read", "privateRepo": true }
    ]
  }
}
```

---

## Design Decisions

- **Spring WebFlux + WebClient** — non-blocking I/O; collaborator fetches run in parallel (10 concurrent), reducing latency from ~20s sequential to ~2s for a 100-repo org.
- **Pagination** — fetches all pages (100 items/page) automatically.
- **User → Repos mapping** — groups output by user, directly answering "what can each user access?"
- **`affiliation=all`** — includes direct collaborators, org members, and team members for a complete picture.
- **Graceful 403 handling** — skips repos where the token lacks admin access instead of failing the whole report.

---

## Assumptions

1. Token belongs to an org admin for full results.
2. Internal tool only — no per-user auth or multi-tenancy.
3. GitHub REST API v3 (GraphQL would reduce request count further at extreme scale).
4. Archived and forked repos are included — they still have access control implications.
