# PrintMate tests and verified results

## Role dashboards on 21 November

The dashboard update adds 11 HTTP integration cases, bringing the default suite to 87 tests: 30 unit tests and 57 integration tests (51 HTTP cases plus six service/database integration cases). `dashboard-java21-final-tests.log` records 87 passed, zero failures/errors/skips, and BUILD SUCCESS using Java 21 in Docker at 19:53 Asia/Dhaka. JaCoCo and the executable JAR were generated. Surefire needed its shutdown timeout to end the forked JVM after all cases completed; it did not skip or fail any case. The initial run had two new test-fixture failures (the HTML request Accept header and an immutable creation timestamp); these fixtures were corrected before the successful full rerun.

New cases cover actual form-login routing for all three roles, role access restrictions, customer ownership, accepted jobs in active counts, pickup jobs older than the recent-order limit, customer filters, combined operator search/status and oldest-first ordering, web order processing and exact cash receipts, customer-visible rejection reasons, administrator-only pickup recovery, historical report dates, staff account controls, and saved discounts affecting future orders without changing existing totals.

`dashboard-live-final-smoke.log` records all 15 existing smoke checks passing against the updated PostgreSQL review app on port 8095, including PDF bytes, server pricing, workflow, payment, reports, Prometheus, and Grafana. This run did not restart the containers as part of the smoke script, and did not repeat the complete disposable PostgreSQL HTTP suite. The image was rebuilt and applied to the review app while preserving its database and upload volumes.

Browser checks used an isolated instance of the same image on port 8085 with synthetic data across pending, accepted, printing, ready, completed, and rejected jobs. Administrator login, cash/unpaid summaries, saved discount form feedback, historical report controls, operator login/queue/filter/search, customer login, active-order navigation, pickup details, and mark-read updates were inspected. Dashboard screenshots are in `docs/images/` with customer/operator/admin dashboard names dated 2026-11-21.

The final layout follow-up collapses navigation below 1400px and contains absolutely positioned accessibility labels inside scrollable tables. A 390px browser viewport had no page-wide horizontal overflow after the fix, and the mobile menu opened and closed. The temporary viewport override was reset. This CSS/template follow-up was rebuilt and applied after the full test run; it did not change backend behavior. `dashboard-release-verification.log` records six passing checks against the final PostgreSQL app: three role logins/pages, the final navigation/CSS assets, and saving/reloading the existing discount values unchanged. A direct database read confirmed the singleton discount row, and the final app health check passed. The disposable preview was then removed; the PostgreSQL review app remains on port 8095.

The dated verification records below describe the earlier 76-case suite.

Verification date: 20 November 2026, Asia/Dhaka. The project has 30 unit tests and 46 integration tests in its default suite. Twenty-two unit tests directly exercise services; eight exercise the pricing strategies/order states. Forty HTTP integration cases also run against a real PostgreSQL 16 container. The PostgreSQL run repeats the HTTP cases on a second database; it is not an additional set of 40 unique tests.

## Runtime check on 21 November

The existing PostgreSQL review stack was started on localhost:8095. The complete 76-test suite passed again at 01:17 Asia/Dhaka, with no failures, errors, or skips. The live smoke script passed all 15 checks without restarting the app: upload, quotation, order processing, pickup/payment, reports, stored order/PDF reads, and monitoring. This run does not repeat the restart check or the separate 40-case PostgreSQL suite; those passed on 20 November as recorded below.

A fresh browser walkthrough registered and signed in a synthetic customer, uploaded a real seven-page PDF, selected pages 2–4 with two copies and a note, blocked 101 copies, and placed an order for 18 BDT. It revealed three UI issues: the customer confirmation omitted the page range, the upload message still claimed all pages were selected after the range changed, and an empty optional phone number displayed as a blank value. The confirmation now shows the range and snapshotted unit rate; upload/reuse messages describe available pages; the profile shows "Not provided" for an empty phone number. The three affected existing controller tests passed again after the changes at 01:20.

The Docker image was rebuilt with the fixes and left running. Browser rechecks confirmed the empty-phone fallback, accurate document-reuse wording after range changes, and the existing order's 2–4 page range and 3.00 BDT snapshotted rate. Screenshot: `docs/images/runtime-order-2026-11-21.jpg`. The generated OpenAPI document loaded successfully with 27 documented paths. All 15 live smoke checks passed again on the rebuilt image (synthetic order 6), and app/PostgreSQL health checks passed.

