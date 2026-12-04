# PrintMate lab requirements review

Review date: 20 November 2026. The source is the supplied CSE 3220 CSE 2K22 Software Engineering Lab Project Guidelines document, read again during this review. Its instructions were treated as assessment criteria. The user's requested scope excludes GitHub repository maintenance and deployment; local workflow configuration was inspected, but no GitHub run or repository setting is verified.

PrintMate's core customer, operator, and administrator workflows are implemented. This review corrected functional/security defects, replaced invented browser prices with server quotations, refreshed the interface with a light theme, expanded tests, and corrected documentation. A final mark or guarantee that no bugs remain cannot be inferred from these checks.

## Mandatory requirements

| Guideline requirement | Finding after changes | Evidence and remaining action |
|---|---|---|
| Exactly three team members | Confirmed by the user | The user confirmed exactly three members on 18 November 2026. Assign their presenter slots in DEMO.md. |
| Spring Security, registration, login/logout, BCrypt | Implemented and tested | SecurityConfig, UserService, AccountStatusFilter; public registration, real login/logout, disabled-session, validation, CSRF tests. |
| ADMIN / SELLER / BUYER authorization | Implemented and tested | Shared roles and user_roles join. Domain ADMIN / OPERATOR / CUSTOMER correspond to ADMIN / SELLER / BUYER. Customer/staff/admin URL restrictions and owner checks are tested. |
| At least five controllers; REST methods/statuses/global errors | Implemented and tested | Seven REST controllers, four MVC controllers; 201 create, 200 read/update, 204 delete, 400/401/403/404/409 errors. |
| CRUD for at least three main entities | Implemented and tested | Documents, users, pricing rules. Deletion is restricted for historical/linked records. Orders use cancellation/rejection to preserve audit history. See API_DOCUMENTATION.md. |
| PostgreSQL, JPA, at least six tables, 1:M/M:1/M:M | Implemented and verified on PostgreSQL | The running PostgreSQL database contains nine tables and ADMIN/BUYER/SELLER role records. All 40 PostgreSQL HTTP tests passed, including CRUD, ownership, concurrency, and persistence. |
| At least 20 unit and 10 integration tests; JUnit/Mockito/SpringBootTest/MockMvc | Local minimums verified; GitHub execution unverified | 30 unit tests: 22 directly exercise services and eight exercise strategies/states. There are 46 integration tests, including 40 MockMvc cases with real security/persistence. All 76 passed on 20 November; the 40 HTTP cases also passed on PostgreSQL. See TESTING.md. |
| Dockerfile, Compose app/PostgreSQL, environment credentials | Built and runtime-tested | Image build passed. The app runs as appuser; app/PostgreSQL health passed. Orders, payment, and exact PDF bytes survived restarts. Passwords came from generated private environment values. |
| Bonus monitoring | Implemented and verified | Actuator exports metrics; Prometheus target is UP; five alert rules pass promtool; Grafana datasource health is OK and the light dashboard renders live data. |
| GitHub branches/protection/reviews | Excluded by request | Remote branch strategy, protection, and review approvals were not checked or changed. |
| GitHub CI/CD and Render deployment | Local validation fixed; external execution excluded | The workflow's Compose check previously lacked required passwords; it now generates temporary values and its exact shell command passed locally. GitHub execution, automatic deployment, and a public Render URL are unverified. |
| README with architecture, ER diagram, API/run/CI explanation | Updated | README includes diagrams, real profile/port/account instructions, CRUD table, test commands, and CI scope. |
| 15-minute demo | Preparation supplied; rehearsal remains | DEMO.md contains timings, three presenter slots, practical examples, and checks before presenting. |

## PrintMate feature checklist

| Feature | Status and verification |
|---|---|
| Registration/login/role restrictions | HTTP tests; BCrypt/normalization service tests; browser customer login |
| PDF upload and page count | Valid/corrupt/encrypted PDF tests; five-page file counted in browser; 25 MB limit shown consistently |
| Document management | Owner metadata/download checks; list/rename/delete API tests; library page and document reuse |
| Print options | A4/A3, B&W/color, sides, contiguous ranges, copies; server validation; browser pages 2–4 × 2 copies |
| Automatic prices | Shared server quote service; strategy tests; default 50-page discount boundary; no hardcoded browser prices |
| Place and track orders | Pricing snapshots and owner isolation tested; browser order retains range/copies/note |
| Operator dashboard/workflow | HTTP accept/print/ready/complete, reject/cancel, illegal transitions; queue/detail rendering |
| Secure pickup | Failed attempts persist, expiry, admin recovery, role restriction, cash underpayment, duplicate settlement checks |
| Notifications | Event listener persistence, owner-only read action, customer page rendering |
| Daily/monthly reports | Completed paid revenue, orders-placed counts, cancellation/rejection counts; admin page/API rendering |
| Light interface | White surfaces, blue actions, readable statuses, visible validation and upload progress; desktop/mobile layout checks |

## Bugs corrected

