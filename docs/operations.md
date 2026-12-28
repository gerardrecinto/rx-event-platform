# Operations

## Signals

| Signal | Metric |
|---|---|
| Consumer lag | `kafka_consumer_fetch_manager_records_lag_max` |
| Decisions | `rx_processed_total`, `rx_decided_total` by outcome |
| Latency and errors | `http_server_requests_seconds` |
| PostgreSQL | `pg_stat_activity_count`, `pg_stat_database_xact_commit` |

Logs are ECS JSON on stdout with `correlationId`, ready for Filebeat or any ELK shipper. No alerts are defined.

## Runbooks

**Claims stuck PENDING**
1. `docker compose ps`: is processor or Kafka down? Start it. Held claims drain by themselves.
2. Unpublished rows: `select count(*), min(created_at) from outbox where published_at is null;` Growing means the relay cannot reach Kafka; look for `outbox publish failed`.
3. Rows published but still pending: check consumer lag and `rx.submitted.v1-dlt`.

**Messages on a dead letter topic**
```bash
docker compose exec kafka /opt/kafka/bin/kafka-console-consumer.sh --bootstrap-server localhost:19092 \
  --topic rx.submitted.v1-dlt --from-beginning --property print.headers=true
```
The headers carry the exception. Fix the cause, then republish to the original topic. Consumers are idempotent.

**Follow one request**
`docker compose logs api processor | grep <correlationId>`. The id is on the audit entry.

## Shutdown

Both services drain active requests on SIGTERM. A consumer killed mid message redelivers it.

## Splunk (example, not tested against a Splunk server)

```ini
# props.conf
[rx:ecs]
KV_MODE = json
TIME_PREFIX = "@timestamp":"
TRUNCATE = 20000
```

```
index=rx sourcetype=rx:ecs "log.level"=ERROR | stats count by "service.name"
index=rx sourcetype=rx:ecs correlationId="<id>" | sort _time
```

## Kubernetes

`deploy/k8s` has startup, liveness and readiness probes, requests and a memory limit, HPA and NetworkPolicies. The HPA needs metrics-server, which kind does not ship, so scaling was not exercised. `local-data.yaml` is throwaway: no volumes.
