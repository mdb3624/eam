package com.eam.ingest;

// Story: US-004. AC 1 (immutability), AC 4 (key lookup), tenant isolation and grants.

import com.eam.support.AbstractPostgresIT;
import com.eam.support.IngestSeed;
import com.eam.support.TenantSeed;
import org.junit.jupiter.api.Test;

import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class IngestSchemaIT extends AbstractPostgresIT {

    private record Seeded(UUID tenantId, UUID sourceId, UUID eventId) {
    }

    private Seeded seed() throws Exception {
        UUID tenantId = UUID.randomUUID();
        TenantSeed.seedTenant(tenantId);
        UUID sourceId = IngestSeed.seedSource(tenantId, "SCADA-PILOT", "schema-key-" + tenantId);
        UUID eventId = UUID.randomUUID();
        try (Connection admin = adminConnection(); Statement statement = admin.createStatement()) {
            statement.executeUpdate("INSERT INTO eam.raw_events (id, tenant_id, source_fk, message_id, payload,"
                    + " payload_sha256, parse_status) VALUES ('" + eventId + "', '" + tenantId + "', '" + sourceId
                    + "', 'MSG-1', '\\x7b7d', 'abc', 'RECEIVED')");
        }
        return new Seeded(tenantId, sourceId, eventId);
    }

    @Test
    void rawEventsCannotBeChangedOrDeletedEvenByTheAdmin() throws Exception {
        Seeded seeded = seed();
        try (Connection admin = adminConnection(); Statement statement = admin.createStatement()) {
            assertThatThrownBy(() -> statement.executeUpdate(
                    "UPDATE eam.raw_events SET message_id = 'x' WHERE id = '" + seeded.eventId() + "'"))
                    .hasMessageContaining("immutable");
            assertThatThrownBy(() -> statement.executeUpdate(
                    "DELETE FROM eam.raw_events WHERE id = '" + seeded.eventId() + "'"))
                    .hasMessageContaining("immutable");
        }
    }

    @Test
    void runtimeRoleSeesOnlyItsOwnTenantAndCannotUpdateRawEvents() throws Exception {
        Seeded mine = seed();
        Seeded other = seed();
        try (Connection runtime = runtimeConnection(mine.tenantId()); Statement statement = runtime.createStatement()) {
            try (ResultSet rs = statement.executeQuery("SELECT count(*) FROM eam.raw_events WHERE id IN ('"
                    + mine.eventId() + "', '" + other.eventId() + "')")) {
                rs.next();
                assertThat(rs.getInt(1)).isEqualTo(1);
            }
            assertThatThrownBy(() -> statement.executeUpdate("UPDATE eam.raw_events SET message_id = 'x'"))
                    .isInstanceOf(SQLException.class).hasMessageContaining("permission denied");
        }
    }

    private UUID seedConflict(Seeded seeded) throws Exception {
        UUID id = UUID.randomUUID();
        try (Connection admin = adminConnection(); Statement statement = admin.createStatement()) {
            statement.executeUpdate(conflictInsert(id, seeded.tenantId(), seeded.eventId()));
        }
        return id;
    }

    private String conflictInsert(UUID id, UUID tenantId, UUID eventId) {
        return "INSERT INTO eam.raw_event_conflicts (id, tenant_id, raw_event_id, payload, payload_sha256)"
                + " VALUES ('" + id + "', '" + tenantId + "', '" + eventId + "', '\\x7b7d', 'def')";
    }

    private int count(Statement statement, String table, UUID first, UUID second) throws SQLException {
        try (ResultSet rs = statement.executeQuery(
                "SELECT count(*) FROM eam." + table + " WHERE id IN ('" + first + "', '" + second + "')")) {
            rs.next();
            return rs.getInt(1);
        }
    }

    @Test
    void runtimeRoleSeesAndChangesOnlyItsOwnSources() throws Exception {
        Seeded mine = seed();
        Seeded other = seed();
        try (Connection runtime = runtimeConnection(mine.tenantId()); Statement statement = runtime.createStatement()) {
            assertThat(count(statement, "integration_sources", mine.sourceId(), other.sourceId())).isEqualTo(1);
            assertThat(statement.executeUpdate("UPDATE eam.integration_sources SET source_id = 'TAKEN'"
                    + " WHERE id = '" + other.sourceId() + "'")).isZero();
            assertThatThrownBy(() -> statement.executeUpdate(
                    "INSERT INTO eam.integration_sources (id, tenant_id, source_id, key_hash) VALUES ('"
                            + UUID.randomUUID() + "', '" + other.tenantId() + "', 'PLANTED', 'planted-"
                            + UUID.randomUUID() + "')"))
                    .hasMessageContaining("row-level security");
        }
    }

    @Test
    void runtimeRoleSeesAndAddsOnlyItsOwnConflicts() throws Exception {
        Seeded mine = seed();
        Seeded other = seed();
        UUID myConflict = seedConflict(mine);
        UUID otherConflict = seedConflict(other);
        try (Connection runtime = runtimeConnection(mine.tenantId()); Statement statement = runtime.createStatement()) {
            assertThat(count(statement, "raw_event_conflicts", myConflict, otherConflict)).isEqualTo(1);
            assertThatThrownBy(() -> statement.executeUpdate(
                    conflictInsert(UUID.randomUUID(), other.tenantId(), other.eventId())))
                    .hasMessageContaining("row-level security");
        }
    }

    @Test
    void conflictingCopiesCannotBeChangedOrDeletedEvenByTheAdmin() throws Exception {
        UUID conflict = seedConflict(seed());
        try (Connection admin = adminConnection(); Statement statement = admin.createStatement()) {
            assertThatThrownBy(() -> statement.executeUpdate(
                    "UPDATE eam.raw_event_conflicts SET payload_sha256 = 'x' WHERE id = '" + conflict + "'"))
                    .hasMessageContaining("immutable");
            assertThatThrownBy(() -> statement.executeUpdate(
                    "DELETE FROM eam.raw_event_conflicts WHERE id = '" + conflict + "'"))
                    .hasMessageContaining("immutable");
        }
    }

    @Test
    void lookupRoleReadsOnlyTheKeyColumns()throws Exception {
        seed();
        try (Connection login = loginLookupConnection(); Statement statement = login.createStatement()) {
            try (ResultSet rs = statement.executeQuery(
                    "SELECT id, tenant_id, key_hash, deleted_at FROM eam.integration_sources")) {
                assertThat(rs.next()).isTrue();
            }
            assertThatThrownBy(() -> statement.executeQuery("SELECT source_id FROM eam.integration_sources"))
                    .hasMessageContaining("permission denied");
        }
        try (Connection login = loginLookupConnection(); Statement statement = login.createStatement()) {
            assertThatThrownBy(() -> statement.executeQuery("SELECT 1 FROM eam.raw_events"))
                    .hasMessageContaining("permission denied");
        }
    }
}