1. The order wizard assumed every PDF contained 15 pages and used rates/discount thresholds different from the backend. Upload now verifies/counts the PDF before quoting, and both calculators use the server pricing service.
2. AJAX quotes omitted CSRF, and the old shared script targeted element IDs absent from the form. The current UI uses one request helper and actual form fields, rejects invalid ranges/copies, ignores stale responses, and disables premature/double submissions.
3. Document metadata was readable without ownership checks. Metadata and downloads now enforce authorization; filename/header handling and transaction-aware file cleanup were strengthened.
4. Failed pickup attempts rolled back with their exception, permitting repeated guesses without persistent lockout. A dedicated exception now commits the attempt count. Plaintext fallback verification was removed, and admins can replace expired/locked codes.
5. The cash amount in the operator form was ignored. Underpayment now blocks completion; decimal input supports cents/paisa. Successful settlement remains atomic and records the order total.
6. Detached lazy customer/document associations broke views/API mapping with open-in-view disabled. Repository entity graphs load the data the views need.
7. Existing profile/notification templates had no routes. Both are reachable, with an owner-only mark-read action and accessible document library.
8. History/receipt/range template fields referenced nonexistent properties. The views now use the actual model fields and show a receipt ID.
9. Reports equated orders placed with completed paid orders and hardcoded cancellation/rejection counts to zero. They now query the period's placed orders separately from collected revenue.
10. Web errors could render with HTTP 200; malformed request input could become 500, and unexpected internal messages leaked to clients. HTTP statuses and generic internal errors are corrected.
11. An existing disabled account could continue using its session. Account status/roles are refreshed on each request; administrator accounts are protected from management disable/delete operations.
12. Operator creation lacked registration-equivalent validation. Service validation now covers both paths, including BCrypt's byte limit, field lengths, price precision/limits, and page-count overflow.
13. Four-digit daily order-number suffixes had a high collision risk. A longer random identifier now fits the existing 32-character column.
14. Compose published port 8080 while the application defaulted to 8085. Internal/host ports are now consistent, and default production passwords were removed.
15. Existing documentation claimed absent checksum fields, nonexistent model columns, incorrect credentials/ports/rates/expiry, and unverified test results. The main engineering documents now describe the implementation and evidence.

## Evaluation preparation

The work directly addresses the design/code-quality, security, testing, database, documentation, and app-demo rubric areas. The complete Docker/PostgreSQL stack, restart persistence, Actuator, Prometheus scrape, alert syntax, and live Grafana dashboard were verified. No numerical teacher grade is predicted.

The three-member requirement is confirmed. Before presenting, rehearse and deliver the timed live demo. GitHub/deployment remain separately excluded work items. The guideline explicitly lists "App not deployed" as an automatic failure condition: local technical readiness does not establish full submission compliance. Branch/review evidence, a successful GitHub CI run, automatic deployment, and the public Render URL require separate verification. No user production database or uploaded documents were intentionally modified; browser and container checks used isolated review data and synthetic PDFs.
## Additional fixes and evidence from the follow-up review

- Pickup verification and replacement codes now lock the order row. Eight parallel wrong-code attempts stop at five stored failures; two parallel correct submissions create only one payment. Both cases passed on H2 and PostgreSQL.
- Replacement codes are guaranteed to differ from the previous code. Oversized API pickup input is rejected by validation.
- PDF storage writes the exact validated byte array once, avoiding a second unclosed/unvalidated stream. The service enforces the configured upload limit before reading oversized input.
- The combined upload/order route is transactional, retains the note/range, and removes the document/file on a failed order. Invalid legacy ranges are rejected without leaving uploaded records behind.
- Testcontainers was updated to 1.21.4 for Docker Engine 29 compatibility. All 40 PostgreSQL HTTP tests now run successfully.
- Grafana's provisioned datasource UID now matches the dashboard. Database stats and heap queries aggregate their series correctly, and the interface defaults to light appearance.
- The Docker build context excludes private local data. An isolated review overlay and generated-password setup/smoke scripts make the verification repeatable without using the normal PrintMate volumes.
- The local H2 console is disabled and its URL requires administrator access if explicitly enabled. Customer denial passed on both H2 and PostgreSQL after this final restriction.
- The strict service-layer count was 19 within the earlier total of 27 unit tests. Three focused PricingService tests now cover shop-rate/strategy selection at the discount boundary, page-count overflow before rate lookup, and rejection of fractional-paisa price updates. The total is now 30 unit tests, including 22 direct service tests.
- The CI Compose-validation step lacked its four required password variables. It now generates disposable values and validates quietly; the exact amended shell step passed locally. No remote GitHub action was performed.
- Final evidence on 20 November: 76 default tests passed; 40 HTTP tests passed again on PostgreSQL; the Docker image rebuilt; all 15 full-stack smoke checks passed, including order/payment/PDF persistence after restart. Nine database tables, monitoring connectivity, five alert rules, and the non-root runtime were inspected again. The browser calculator and eight-row rates table were verified. Details and the transient Docker-startup failure are recorded in TESTING.md.
