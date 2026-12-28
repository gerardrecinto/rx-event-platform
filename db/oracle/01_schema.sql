CREATE TABLE claim_ledger (
    prescription_id  VARCHAR2(36)  PRIMARY KEY,
    member_ref       VARCHAR2(16)  NOT NULL,
    status           VARCHAR2(16)  NOT NULL CHECK (status IN ('APPROVED', 'REJECTED')),
    reason           VARCHAR2(64)  NOT NULL,
    decided_on       DATE          NOT NULL
)
/
CREATE INDEX claim_ledger_day ON claim_ledger (decided_on, status)
/
CREATE TABLE daily_summary (
    summary_day   DATE          NOT NULL,
    status        VARCHAR2(16)  NOT NULL,
    reason        VARCHAR2(64)  NOT NULL,
    claim_count   NUMBER(12)    NOT NULL,
    CONSTRAINT daily_summary_pk PRIMARY KEY (summary_day, status, reason)
)
/
