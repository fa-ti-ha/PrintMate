# PrintMate

PrintMate is a Spring Boot application for a single print shop. Customers upload PDFs, choose print settings, review a server-calculated price, place orders, and collect finished prints with a pickup code. Operators manage the production queue. Administrators manage staff, prices, and reports.

## Run locally

Use a Java 21 JDK. The default configuration expects PostgreSQL; it does not automatically fall back to H2.

```powershell
# Windows, persistent H2 development database
.\mvnw.cmd spring-boot:run "-Dspring-boot.run.profiles=local"
```

On macOS/Linux use `./mvnw spring-boot:run -Dspring-boot.run.profiles=local`.

Open [PrintMate](http://localhost:8085), [Swagger](http://localhost:8085/swagger-ui.html), and [health](http://localhost:8086/actuator/health).

The **local profile only** creates these demonstration accounts:

| Role | Email | Password |
|---|---|---|
| Admin | admin@example.com | Admin@123 |
| Operator | operator@example.com | Operator@123 |
| Customer | Register at /register | Choose your own |

Use synthetic documents during demonstrations. Local data is stored under `data/` and uploads under `uploads/documents/`.

## Run with PostgreSQL and Docker

```powershell
Copy-Item .env.example .env
# Edit .env and supply DB_PASSWORD, ADMIN_PASSWORD,
# OPERATOR_PASSWORD, and GRAFANA_ADMIN_PASSWORD.
docker compose config --quiet
docker compose up --build
```

The app is available at [localhost:8080](http://localhost:8080). PostgreSQL and the app management port stay on the Compose network. Prometheus and Grafana are bound to localhost on ports 9090 and 3000. Document and database volumes survive container restarts. See [Docker instructions](docs/DOCKER.md).

The image build and four-service Compose stack were verified again on 20 November 2026. All 15 live workflow checks passed, including order/payment and exact PDF-byte persistence across app/database restarts, Prometheus scraping, and Grafana datasource/dashboard provisioning. Grafana's live panels were visually inspected on 18 November. No public deployment was performed. An isolated review stack is available at http://localhost:8095; see docs/DOCKER.md for its repeatable setup.

## Features

- Registration, login/logout, BCrypt hashes, role authorization, CSRF protection, and revocation of disabled accounts on their next request.
- Private PDF uploads up to 25 MB, PDFBox page counting, corrupt/encrypted PDF rejection, authorized downloads, and a document library with rename/reuse/delete operations.
- A4/A3, black-and-white/color, single/double-sided, contiguous page ranges, 1–100 copies, and optional operator notes.
- Server prices used by both calculators and order creation. Rates apply per **printed page**, including duplex jobs. A 10% discount applies at **50 or more billable pages** by default. Billable pages = selected document pages × copies.
- Customer order history, notifications, and an audit history. Operator acceptance, rejection, printing, and ready-for-pickup actions.
- Six-digit pickup codes, BCrypt comparison, 72-hour default expiry, five-attempt limit, admin code replacement, and one cash payment record per completed order.
- Daily/monthly order and collected-revenue reports, administrator staff creation/account status controls, and editable rates.
- Role-specific dashboards with customer pickup alerts/notifications, an oldest-first operator queue with combined search/status filters, and administrator workload, collected revenue, unpaid order value, and historical report filters. Saved volume-discount settings persist across restarts and apply to new orders.
- A light, responsive interface with white surfaces, blue actions, labeled controls, and readable status badges.

## Architecture

```mermaid
flowchart TD
    Browser[Customer / operator / admin browser] --> Security[Spring Security and CSRF]
    Security --> Web[Thymeleaf MVC controllers]
    Security --> API[REST controllers and OpenAPI]
    Web --> Services[User / document / pricing / order services]
    API --> Services
    Services --> Patterns[Strategy / State / Observer]
    Services --> JPA[Spring Data JPA]
    JPA --> DB[(PostgreSQL)]
    Services --> Files[Private PDF storage]
    Services --> Metrics[Micrometer / Actuator]
    Metrics --> Prometheus --> Grafana
```

## Database relationships

```mermaid
erDiagram
    USERS ||--o{ USER_ROLES : has
    ROLES ||--o{ USER_ROLES : grants
    USERS ||--o{ DOCUMENTS : uploads
    USERS ||--o{ PRINT_ORDERS : places
    DOCUMENTS ||--o{ PRINT_ORDERS : prints
    PRINT_ORDERS ||--o{ ORDER_STATUS_HISTORY : records
    PRINT_ORDERS ||--o| PAYMENT_RECORDS : settles
    USERS ||--o{ NOTIFICATIONS : receives
    PRINT_ORDERS ||--o{ NOTIFICATIONS : triggers
```

Ten tables include the `user_roles` join table and the shop-wide `discount_policy` settings table. Shared database roles use the lab vocabulary ADMIN, SELLER, BUYER. The interface uses Admin, Operator, Customer respectively; the user record retains its primary business role for routing. See [schema details](docs/DATABASE_DESIGN.md).

## REST API and CRUD

Seven REST controllers expose the API. Login uses form fields `email` and `password`. State-changing requests require a CSRF token from the HTML page, supplied as a form field or the header named by `_csrf_header`.

| Entity | Create | Read | Update | Delete |
|---|---|---|---|---|
| Documents | POST /api/documents | GET /api/documents, /{id}, /{id}/download | PUT /api/documents/{id} | DELETE /api/documents/{id} |
| Users | POST /api/auth/register; POST /api/admin/operators | GET /api/admin/users, /{id} | PUT /api/admin/users/{id} | DELETE /api/admin/users/{id} |
| Prices | POST /api/admin/pricing-rules | GET /api/admin/pricing-rules, /{id} | PUT /api/admin/pricing-rules/{id} | DELETE /api/admin/pricing-rules/{id} |

Deletion preserves order history: linked users/documents cannot be removed, administrator accounts are protected, and existing orders retain their price snapshots when pricing rules change. Orders are cancelled rather than deleted. See the [complete endpoint reference](docs/API_DOCUMENTATION.md).

## Tests

```powershell
.\mvnw.cmd clean verify
# Optional: run the HTTP feature suite against a real PostgreSQL 16 container
.\mvnw.cmd "-Dtest=PostgresFeatureIT" test
```

The default suite contains **30 unit tests and 57 integration tests**, including **22 tests directly exercising services** and **51 MockMvc HTTP tests**. All **87 tests passed on 21 November 2026** after the dashboard update, followed by 15 live checks against the PostgreSQL review stack. The earlier 40-case HTTP suite also passed against disposable PostgreSQL 16 on 20 November; the expanded 51-case PostgreSQL suite was not repeated in this update. JaCoCo output is generated at `target/site/jacoco/index.html`; it reports coverage without imposing a percentage gate. See [test evidence](docs/TESTING.md).

## Lab review and demonstration

- [Requirement-by-requirement review](docs/REQUIREMENTS_AUDIT.md)
- [15-minute demonstration plan](docs/DEMO.md)
- [Design patterns and implementation references](docs/DESIGN_PATTERNS.md)
- [Security behavior](docs/SECURITY.md)
- [Monitoring configuration](docs/MONITORING.md)
- [User guide](docs/USER_GUIDE.md)

The existing GitHub Actions workflow defines build/test and image-build jobs; its Compose validation uses generated temporary passwords and was checked locally. Image publishing/deployment configuration remains separate. GitHub repository maintenance, branch protection, CI execution on GitHub, and deployment were excluded from this review. The user confirmed exactly three team members. The team still needs to rehearse and deliver the timed live demonstration. The teacher still requires GitHub evidence and a public Render URL for the complete submission and lists an undeployed app as an automatic failure condition.

## CI/CD and deployment

**Branching.** `main` is protected: no direct pushes, no force pushes, and every change arrives through a pull request with at least one approving review and green status checks. Day-to-day work happens on `feat/`, `fix/`, `docs/`, `test/` and `chore/` branches named `<type>/<issue>-<description>`. Those branches merge into `develop`, and `develop` is released to `main` through a reviewed release PR.

**Continuous integration** (`.github/workflows/ci.yml`) runs on every pull request and push to `develop` and `main`:

| Job | What it does |
|---|---|
| `commit-message-lint` | Checks every commit in the PR against Conventional Commits (`type(scope): description`) |
| `build-and-test` | Sets up JDK 21 and runs `./mvnw clean verify`: the 30 unit and 57 integration tests, plus the JaCoCo coverage report |
| `docker-build` | Validates `docker compose config` and builds the production image from the `Dockerfile` |
| `deploy-render` | Runs only on pushes to `main`, after the jobs above pass. It calls the Render deploy hook stored in the `RENDER_DEPLOY_HOOK_URL` secret. |

**Continuous delivery.** `.github/workflows/publish-image.yml` publishes the image to GitHub Container Registry (`ghcr.io/fa-ti-ha/printmate`) on every push to `main` and on `v*.*.*` tags.

**Deployment (Render).** The app runs as a Render Docker web service backed by a Render PostgreSQL database. Configuration comes only from environment variables (`SPRING_DATASOURCE_URL`, `SPRING_DATASOURCE_USERNAME`, `SPRING_DATASOURCE_PASSWORD`, `ADMIN_PASSWORD`, `OPERATOR_PASSWORD`, and so on), so no credentials are in the repository.

Live URL: **https://printmate-geb7.onrender.com/**
