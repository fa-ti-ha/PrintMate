# PrintMate monitoring

Actuator exposes health, info, and Prometheus metrics on a management port separate from the web app. The local profile uses 8086. Compose uses internal port 8081, scraped as `app:8081/actuator/prometheus` every ten seconds. Grafana has a provisioned datasource with UID Prometheus, matching the dashboard's panel references, and defaults to a light appearance.

## Actual application metrics

| Exported metric | Source and labels |
|---|---|
| printmate_orders_created_total | OrderService; color_mode, paper_size |
| printmate_orders_status_changed_total | OrderStatusMetricsListener; previous_status, new_status |
| printmate_quotes_calculated_total | PricingServiceImpl; color_mode, paper_size, strategy |
| printmate_pdf_uploads_total | DocumentServiceImpl; result |
| printmate_pickup_verifications_total | OrderService; result |

Business counters appear after their corresponding actions occur and reset when the app restarts. Rate panels need scrape samples; an idle/new process can show zero/no data until an action occurs. Financial reports query the database and survive restarts. There is no separate revenue gauge or PDF-pages-processed counter.

Built-in metrics include HTTP requests, JVM memory/GC, uptime, and Hikari pool activity. The active-connection stat aggregates to one series before its zero fallback, avoiding duplicate values. Heap charts aggregate pools and exclude undefined maximum values, producing one used/max legend pair.

## Configuration

- `src/main/resources/application.yml`: management port and exposed endpoints.
- `monitoring/prometheus/prometheus.yml`: scrape target and alert file.
- `monitoring/prometheus/alerts.yml`: app down, aggregated HTTP error fraction, aggregated heap use, pool pending requests, and maximum response time.
- `monitoring/grafana/provisioning/`: datasource and dashboard provider.
- `monitoring/grafana/dashboards/printmate-overview.json`: live overview queries/panels.

The HTTP error alert aggregates across request/status labels so a 5xx series is not divided by itself. The heap alert ignores undefined maxima. Promtool validated all five rules.

The admin dashboard reads its links from `PROMETHEUS_PUBLIC_URL` and `GRAFANA_PUBLIC_URL`. Normal Compose defaults to localhost ports 9090/3000, while the review overlay defaults to 9095/3005. Set these values to the browser-accessible URLs for the chosen environment. Standalone runs hide unconfigured monitoring links. The private management port is not offered as a browser link, and the dashboard does not claim a service is healthy merely because a URL is configured.

## Verified evidence

On 18 November 2026 Actuator reported UP, Prometheus successfully scraped the app, and Grafana datasource health returned OK. The PrintMate dashboard was provisioned and visually inspected with live availability, HTTP, JVM, and database data in the light theme. The full Compose smoke test also verified these connections after restarting the app/database. See `docs/images/monitoring-verified.jpg` and TESTING.md.

For the normal stack open [Prometheus](http://localhost:9090) and [Grafana](http://localhost:3000). The isolated review uses ports [9095](http://localhost:9095) and [3005](http://localhost:3005). Grafana credentials are environment-supplied; the review values are private in `data/verification/review.env`. Perform an upload and an order transition during the demo so business counters/rates have samples.
