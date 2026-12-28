package com.eam.ingest;

import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import javax.sql.DataSource;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Pre-auth key lookup (also the startup scan for other keys), run as eam_login_lookup (column-level SELECT; cross-tenant by design).
 * The template is built here and never exposed as a bean.
 */
@Repository
public class IntegrationSourceLookup {

    /** Marks a key_hash that no key can match. */
    static final String DISABLED_KEY_PREFIX = "disabled-";

    public record Source(UUID id, UUID tenantId) {
    }

    private final JdbcTemplate jdbc;

    public IntegrationSourceLookup(@Qualifier("loginLookupDataSource") DataSource loginLookupDataSource) {
        this.jdbc = new JdbcTemplate(loginLookupDataSource);
    }

    public Optional<Source> findActiveByKeyHash(String keyHash) {
        return jdbc.query(
                "SELECT id, tenant_id FROM eam.integration_sources WHERE key_hash = ? AND deleted_at IS NULL",
                (rs, i) -> new Source(rs.getObject("id", UUID.class), rs.getObject("tenant_id", UUID.class)),
                keyHash).stream().findFirst();
    }

    /** Every active source that still has a working key, in any tenant. */
    public List<Source> findAllKeyed() {
        return jdbc.query(
                "SELECT id, tenant_id FROM eam.integration_sources WHERE deleted_at IS NULL AND key_hash NOT LIKE ?",
                (rs, i) -> new Source(rs.getObject("id", UUID.class), rs.getObject("tenant_id", UUID.class)),
                DISABLED_KEY_PREFIX + "%");
    }

    public boolean isRevokedKey(String keyHash) {
        return Boolean.TRUE.equals(jdbc.queryForObject(
                "SELECT EXISTS (SELECT 1 FROM eam.integration_sources WHERE key_hash = ? AND deleted_at IS NOT NULL)",
                Boolean.class, keyHash));
    }
}
