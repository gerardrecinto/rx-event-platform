# Testing

| Layer | Count | What it proves |
|---|---|---|
| Unit: eligibility rules, outbox relay | 7 | Rules and relay behavior (JUnit 5, Mockito) |
| Integration: api | 8 flow and PL/SQL tests | Real Postgres, Kafka and Oracle via Testcontainers: idempotency, roles, validation, dead letter, API contract |
| Integration: processor | 3 | Real Kafka and MongoDB: decisions, redelivery, audit access |
| Jest + Testing Library + jest-axe | 5 | UI states |
| Playwright + axe | 4 | Two flows on desktop and phone, built demo (mock API) |
| Smoke and drill | scripts | Full stack through nginx, processor and Kafka outages |

CI runs all of it. Coverage reports are attached to each run. At the first full run: api 95% instructions and 70% branches, processor 96% and 63%. Branch coverage is the weak spot.

Not tested: load or soak, multi broker failover, browser tests against the live backend (checked by hand once).
