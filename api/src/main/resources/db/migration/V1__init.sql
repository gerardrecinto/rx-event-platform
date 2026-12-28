create table prescription (
    id              uuid primary key,
    idempotency_key varchar(64)  not null unique,
    member_id       varchar(16)  not null,
    ndc             varchar(11)  not null,
    quantity        integer      not null check (quantity > 0),
    days_supply     integer      not null check (days_supply > 0),
    status          varchar(16)  not null check (status in ('PENDING', 'APPROVED', 'REJECTED')),
    reason          varchar(64),
    created_at      timestamptz  not null,
    updated_at      timestamptz  not null,
    version         bigint       not null
);

create table outbox (
    id             uuid primary key,
    topic          varchar(64) not null,
    message_key    varchar(64) not null,
    payload        text        not null,
    correlation_id varchar(64),
    created_at     timestamptz not null,
    published_at   timestamptz
);

-- The relay only ever reads unpublished rows, so index just those.
create index outbox_unpublished on outbox (created_at) where published_at is null;
