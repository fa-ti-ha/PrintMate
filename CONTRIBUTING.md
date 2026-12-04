# Contributing to PrintMate

Thank you for your interest in contributing to **PrintMate — Smart Online Printing & Photocopy Management System**. To maintain engineering quality, clean history, and robust testing across our university software engineering laboratory codebase, please follow the standards and workflows described below.

---

## 1. Code of Conduct and Collaboration Principles

1. **Feature Branching**: Never push code directly to `main`. All work must be conducted on dedicated feature or bugfix branches and submitted via Pull Requests.
2. **Automated Verification**: Every PR must pass all CI/CD workflows (`commit-message-lint`, `build-and-test`, and `docker-build`) before being considered for merge.
3. **No Secrets**: Never commit API keys, private certificates, production passwords, or database credentials.
4. **Peer Review**: At least one approving review from a repository administrator/peer reviewer is required before merging.

---

## 2. Branch Naming Conventions

All branch names must follow the structured pattern:

```text
<type>/<issue-or-ticket-id>-<short-description>
```

### Allowed Types
- `feat/`: Introducing a new feature or capability (e.g., `feat/#12-duplex-pricing`).
- `fix/`: Resolving an issue or bug (e.g., `fix/#45-pdf-page-count-null-pointer`).
- `docs/`: Adding or revising documentation (e.g., `docs/#8-api-documentation`).
- `refactor/`: Refactoring code without functional or behavior changes (e.g., `refactor/#19-pricing-strategy-interfaces`).
- `test/`: Adding or enhancing test suites (e.g., `test/#24-pickup-code-unit-tests`).
- `chore/`: Build tasks, dependency bumps, or tool configurations (e.g., `chore/#3-update-docker-compose`).

---

## 3. Conventional Commit Guidelines

Every commit in PrintMate must strictly adhere to the [Conventional Commits v1.0.0 specification](https://www.conventionalcommits.org/):

```text
<type>(<scope>): <subject>

[optional body]

[optional footer(s)]
```

### Commit Types
| Type | Description |
|---|---|
| `feat` | A new user-facing or backend feature |
| `fix` | A bug fix |
| `docs` | Documentation changes only |
| `style` | Formatting, missing semi-colons, whitespace (no code change) |
| `refactor` | Code change that neither fixes a bug nor adds a feature |
| `perf` | Performance optimization |
| `test` | Adding missing tests or correcting existing tests |
| `build` | Changes to build system (pom.xml, Dockerfile, etc.) |
| `ci` | Changes to CI configuration files and scripts |
| `chore` | Maintenance tasks, repository housekeeping |

### Common Scopes
- `auth`: Authentication and authorization
- `document`: PDF upload, validation, storage
- `pricing`: Rate calculation and strategies
- `order`: Order state machine, lifecycle transitions
- `notification`: In-app alerts and event listeners
- `payment`: Cash payment records and receipts
- `admin`: User management and reports
- `monitoring`: Actuator, Prometheus, and Grafana
- `docker`: Dockerfile and compose configurations
- `deps`: Dependency updates

### Rules & Examples
- Subject must be imperative, lower-case, and without a trailing period.
  - ✅ `feat(order): implement secure 6-digit pickup code verification`
  - ❌ `Added pickup code verification.` (Wrong type, capitalized, period at end)
- Breaking changes must include `BREAKING CHANGE:` in the commit footer or an exclamation mark after type/scope (`feat(pricing)!: change rate calculation payload`).

---

## 4. Git Hook Setup

PrintMate includes a local Git commit-msg hook that validates commit messages before they are recorded.

### Automatic Setup (Bash / macOS / Linux)
```bash
bash scripts/setup-git-hooks.sh
```

### Manual Configuration
To configure Git to look into the `.githooks` directory directly:
```bash
git config core.hooksPath .githooks
chmod +x .githooks/commit-msg
```

You can test a series of commit messages against our commit linter script:
```bash
bash scripts/check-commit-messages.sh
```

---

## 5. Development Workflow

### Step 1: Clone and Branch
```bash
git clone <repository-url>
cd PrintMate
git checkout -b feat/#42-customer-order-cancellation
```

### Step 2: Install & Build
Make sure you have JDK 21+ configured:
```bash
# Verify Java version
java -version

# Build application and execute tests
./mvnw clean test
```

### Step 3: Implement Code & Tests
Always follow Test-Driven Development (TDD) or write unit and integration tests alongside your code:
- Business logic: Unit tests in `src/test/java/com/printmate/`
- API and integration workflows: Spring Boot Test in `PrintMateIntegrationTest.java`

### Step 4: Verify Formatting & Coverage
Run JaCoCo verification:
```bash
./mvnw verify
```

### Step 5: Commit with Conventional Format
```bash
git add .
git commit -m "feat(order): allow customer to cancel pending orders before operator acceptance"
```

### Step 6: Push and Open a Pull Request
```bash
git push -u origin feat/#42-customer-order-cancellation
```
Open a PR against the `main` branch using the provided Pull Request template.

---

## 6. Pull Request Review Checklist

Reviewers will check the following criteria before approval:
- [ ] PR description describes the problem and technical solution.
- [ ] Commit history is clean and adheres to Conventional Commits.
- [ ] No regression: all automated unit and integration tests pass.
- [ ] New code has corresponding unit and/or integration tests.
- [ ] No hardcoded passwords, tokens, or personal identifiers.
- [ ] Database migrations or schema updates are documented.
- [ ] UI changes maintain responsive Bootstrap 5 styling and accessibility.

