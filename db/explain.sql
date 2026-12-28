-- Dashboard query on 500,000 synthetic rows, with and without its index. Run: see docs/performance.md
create schema if not exists bench;
drop table if exists bench.prescription;
create table bench.prescription as
select gen_random_uuid() as id, 'SYN-' || lpad((g % 100000)::text, 6, '0') as member_id,
       (array['APPROVED','APPROVED','APPROVED','APPROVED','APPROVED','APPROVED','APPROVED','APPROVED','REJECTED','PENDING'])[1 + g % 10] as status,
       timestamptz '2026-01-01' + g * interval '1 second' as created_at
from generate_series(1, 500000) g;
analyze bench.prescription;
\echo === without index
explain (analyze, buffers) select * from bench.prescription where status = 'PENDING' order by created_at desc, id desc limit 20;
create index on bench.prescription (status, created_at desc, id desc);
analyze bench.prescription;
\echo === with index
explain (analyze, buffers) select * from bench.prescription where status = 'PENDING' order by created_at desc, id desc limit 20;
drop schema bench cascade;
