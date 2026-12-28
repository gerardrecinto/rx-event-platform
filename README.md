**Live demo and docs: https://gerardrecinto.github.io/rx-event-platform/**

# rx-event-platform

Synthetic pharmacy claim processing: a claim comes in over REST, gets decided through Kafka, and every decision leaves an audit record. Java 21, Spring Boot, Kafka, PostgreSQL, MongoDB, React and TypeScript.

[![ci](https://github.com/gerardrecinto/rx-event-platform/actions/workflows/ci.yml/badge.svg)](https://github.com/gerardrecinto/rx-event-platform/actions/workflows/ci.yml)
[![pages](https://github.com/gerardrecinto/rx-event-platform/actions/workflows/pages.yml/badge.svg)](https://gerardrecinto.github.io/rx-event-platform/)

All data is made up. This is a personal project: not a production system, not HIPAA certified, not formally audited for accessibility.

![Dashboard showing approved and rejected synthetic claims with an audit trail](docs/screenshot.png)

## Run it

Needs Docker with Compose (about 4 GB free) and Python 3.

```bash
git clone https://github.com/gerardrecinto/rx-event-platform && cd rx-event-platform
python3 scripts/rx.py init
docker compose up -d --build --wait
python3 scripts/rx.py smoke
```

The first build downloads dependencies and takes a few minutes. Then open http://localhost:8095 and paste the output of `python3 scripts/rx.py token`. Port taken? Add `WEB_PORT=8096` to `.env`.

The hosted demo is frontend only: it runs against an in-browser mock. The command above runs the real thing.

## How it works

```mermaid
flowchart LR
  UI[React dashboard] -->|REST + JWT| API[api]
  API -->|claim + outbox row, one transaction| PG[(PostgreSQL)]
  API -->|relay| S[[rx.submitted.v1]]
  S --> P[processor]
  P -->|audit, event id as key| M[(MongoDB)]
  P --> D[[rx.decided.v1]]
  D --> API
```

| Problem | What handles it |
|---|---|
| Client retries a POST | `Idempotency-Key`, unique in the database |
| Kafka is down when a claim arrives | Transactional outbox, published when the broker returns |
| Same event delivered twice | Deterministic decision id, audit keyed by event id, decide only from PENDING |
| Message that can never be processed | Retry with backoff, then a dead letter topic |
| Two writers on one claim | Optimistic locking |

## Check it

```bash
mvn -B verify                               # JDK 21; real Postgres, Kafka, Mongo, Oracle in containers
cd web && npm ci && npm test && npm run e2e # first time: npx playwright install chromium
python3 scripts/drill.py                    # stops processor, then Kafka, checks nothing is lost
./scripts/kind.sh                           # Kubernetes, needs kind and kubectl
docker compose --profile observability up -d # Prometheus :9090, Grafana :3000 (admin / DB_PASSWORD)
```

## Docs

[Architecture and UML](docs/architecture.md) · [Decisions and trade-offs](docs/decisions.md) · [API contract](docs/api/openapi.json) · [Threat model](docs/security.md) · [Testing](docs/testing.md) · [Performance](docs/performance.md) · [Accessibility](docs/accessibility.md) · [Operations and runbooks](docs/operations.md)

## Not covered

No Angular. No distributed tracing (correlation ids only). Local HS256 tokens stand in for an identity provider. The Oracle PL/SQL package is tested on its own and is not wired into the running services. Single node Kafka, no TLS between services.
