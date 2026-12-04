# PrintMate — Team GitHub Workflow & Collaboration Guide

## 1. Branching Strategy

PrintMate enforces a strict **GitHub Flow** with branch protection on `main`.

```mermaid
gitGraph
    commit id: "Initial Release"
    branch feat/order-cancellation
    checkout feat/order-cancellation
    commit id: "feat(order): add cancel endpoint"
    commit id: "test(order): add cancel unit test"
    checkout main
    merge feat/order-cancellation id: "PR #12: Merge order cancellation"
    branch fix/pdf-zero-pages
    checkout fix/pdf-zero-pages
    commit id: "fix(document): reject empty pdfs"
    checkout main
    merge fix/pdf-zero-pages id: "PR #13: Merge PDF fix"
```

### Branch Rules
1. **`main` is Protected**:
   - Direct `git push origin main` is disabled.
   - Force pushes (`git push --force`) are blocked.
   - Branch deletion is blocked.
   - All changes enter `main` exclusively through merged Pull Requests.
2. **Branch Naming Standard**:
   - `feat/<issue-id>-<short-description>` (e.g. `feat/34-a3-duplex-pricing`)
   - `fix/<issue-id>-<short-description>` (e.g. `fix/41-csrf-ajax-headers`)
   - `docs/<issue-id>-<short-description>` (e.g. `docs/52-swagger-api-guide`)
   - `chore/<issue-id>-<short-description>` (e.g. `chore/18-bump-spring-boot`)

---

## 2. Conventional Commits Standard

PrintMate requires every commit message to match the pattern:
```text
<type>(<scope>): <subject>
```

### Automated Validation
- **Local Hook**: `.githooks/commit-msg` validates messages before commits are made.
- **CI Validation**: The `.github/workflows/ci.yml` workflow runs `commit-message-lint` on every pull request, inspecting every commit in the PR range.

### Valid Examples
- `feat(document): add sha256 checksum calculation for uploaded pdfs`
- `fix(pricing): correct a3 duplex rate rounding discrepancy`
- `test(order): add integration test for pickup code verification`
- `docs(api): document cash settlement rest endpoint`

---

## 3. Pull Request Lifecycle

```mermaid
sequenceDiagram
    autonumber
    actor Developer
    participant Git as Local Git
    participant GitHub as GitHub Remote
    participant CI as GitHub Actions CI
    actor Reviewer

    Developer->>Git: git checkout -b feat/new-pricing
    Developer->>Git: Implements code + tests
    Developer->>Git: git commit -m "feat(pricing): implement bulk discount"
    Developer->>GitHub: git push -u origin feat/new-pricing
    Developer->>GitHub: Opens Pull Request (Fills PR template)
    GitHub->>CI: Triggers CI Workflow (ci.yml)
    par CI Jobs
        CI->>CI: Job 1: commit-message-lint
        CI->>CI: Job 2: build-and-test (Maven clean verify)
        CI->>CI: Job 3: docker-build (Dockerfile test)
    end
    CI-->>GitHub: All status checks GREEN
    Reviewer->>GitHub: Reviews code diff & approves PR
    Developer->>GitHub: Squash & Merge into main
```

---

## 4. Local Git Hook Installation

To install the local commit-msg hook:
```bash
# On Linux / macOS / Git Bash:
bash scripts/setup-git-hooks.sh

# Or configure git core.hooksPath:
git config core.hooksPath .githooks
```
To test existing commits across a branch:
```bash
bash scripts/check-commit-messages.sh
```