Logs for this check are `runtime-2026-11-21-tests.log`, `runtime-2026-11-21-smoke.log`, `runtime-2026-11-21-ui-tests.log`, `runtime-2026-11-21-build.log`, and `runtime-2026-11-21-final-smoke.log`. These are ignored local files.

## Navigation follow-up on 21 November

The reported Home → Rates → hamburger-menu failure was reproduced in the browser. Rates had a custom footer and loaded neither Bootstrap nor PrintMate JavaScript. Shared scripts now load once, with defer, from the common header, and all 18 application page templates use the common header/footer. The footer is no longer responsible for functional script loading.

Related navigation defects were corrected: staff-facing Home/Rates buttons and footer links now lead to permitted operator/admin routes, and admin monitoring links use configured public URLs instead of hardcoded local-profile ports. The dashboard no longer claims Prometheus is active without a health check. Regression assertions were added to the existing controller page test for staff routes and configured monitoring addresses.

After these changes, `navigation-2026-11-21-final-tests.log` recorded all 76 tests passing at 01:49 Asia/Dhaka, with no failures, errors, or skips. The image rebuilt successfully. Browser interaction checks covered all 18 page types in 26 page/role combinations, including eight admin-dropdown cases. Each menu was opened and closed after its transition finished, the URL was checked to remain on the same page, and script loading was checked for missing/duplicate includes. The results are saved in `docs/navigation-checks.json`. The homepage calculator still returned 135 BDT for 25 pages × two copies, and a fresh browser upload/order flow returned 18 BDT for pages 2–4 × two copies.

The configured Prometheus and Grafana destinations also responded successfully. A separate cancellation-confirmation check exposed a browser-runner limitation: its native dialog could not be dismissed through the browser automation API, so cleanup was handed to the user. After the user resolved the dialog, the browser resumed normally and showed synthetic order 7 as CANCELLED.

The exact Home → Rates → hamburger-menu sequence was then checked again, including repeated opening/closing on Rates. The working menu was left open, and screenshot evidence was saved as `docs/images/navigation-rates-fixed.jpg`.

Navigation logs: `navigation-2026-11-21-tests.log`, `navigation-2026-11-21-render.log`, `navigation-2026-11-21-final-tests.log`, and `navigation-2026-11-21-build.log`.

## Test inventory

| Suite | Cases | Coverage |
|---|---|---|
| PricingStrategyUnitTest | 8 | Standard/bulk pricing, range/copy validation, missing rates |
| PricingServiceUnitTest | 3 | Shop-rate/strategy selection at 49/50 pages, page-count overflow before rate lookup, invalid price precision before mutation |
| OrderStateAndLifecycleUnitTest | 6 | State transitions, payment requirement, invalid/expired pickup codes |
| UserServiceUnitTest | 13 | Registration validation, BCrypt/normalization, operators, profiles, protected admins |
| PrintMateIntegrationTest | 6 | Database persistence, PDFs, ownership, price snapshots, full lifecycle |
| FeatureHttpIntegrationTest | 40 | MockMvc with real security/persistence: authentication, roles, CSRF, document/user/pricing CRUD, PDFs, forms/views, quotes, orders, payments, notifications, reports, HTTP errors, concurrent pickup, and transaction rollback |
| PostgresFeatureIT | 40 repeated HTTP cases | The HTTP suite on PostgreSQL 16 using Testcontainers 1.21.4 |

The HTTP suite has no surrounding test transaction, so actual commits, rollback behavior, and detached rendering are exercised. Open-in-view stays disabled. Parallel tests verify that eight simultaneous wrong-code attempts stop at five stored failures and that two correct submissions produce one payment. Failed combined upload/order submissions leave neither a document record nor a stored PDF. Stored bytes are the same bytes that PDFBox validated, and oversized service uploads are rejected before reading them.

## Commands

```powershell
.\mvnw.cmd verify
.\mvnw.cmd "-Dtest=PostgresFeatureIT" test
```

The IT suffix keeps PostgreSQL cases out of the default Maven test selection. The second command requires a running Docker engine. A fresh checkout can use `clean verify`; the final follow-up used `verify` because no clean was needed after dependency/configuration changes.

