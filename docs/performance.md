# Performance

One laptop (Apple M4, Docker Desktop with 4 CPUs and about 6 GB), everything on it. Treat these as before and after comparisons, not capacity numbers.

## Dashboard query, 500,000 rows

The newest 20 PENDING claims (10% of rows). Script: [db/explain.sql](../db/explain.sql)

```bash
docker compose exec -T postgres psql -U rx -d rx -q < db/explain.sql
```

| | Plan | Buffers | Execution time, 7 runs |
|---|---|---|---|
| No index | Parallel seq scan + top-N sort | 4,866 pages | 17 to 256 ms (median 25) |
| Index `(status, created_at desc, id desc)` | Index scan | 5 pages | 0.05 to 0.49 ms |

The 256 ms and 100 ms runs were on a cold or busy cache; the page count is the steadier signal. The list endpoint also runs a `count(*)` for paging, which this does not measure and which will grow with the table.

## Claim latency

200 claims, one at a time, through nginx:

| | p50 | p95 |
|---|---|---|
| POST accepted | 7 ms | 32 ms |
| Submit to decision | 512 ms | 599 ms |

Decision time is mostly the 500 ms outbox poll. Lowering `rx.outbox.delay` trades database polling for latency. Throughput under concurrency was not measured.
