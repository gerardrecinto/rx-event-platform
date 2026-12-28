# Decisions and trade-offs

| Chose | Over | Why | Cost | Switch when |
|---|---|---|---|---|
| Transactional outbox | Publish inside the request | A broker outage must not lose or reject a claim | Polling delay up to 500 ms, a table that needs purging (not built) | Volume makes polling hurt: use CDC (Debezium) |
| At-least-once plus idempotent consumers | Kafka transactions | State lives in Postgres and Mongo, which Kafka transactions do not cover | Every consumer must stay idempotent | A pipeline that is Kafka in, Kafka out only |
| Two services | One, or one per step | Eligibility scales and fails separately from the API | Two deploys, a contract to version | Stay at two until a part has its own owner or load |
| PostgreSQL for claim state | MongoDB | Needs unique keys, locking and transactions | Schema migrations | Never for this data |
| MongoDB for audit | A Postgres table | Append only documents whose shape can grow | A second database to run | If running it costs more than it helps: move to Postgres JSONB |
| REST 201 then poll | Holding the request open | The decision is asynchronous and may wait out an outage | Clients must poll | Clients need push: add SSE |
| HS256 shared secret locally | Running an identity server | Keeps the quick start to three commands | Not how production should verify tokens | Any shared environment: `issuer-uri` with asymmetric keys |
| React only | React and Angular | One UI done properly | No Angular evidence here | A team that runs Angular |
