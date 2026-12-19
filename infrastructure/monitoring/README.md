# Monitoring

The backend emits structured JSON logs with sensitive-field redaction and exposes:

- `GET /api/v1/health` — liveness (no database dependency)
- `GET /api/v1/health/ready` — readiness (executes `SELECT 1` against the database)

Docker Compose health checks call the readiness endpoint. Logs include `event`,
`request_id`, `method`, `path`, `status_code`, and `duration_ms` for HTTP requests,
without request bodies, query strings, authorization headers, or secrets.

No Prometheus exporter or metrics scrape configuration is included because the backend
does not yet expose a `/metrics` endpoint; shipping a scrape config for a non-existent
endpoint would be misleading. Add an instrumented exporter before introducing
Prometheus/Grafana dashboards.