Testcontainers was updated from 1.20.2 to 1.21.4 for compatibility with the installed Docker Engine 29. See the [official release notes](https://github.com/testcontainers/testcontainers-java/releases/tag/1.21.4). Mockito's agent is supplied at JVM startup to avoid dynamic-attachment restrictions on Windows. Java 21 is the configured build runtime. On memory-constrained machines, bounded MAVEN_OPTS/JAVA_TOOL_OPTIONS can be used without changing the application.

## Recorded results

Default suite and JAR build on 20 November at 17:38 Asia/Dhaka:

```text
FeatureHttpIntegrationTest:       40 passed
PrintMateIntegrationTest:          6 passed
OrderStateAndLifecycleUnitTest:    6 passed
PricingStrategyUnitTest:           8 passed
PricingServiceUnitTest:            3 passed
UserServiceUnitTest:              13 passed
Tests run: 76, Failures: 0, Errors: 0, Skipped: 0
BUILD SUCCESS
```

PostgreSQL suite on 20 November at 17:44 Asia/Dhaka:

```text
PostgresFeatureIT: 40 passed
Tests run: 40, Failures: 0, Errors: 0, Skipped: 0
BUILD SUCCESS
```

JaCoCo reported 1,400 of 1,711 application lines covered (81.8%) and 238 of 389 branches covered (61.2%). No coverage percentage gate is imposed. Reports are generated under `target/site/jacoco/` and `target/surefire-reports/`. The executable JAR is `target/printmate-1.0.0-SNAPSHOT.jar`.

The console restriction passed as part of both full HTTP runs. The development H2 console is disabled, and its URL requires administrator access if explicitly enabled.

The first PostgreSQL attempt on 20 November failed before application tests started when Docker restarted during Ryuk startup. The isolated review stack was stopped to reduce load; the subsequent disposable PostgreSQL run passed all 40 cases. Both attempt logs are retained. No application test failure was hidden by skipping a test.

The exact Compose-validation shell step from the amended CI workflow also passed locally. It supplies four generated temporary passwords and uses `docker compose config --quiet`. This proves local configuration validation, not execution on GitHub.

## Docker and live monitoring verification

The actual Dockerfile image built successfully. The app ran as appuser with PostgreSQL, Prometheus, and Grafana in a separate review Compose project. The live PostgreSQL database contained nine tables and ADMIN/BUYER/SELLER roles.

`scripts/verify-compose.ps1 -RestartReviewContainers` passed all 15 smoke checks: customer registration; seven-page PDF upload; pages 2–4 × two copies quoted at 18 BDT; order placement; operator accept/print/ready actions; pickup/cash settlement; customer notification; daily report; order/payment after restart; identical PDF bytes after restart; Prometheus scrape; Grafana datasource health; and the provisioned dashboard.

Five Prometheus alert rules passed promtool. The light Grafana dashboard was opened and inspected with live availability, HTTP, memory, and database data. The datasource UID and duplicate database/heap series were corrected. Screenshot evidence is under `docs/images/`.

On 18 November, after the final console restriction, the Docker image was rebuilt and all 15 smoke checks passed at 23:40 Asia/Dhaka. The app and PostgreSQL were healthy after restart; the app still ran as appuser. The Compose configuration and all five alert rules were checked again.

On 20 November, the image was rebuilt again and all 15 smoke checks passed against the restored stack, completing synthetic order 3. Nine PostgreSQL base tables and the ADMIN/BUYER/SELLER role rows were inspected again. The runtime remained appuser, and promtool accepted all five rules. The browser calculator displayed 135.00 BDT for 25 pages × two copies (including the 10% discount); the rates page showed all eight option combinations. The light interface screenshot is `docs/images/requirements-review-2026-11-20.jpg`.

Current local ignored logs: `review-2026-11-20-tests.log`, `review-2026-11-20-postgres.log` (startup failure), `review-2026-11-20-postgres-retry.log` (40 passed), `review-2026-11-20-compose.log`, and `review-2026-11-20-smoke.log` (15 passed). Earlier logs remain for the 18 November container/browser verification. No GitHub CI/deployment run is claimed; those areas were excluded by request. Passing these checks is evidence of readiness, not a proof that no possible bug remains.
