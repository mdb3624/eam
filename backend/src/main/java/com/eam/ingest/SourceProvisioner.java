package com.eam.ingest;

import com.eam.tenant.TenantContextHolder;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.nio.charset.StandardCharsets;
import java.util.UUID;

/**
 * Creates the configured integration source at startup, or rotates its key. Only the configured key
 * works: every other source's key is disabled, keeping the source and its events. A revoked
 * (soft-deleted) source is never revived. The key is never logged.
 */
@Component
public class SourceProvisioner implements ApplicationRunner {

    private static final Logger LOG = LoggerFactory.getLogger(SourceProvisioner.class);
    private static final int MIN_KEY_LENGTH = 32;
    private static final int MAX_SOURCE_ID_LENGTH = 50;

    private final JdbcTemplate jdbc;
    private final TransactionTemplate transaction;
    private final IntegrationSourceLookup lookup;
    private final String sourceId;
    private final String tenantId;
    private final String key;

    public SourceProvisioner(JdbcTemplate jdbc, PlatformTransactionManager transactions,
                             IntegrationSourceLookup lookup,
                             @Value("${eam.ingest.source.source-id:}") String sourceId,
                             @Value("${eam.ingest.source.tenant-id:}") String tenantId,
                             @Value("${eam.ingest.source.key:}") String key) {
        this.jdbc = jdbc;
        this.transaction = new TransactionTemplate(transactions);
        this.lookup = lookup;
        this.sourceId = sourceId;
        this.tenantId = tenantId;
        this.key = key;
    }

    @Override
    public void run(ApplicationArguments args) {
        if (sourceId.isBlank() || tenantId.isBlank() || key.isBlank()) {
            if (!key.isBlank()) {
                LOG.warn("Integration source not provisioned: source id and tenant id are both required.");
            }
            exclusively(() -> disableKeysExcept(null));
            return;
        }
        if (key.length() < MIN_KEY_LENGTH) {
            throw new IllegalStateException("The integration source key must be at least 32 characters.");
        }
        if (sourceId.length() > MAX_SOURCE_ID_LENGTH) {
            throw new IllegalStateException("The integration source id must be at most 50 characters.");
        }
        UUID tenant = UUID.fromString(tenantId);
        String hash = Sha256.hex(key.getBytes(StandardCharsets.UTF_8));
        exclusively(() -> provision(tenant, hash));
    }

    private void provision(UUID tenant, String hash) {
        TenantContextHolder.setTenantId(tenant.toString());
        Integer known = jdbc.queryForObject(
                "SELECT count(*) FROM eam.tenants WHERE id = ? AND deleted_at IS NULL", Integer.class, tenant);
        if (known == null || known == 0) {
            LOG.warn("Integration source not provisioned and no key changed: tenant {} does not exist.", tenant);
            return;
        }
        if (lookup.isRevokedKey(hash)) {
            LOG.warn("Integration source not provisioned: the key belongs to a revoked source. Set a new key.");
            disableKeysExcept(null);
            return;
        }
        // Others first: a key moving between sources must be free before it is taken.
        disableKeysExcept(tenant);
        upsert(tenant, hash);
    }

    /** Disables every working key other than that of the configured source in {@code keptTenant}. */
    private void disableKeysExcept(UUID keptTenant) {
        for (IntegrationSourceLookup.Source source : lookup.findAllKeyed()) {
            String kept = source.tenantId().equals(keptTenant) ? sourceId : "";
            TenantContextHolder.setTenantId(source.tenantId().toString());
            jdbc.query("UPDATE eam.integration_sources SET key_hash = ?, updated_at = CURRENT_TIMESTAMP"
                            + " WHERE tenant_id = ? AND id = ? AND source_id <> ? AND deleted_at IS NULL"
                            + " RETURNING source_id",
                    rs -> {
                        logDisabledAfterCommit(rs.getString("source_id"), source.tenantId());
                    },
                    IntegrationSourceLookup.DISABLED_KEY_PREFIX + source.id(), source.tenantId(), source.id(), kept);
        }
    }

    /** A rolled-back start disables nothing, so the line is written only once the change commits. */
    private void logDisabledAfterCommit(String disabledSourceId, UUID tenant) {
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCommit() {
                LOG.warn("Disabled the key of integration source {} (tenant {}): it is not the configured"
                        + " source. Its events are kept.", disabledSourceId, tenant);
            }
        });
    }

    /** One transaction, and one instance at a time, so a start never leaves the keys half changed. */
    private void exclusively(Runnable work) {
        try {
            transaction.executeWithoutResult(status -> {
                jdbc.execute("SELECT pg_advisory_xact_lock(hashtext('eam.source-provisioning'))");
                work.run();
            });
        } finally {
            TenantContextHolder.clear();
        }
    }

    private void upsert(UUID tenant, String hash) {
        TenantContextHolder.setTenantId(tenant.toString());
        int updated = jdbc.update("UPDATE eam.integration_sources SET key_hash = ?, updated_at = CURRENT_TIMESTAMP"
                + " WHERE tenant_id = ? AND source_id = ? AND deleted_at IS NULL", hash, tenant, sourceId);
        if (updated == 0) {
            jdbc.update("INSERT INTO eam.integration_sources (id, tenant_id, source_id, key_hash)"
                    + " VALUES (?, ?, ?, ?)", UUID.randomUUID(), tenant, sourceId, hash);
        }
    }
}
