-- ============================================================
--  Cloud Cost Optimizer — Database Schema
--  PostgreSQL + TimescaleDB
-- ============================================================

-- Extensions
CREATE EXTENSION IF NOT EXISTS "uuid-ossp";
CREATE EXTENSION IF NOT EXISTS timescaledb;

-- ─── Organizations (Multi-tenant) ────────────────────────────

CREATE TABLE organizations (
    id              UUID PRIMARY KEY DEFAULT uuid_generate_v4(),
    name            VARCHAR(255) NOT NULL,
    plan            VARCHAR(50)  NOT NULL DEFAULT 'FREE',
    aws_account_id  VARCHAR(50),
    gcp_project_id  VARCHAR(50),
    azure_sub_id    VARCHAR(50),
    created_at      TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at      TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

-- ─── Users ───────────────────────────────────────────────────

CREATE TABLE users (
    id              UUID PRIMARY KEY DEFAULT uuid_generate_v4(),
    org_id          UUID NOT NULL REFERENCES organizations(id) ON DELETE CASCADE,
    email           VARCHAR(255) NOT NULL UNIQUE,
    password_hash   VARCHAR(255),
    full_name       VARCHAR(255),
    role            VARCHAR(50) NOT NULL DEFAULT 'VIEWER',
    oauth_provider  VARCHAR(50),
    oauth_id        VARCHAR(255),
    active          BOOLEAN NOT NULL DEFAULT TRUE,
    created_at      TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    last_login      TIMESTAMPTZ
);

CREATE INDEX idx_users_org ON users(org_id);
CREATE INDEX idx_users_email ON users(email);

-- ─── Cost Records (Time-Series) ──────────────────────────────

CREATE TABLE cost_records (
    id              UUID NOT NULL DEFAULT uuid_generate_v4(),
    org_id          UUID NOT NULL REFERENCES organizations(id) ON DELETE CASCADE,
    provider        VARCHAR(50)  NOT NULL,
    service_name    VARCHAR(255) NOT NULL,
    region          VARCHAR(100),
    amount          DECIMAL(14,6) NOT NULL,
    currency        VARCHAR(3)   NOT NULL DEFAULT 'USD',
    usage_quantity  DECIMAL(14,6),
    usage_unit      VARCHAR(50),
    tags            JSONB,
    raw_data        JSONB,
    recorded_at     TIMESTAMPTZ NOT NULL
);

-- Convert to hypertable (TimescaleDB magic)
SELECT create_hypertable('cost_records', 'recorded_at');

-- Indexes
CREATE INDEX idx_cost_org_time   ON cost_records(org_id, recorded_at DESC);
CREATE INDEX idx_cost_service    ON cost_records(org_id, service_name, recorded_at DESC);
CREATE INDEX idx_cost_provider   ON cost_records(org_id, provider, recorded_at DESC);
CREATE INDEX idx_cost_tags       ON cost_records USING GIN(tags);

-- Daily rollup (continuous aggregate — auto-refreshes)
CREATE MATERIALIZED VIEW daily_cost_summary
WITH (timescaledb.continuous) AS
SELECT
    time_bucket('1 day', recorded_at)  AS day,
    org_id,
    provider,
    service_name,
    region,
    SUM(amount)                         AS total_cost,
    COUNT(*)                            AS record_count,
    currency
FROM cost_records
GROUP BY 1, 2, 3, 4, 5, 8
WITH NO DATA;

SELECT add_continuous_aggregate_policy('daily_cost_summary',
    start_offset => INTERVAL '3 days',
    end_offset   => INTERVAL '1 hour',
    schedule_interval => INTERVAL '1 hour'
);

-- ─── Anomalies ───────────────────────────────────────────────

CREATE TABLE anomalies (
    id              UUID PRIMARY KEY DEFAULT uuid_generate_v4(),
    org_id          UUID NOT NULL REFERENCES organizations(id) ON DELETE CASCADE,
    service_name    VARCHAR(255),
    provider        VARCHAR(50),
    severity        VARCHAR(20) NOT NULL DEFAULT 'MEDIUM',
    root_cause      TEXT,
    ai_explanation  TEXT,
    amount_spike    DECIMAL(14,6),
    baseline_amount DECIMAL(14,6),
    spike_pct       DECIMAL(8,2),
    detected_at     TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    resolved        BOOLEAN NOT NULL DEFAULT FALSE,
    resolved_at     TIMESTAMPTZ
);

CREATE INDEX idx_anomaly_org ON anomalies(org_id, detected_at DESC);

-- ─── Recommendations ─────────────────────────────────────────

CREATE TABLE recommendations (
    id                  UUID PRIMARY KEY DEFAULT uuid_generate_v4(),
    org_id              UUID NOT NULL REFERENCES organizations(id) ON DELETE CASCADE,
    title               VARCHAR(500) NOT NULL,
    description         TEXT,
    category            VARCHAR(100),
    service_name        VARCHAR(255),
    provider            VARCHAR(50),
    estimated_savings   DECIMAL(14,6),
    savings_period      VARCHAR(50) DEFAULT 'MONTHLY',
    priority            VARCHAR(20) DEFAULT 'MEDIUM',
    status              VARCHAR(50) DEFAULT 'PENDING',
    ai_generated        BOOLEAN DEFAULT TRUE,
    created_at          TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    applied_at          TIMESTAMPTZ
);

CREATE INDEX idx_rec_org ON recommendations(org_id, created_at DESC);

-- ─── Budget Rules ─────────────────────────────────────────────

CREATE TABLE budget_rules (
    id              UUID PRIMARY KEY DEFAULT uuid_generate_v4(),
    org_id          UUID NOT NULL REFERENCES organizations(id) ON DELETE CASCADE,
    name            VARCHAR(255) NOT NULL,
    service_filter  VARCHAR(255),
    provider_filter VARCHAR(50),
    tag_filter      JSONB,
    monthly_limit   DECIMAL(14,6) NOT NULL,
    alert_at_pct    INT NOT NULL DEFAULT 90,
    notify_email    VARCHAR(255),
    slack_webhook   VARCHAR(500),
    active          BOOLEAN NOT NULL DEFAULT TRUE,
    created_at      TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE INDEX idx_budget_org ON budget_rules(org_id);

-- ─── Alert History ────────────────────────────────────────────

CREATE TABLE alert_history (
    id              UUID PRIMARY KEY DEFAULT uuid_generate_v4(),
    org_id          UUID NOT NULL REFERENCES organizations(id) ON DELETE CASCADE,
    budget_rule_id  UUID REFERENCES budget_rules(id),
    type            VARCHAR(100) NOT NULL,
    message         TEXT,
    sent_to         VARCHAR(255),
    channel         VARCHAR(50),
    sent_at         TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

-- ─── Reports ──────────────────────────────────────────────────

CREATE TABLE reports (
    id              UUID PRIMARY KEY DEFAULT uuid_generate_v4(),
    org_id          UUID NOT NULL REFERENCES organizations(id) ON DELETE CASCADE,
    title           VARCHAR(500),
    report_type     VARCHAR(100) NOT NULL DEFAULT 'MONTHLY',
    period_start    TIMESTAMPTZ,
    period_end      TIMESTAMPTZ,
    file_path       VARCHAR(500),
    ai_summary      TEXT,
    status          VARCHAR(50) DEFAULT 'PENDING',
    created_at      TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    generated_at    TIMESTAMPTZ
);

-- ─── Seed Data (Demo org + admin user) ───────────────────────

INSERT INTO organizations (id, name, plan, aws_account_id)
VALUES ('00000000-0000-0000-0000-000000000001', 'Demo Organization', 'PRO', '123456789012');

-- Password = 'Admin@1234' (bcrypt hash)
INSERT INTO users (org_id, email, password_hash, full_name, role)
VALUES (
    '00000000-0000-0000-0000-000000000001',
    'admin@demo.com',
    '$2a$12$LQv3c1yqBWVHxkd0LHAkCOYz6TtxMQJqhN8/LewdBPj4J/kWUf2Ou',
    'Demo Admin',
    'ADMIN'
);
