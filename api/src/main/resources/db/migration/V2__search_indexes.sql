-- The dashboard lists newest first, usually filtered by status. See docs/performance.md.
create index prescription_status_created on prescription (status, created_at desc, id desc);
create index prescription_created on prescription (created_at desc, id desc);
