# Threat model

Scope: the local stack with synthetic data. Nothing here is a compliance claim.

| Threat | Control in the code | Still open |
|---|---|---|
| Anonymous or wrong-role access | JWT checked for signature, expiry and issuer; VIEWER, PHARMACIST, AUDITOR; unlisted routes denied | Local shared secret; anyone with `.env` can mint any role |
| Member id leaking | Masked in API responses, audit documents and logs | Stored in clear in Postgres and carried in clear on `rx.submitted.v1` |
| Replayed or altered submit | Idempotency key tied to the body, 409 on mismatch | Keys are not scoped per caller |
| Bad input | Bean validation, DB check constraints, search wildcards stripped | No rate limiting |
| Poison message | Dead letter topics | No replay tool or alert on the dead letter topics |
| Secrets in git | Generated into `.env` (0600, ignored); CI secret scan | Kubernetes Secrets are not encrypted at rest by default |
| Lateral movement | Default deny NetworkPolicy, non-root, read only root filesystem, no service account token | kind's default network plugin support varies; not verified by a blocked-traffic test |
| Sniffing | none | No TLS between browser, services, Kafka or databases |
| Vulnerable dependencies | SBOM, Trivy gate on fixable critical findings, `npm audit` on runtime deps | Dev dependency advisories are pinned away with `overrides` in web/package.json |

Unauthenticated by design: health, `/actuator/prometheus` and the API docs. Do not expose those outside a cluster.

With real member data this would need at least: encryption in transit and at rest, a real identity provider, per caller idempotency, tokenized member ids on the topic, access logging on reads, retention rules.
