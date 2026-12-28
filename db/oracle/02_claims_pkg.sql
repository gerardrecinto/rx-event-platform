CREATE OR REPLACE PACKAGE claims_pkg AS
    e_bad_status EXCEPTION;
    PRAGMA EXCEPTION_INIT(e_bad_status, -20001);

    -- Safe to call again for a redelivered event.
    PROCEDURE record_decision(p_id VARCHAR2, p_member VARCHAR2, p_status VARCHAR2,
                              p_reason VARCHAR2, p_decided_on DATE);
    -- Rebuilds one day's totals and returns the number of claims summarised.
    FUNCTION rebuild_summary(p_day DATE) RETURN NUMBER;
END claims_pkg;
/
CREATE OR REPLACE PACKAGE BODY claims_pkg AS
    PROCEDURE record_decision(p_id VARCHAR2, p_member VARCHAR2, p_status VARCHAR2,
                              p_reason VARCHAR2, p_decided_on DATE) IS
    BEGIN
        IF p_status NOT IN ('APPROVED', 'REJECTED') THEN
            RAISE_APPLICATION_ERROR(-20001, 'status must be APPROVED or REJECTED');
        END IF;
        INSERT INTO claim_ledger (prescription_id, member_ref, status, reason, decided_on)
        VALUES (p_id, p_member, p_status, p_reason, p_decided_on);
    EXCEPTION
        WHEN DUP_VAL_ON_INDEX THEN
            NULL; -- first decision wins
    END record_decision;

    FUNCTION rebuild_summary(p_day DATE) RETURN NUMBER IS
        v_total NUMBER;
    BEGIN
        DELETE FROM daily_summary WHERE summary_day = TRUNC(p_day);
        INSERT INTO daily_summary (summary_day, status, reason, claim_count)
        SELECT TRUNC(p_day), status, reason, COUNT(*)
          FROM claim_ledger
         WHERE decided_on >= TRUNC(p_day) AND decided_on < TRUNC(p_day) + 1
         GROUP BY status, reason;
        SELECT NVL(SUM(claim_count), 0) INTO v_total FROM daily_summary WHERE summary_day = TRUNC(p_day);
        RETURN v_total;
    END rebuild_summary;
END claims_pkg;
/
