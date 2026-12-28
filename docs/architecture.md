# Architecture

Two deployables and a shared contract module. `api` owns claim state; `processor` owns decisions and audit. They share only the Kafka contracts in `common`.

## Components

```mermaid
flowchart TB
  subgraph web[web: nginx + React]
    UI[Dashboard]
  end
  subgraph api[api :8080]
    C[PrescriptionController] --> S[PrescriptionService]
    R[OutboxRelay]
    L[DecisionListener]
  end
  subgraph proc[processor :8081]
    SL[SubmittedListener] --> E[EligibilityService]
    A[AuditController]
  end
  UI --> C
  UI --> A
  S --> PG[(PostgreSQL)]
  R --> PG
  L --> PG
  R --> T1[[rx.submitted.v1]] --> SL
  SL --> M[(MongoDB)]
  A --> M
  SL --> T2[[rx.decided.v1]] --> L
  T1 -. retries spent .-> X1[[rx.submitted.v1-dlt]]
  T2 -. retries spent .-> X2[[rx.decided.v1-dlt]]
```

## Classes

```mermaid
classDiagram
  class EligibilityService { +decide(Submitted) Decided }
  class EligibilityRule { <<interface>> +reject(Submitted) Optional~String~ }
  class Prescription { -version long +decide(approved, reason) boolean }
  class PrescriptionService { +submit(key, member, ndc, qty, days) Result }
  class OutboxRelay { +publish() }
  class OutboxMessage { +markPublished() }
  EligibilityService o-- "1..*" EligibilityRule : injected
  PrescriptionService ..> Prescription : creates
  PrescriptionService ..> OutboxMessage : same transaction
  OutboxRelay ..> OutboxMessage : reads unpublished
```

## One claim, start to finish

```mermaid
sequenceDiagram
  participant U as Client
  participant A as api
  participant DB as PostgreSQL
  participant K as Kafka
  participant P as processor
  participant M as MongoDB
  U->>A: POST /api/v1/prescriptions (Idempotency-Key)
  A->>DB: insert prescription + outbox (one transaction)
  A-->>U: 201 PENDING
  A->>DB: lock unpublished rows (SKIP LOCKED)
  A->>K: rx.submitted.v1
  A->>DB: mark published after broker ack
  K->>P: claim
  P->>M: save audit, _id = eventId
  P->>K: rx.decided.v1
  K->>A: decision
  A->>DB: PENDING to APPROVED or REJECTED
```

## Data

| Store | What | Notes |
|---|---|---|
| PostgreSQL `prescription` | current claim state | unique `idempotency_key`, `version` for optimistic locking, [migrations](../api/src/main/resources/db/migration) |
| PostgreSQL `outbox` | events not yet published | partial index on unpublished rows |
| MongoDB `audit` | one document per source event | index on `prescriptionId, recordedAt` |
| Oracle `claim_ledger`, `claims_pkg` | [PL/SQL reporting example](../db/oracle) | tested against Oracle Free, not used by the services |

## Schema evolution

The topic name carries the major version. New optional fields are allowed. A breaking change goes to a `.v2` topic, consumers move first, then the producer.
