# PrintMate 15 minute demonstration

Use three presenters and assign the sections before rehearsing. Replace the presenter placeholders with the team's actual names. Start the app and open customer/operator/admin sessions before the presentation. Use a small synthetic seven-page PDF, plus a text file renamed to .pdf to show validation.

| Time | Presenter | Demonstration |
|---|---|---|
| 0:00–1:00 | Member 1 | Explain the single-shop problem: upload before arriving, see the price, and collect when ready. Show the light homepage and estimate. |
| 1:00–3:00 | Member 1 | Register/login. Upload the PDF and show its verified count. Select pages 2–4, two copies, A4 B&W single-sided. At the default rate, confirm 6 printed pages and 18 BDT. Add a note and place the order. |
| 3:00–5:00 | Member 2 | In the operator session, find the order, open settings, download the PDF, and show the note. Accept → start printing → mark ready. Explain that physical printing is performed by the operator. |
| 5:00–6:30 | Member 1 and 2 | In the customer session show the ready notification and pickup code. Enter an incorrect code once, then the correct code and the full cash amount. Show completed status, receipt, and history. |
| 6:30–8:00 | Member 3 | Show daily/monthly reports. Change a current price and compare a new estimate with the completed order's retained price. Show staff creation and account status controls. |
| 8:00–9:30 | Member 2 | Show the document library: reuse, rename, download. Explain why ordered documents remain in history. Demonstrate rejection of the corrupt PDF and denial of an admin page from the customer session. |
| 9:30–11:30 | Member 3 | Explain Strategy (standard/bulk prices), State (valid order actions), and Observer (notifications/metrics). Point to the actual classes in docs/DESIGN_PATTERNS.md. Show the ER diagram and shared role join table. |
| 11:30–13:00 | Member 1 | Show a fresh mvnw clean verify result and JaCoCo report. Explain controller tests use real security filters and committed transactions to catch rollback/lazy-loading bugs. Show full CRUD for three entities in Swagger/API documentation. |
| 13:00–14:00 | Member 2 | Show Docker Compose and environment config. If Docker has been verified beforehand, show the running app/PostgreSQL containers and persistence after restart. Clearly identify any outstanding runtime check. |
| 14:00–15:00 | Member 3 | Show Actuator, Prometheus target, and provisioned Grafana dashboard if running. Reserve the remaining time for the teacher's questions. |

## Prepare before presenting

- The user confirmed exactly three team members. Assign their actual names/contributions to the presenter slots and rehearse together.
- Run the default suite with Java 21. Start a working Docker engine and run `docker compose up --build`; also run `mvnw -Dtest=PostgresFeatureIT test`.
- Check that .env contains your chosen passwords and that demonstration data contains no personal PDFs. Verify ports and accounts for the chosen profile.
- Rehearse at least once against the actual classroom machine. Do not describe configuration files as proof that containers, monitoring dashboards, GitHub CI, or deployment have run successfully.
- GitHub workflow/repository administration and deployment are separate work items excluded from this review. The source guideline still requires them for final submission, so coordinate them with the team's existing plan.
