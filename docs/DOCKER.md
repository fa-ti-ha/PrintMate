# PrintMate Docker and container verification

The Dockerfile uses eclipse-temurin:21-jdk-alpine to build the JAR and eclipse-temurin:21-jre-alpine to run it. Maven build memory is bounded. The runtime has curl/timezone data, owns its uploads directory as appuser, and runs without root privileges. Health checks query Actuator on internal port 8081. Private local data, .env, and uploaded files are excluded from the build context.

## Normal local stack

```powershell
Copy-Item .env.example .env
# Supply DB_PASSWORD, ADMIN_PASSWORD, OPERATOR_PASSWORD,
# and GRAFANA_ADMIN_PASSWORD in .env.
docker compose config --quiet
docker compose up --build
```

The app's internal port is 8080; SERVER_PORT chooses the host port. PostgreSQL health gates app startup. PostgreSQL, document uploads, and Grafana data use separate named volumes.

| Service | Configuration | Default host access |
|---|---|---|
| App | Local Dockerfile, Java 21 | localhost:8080 |
| PostgreSQL | postgres:16-alpine | Compose network only |
| Prometheus | prom/prometheus:v2.51.0 | 127.0.0.1:9090 |
| Grafana | grafana/grafana:10.4.1, light default | 127.0.0.1:3000 |
| Actuator | App internal port 8081 | Compose network only |

Use the staff passwords configured in .env; customers register normally. Keep the environment file private. Existing database volumes retain their original account passwords when the application restarts.

## Isolated classroom or review stack

The committed `docker-compose.review.yml` overrides container names, host ports, and volume names, preserving the normal PrintMate volumes. It requires modern Compose support for the !override tag; the review used Docker Compose 5.6.1.

```powershell
# Run from the project root. Reuse an existing environment file.
if (-not (Test-Path data/verification/review.env)) {
    .\scripts\new-review-environment.ps1
}
docker compose --env-file data/verification/review.env -p printmate-review -f docker-compose.yml -f docker-compose.review.yml up --build -d
.\scripts\verify-compose.ps1 -RestartReviewContainers
```

The environment generator uses random test passwords and refuses to overwrite an existing file. The review environment lives under ignored `data/verification/`, so Maven clean does not remove it. Read its ADMIN_PASSWORD, OPERATOR_PASSWORD, and GRAFANA_ADMIN_PASSWORD values when signing in to the review services. Default staff emails are admin@printmate.com and operator@printmate.com; Grafana's username is admin.

Review URLs: [PrintMate](http://localhost:8095), [Prometheus](http://localhost:9095), [Grafana](http://localhost:3005).

The smoke script creates only synthetic customer/PDF/order data. Its restart switch restarts the named printmate-review app and PostgreSQL containers, not unrelated services. It validates order/payment and exact PDF-byte persistence, plus live monitoring. To stop the review stack while preserving its data:

```powershell
docker compose --env-file data/verification/review.env -p printmate-review -f docker-compose.yml -f docker-compose.review.yml down
```

## Verified results

On 18 November 2026 the image built and all four review services started. App/PostgreSQL health checks passed. The runtime user was appuser. PostgreSQL contained nine base tables and ADMIN, BUYER, SELLER role records. Forty HTTP tests passed against real PostgreSQL 16. The full-stack smoke flow passed 15 checks, including restart persistence, Prometheus scraping, Grafana datasource health, and dashboard provisioning. Five alert rules passed promtool.

These checks were repeated successfully on 20 November, including rebuilding the image and the complete 15-check smoke flow. On the initial cold Docker startup the disposable PostgreSQL test attempt failed during Ryuk startup before any application test ran. On this resource-constrained machine, stopping only the review stack before the PostgreSQL test freed capacity; all 40 cases then passed, and the review stack was rebuilt/restored for the smoke test. Run these checks sequentially if other local apps also use Docker memory. The amended CI Compose-validation command was also executed locally with generated temporary passwords.

Docker Desktop initially had a WSL startup/resource problem. Starting it and running memory-bounded checks sequentially resolved the review blocker. The final stack was verified; it is no longer an outstanding runtime check. Deployment was not performed.
