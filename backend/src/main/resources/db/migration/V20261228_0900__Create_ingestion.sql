-- US-004: raw event retention. Raw events and conflicting copies are immutable: the runtime role gets
-- no UPDATE, and a trigger rejects UPDATE and DELETE for every role.

CREATE TABLE eam.integration_sources (
    id         UUID PRIMARY KEY,
    tenant_id  UUID        NOT NULL REFERENCES eam.tenants (id),
    source_id  VARCHAR(50) NOT NULL,
    key_hash   VARCHAR(64) NOT NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    deleted_at TIMESTAMPTZ,
    CONSTRAINT uq_integration_sources_key UNIQUE (key_hash),
    CONSTRAINT uq_integration_sources_tenant_id UNIQUE (tenant_id, id)
);
CREATE UNIQUE INDEX uq_integration_sources_active ON eam.integration_sources (tenant_id, source_id)
    WHERE deleted_at IS NULL;
CREATE INDEX idx_integration_sources_tenant_deleted ON eam.integration_sources (tenant_id, deleted_at);

CREATE TABLE eam.raw_events (
    id             UUID PRIMARY KEY,
    tenant_id      UUID        NOT NULL,
    source_fk      UUID        NOT NULL,
    message_id     VARCHAR(200),
    payload        BYTEA       NOT NULL,
    payload_sha256 VARCHAR(64) NOT NULL,
    parse_status   VARCHAR(10) NOT NULL,
    received_at    TIMESTAMPTZ NOT NULL DEFAULT clock_timestamp(),
    deleted_at     TIMESTAMPTZ,
    CONSTRAINT raw_events_parse_status_check CHECK (parse_status IN ('RECEIVED', 'INVALID')),
    CONSTRAINT uq_raw_events_tenant_id UNIQUE (tenant_id, id),
    CONSTRAINT fk_raw_events_source FOREIGN KEY (tenant_id, source_fk)
        REFERENCES eam.integration_sources (tenant_id, id)
);
CREATE UNIQUE INDEX uq_raw_events_message ON eam.raw_events (tenant_id, source_fk, message_id)
    WHERE message_id IS NOT NULL;
CREATE UNIQUE INDEX uq_raw_events_unidentified ON eam.raw_events (tenant_id, source_fk, payload_sha256)
    WHERE message_id IS NULL;
CREATE INDEX idx_raw_events_tenant_deleted ON eam.raw_events (tenant_id, deleted_at);

CREATE TABLE eam.raw_event_conflicts (
    id             UUID PRIMARY KEY,
    tenant_id      UUID        NOT NULL,
    raw_event_id   UUID        NOT NULL,
    payload        BYTEA       NOT NULL,
    payload_sha256 VARCHAR(64) NOT NULL,
    received_at    TIMESTAMPTZ NOT NULL DEFAULT clock_timestamp(),
    deleted_at     TIMESTAMPTZ,
    CONSTRAINT uq_raw_event_conflicts_copy UNIQUE (tenant_id, raw_event_id, payload_sha256),
    CONSTRAINT fk_raw_event_conflicts_event FOREIGN KEY (tenant_id, raw_event_id)
        REFERENCES eam.raw_events (tenant_id, id)
);
CREATE INDEX idx_raw_event_conflicts_tenant_deleted ON eam.raw_event_conflicts (tenant_id, deleted_at);

CREATE FUNCTION eam.reject_change() RETURNS trigger
    LANGUAGE plpgsql AS
$$
BEGIN
    RAISE EXCEPTION '% rows are immutable', TG_TABLE_NAME USING ERRCODE = 'restrict_violation';
END;
$$;

CREATE TRIGGER trg_raw_events_immutable BEFORE UPDATE OR DELETE ON eam.raw_events
    FOR EACH ROW EXECUTE FUNCTION eam.reject_change();
CREATE TRIGGER trg_raw_event_conflicts_immutable BEFORE UPDATE OR DELETE ON eam.raw_event_conflicts
    FOR EACH ROW EXECUTE FUNCTION eam.reject_change();

ALTER TABLE eam.integration_sources ENABLE ROW LEVEL SECURITY;
ALTER TABLE eam.raw_events ENABLE ROW LEVEL SECURITY;
ALTER TABLE eam.raw_event_conflicts ENABLE ROW LEVEL SECURITY;

CREATE POLICY integration_sources_tenant_isolation ON eam.integration_sources
    FOR ALL TO eam_runtime
    USING (tenant_id = NULLIF(current_setting('app.current_tenant', true), '')::uuid)
    WITH CHECK (tenant_id = NULLIF(current_setting('app.current_tenant', true), '')::uuid);
CREATE POLICY raw_events_tenant_isolation ON eam.raw_events
    FOR ALL TO eam_runtime
    USING (tenant_id = NULLIF(current_setting('app.current_tenant', true), '')::uuid)
    WITH CHECK (tenant_id = NULLIF(current_setting('app.current_tenant', true), '')::uuid);
CREATE POLICY raw_event_conflicts_tenant_isolation ON eam.raw_event_conflicts
    FOR ALL TO eam_runtime
    USING (tenant_id = NULLIF(current_setting('app.current_tenant', true), '')::uuid)
    WITH CHECK (tenant_id = NULLIF(current_setting('app.current_tenant', true), '')::uuid);

GRANT SELECT, INSERT, UPDATE ON eam.integration_sources TO eam_runtime;
GRANT SELECT, INSERT ON eam.raw_events, eam.raw_event_conflicts TO eam_runtime;

-- Pre-auth: find the tenant for a source key before any tenant is known (same role as login lookup).
GRANT SELECT (id, tenant_id, key_hash, deleted_at) ON eam.integration_sources TO eam_login_lookup;
CREATE POLICY integration_sources_key_lookup ON eam.integration_sources
    FOR SELECT TO eam_login_lookup
    USING (true);
