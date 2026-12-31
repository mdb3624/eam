package com.eam.ingest;

// Story: US-004. AC 4: how a source and its key come to exist.

import com.eam.support.AbstractPostgresIT;
import com.eam.support.IngestSeed;
import com.eam.support.TenantSeed;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.PlatformTransactionManager;

import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@ExtendWith(OutputCaptureExtension.class)
class SourceProvisionerIT extends AbstractPostgresIT {

    @Autowired
    private JdbcTemplate jdbc;
    @Autowired
    private PlatformTransactionManager transactions;
    @Autowired
    private IntegrationSourceLookup lookup;

    private void provision(String sourceId, String tenantId, String key) {
        new SourceProvisioner(jdbc, transactions, lookup, sourceId, tenantId, key).run(null);
    }

    private List<String> hashes(UUID tenantId) throws Exception {
        return column("key_hash", tenantId);
    }

    private List<String> column(String name, UUID tenantId) throws Exception {
        try (Connection admin = adminConnection(); Statement statement = admin.createStatement();
             ResultSet rs = statement.executeQuery(
                     "SELECT " + name + " FROM eam.integration_sources WHERE tenant_id = '" + tenantId + "'")) {
            List<String> values = new ArrayList<>();
            while (rs.next()) {
                values.add(rs.getString(1));
            }
            return values;
        }
    }

    private UUID tenant() throws Exception {
        UUID tenantId = UUID.randomUUID();
        TenantSeed.seedTenant(tenantId);
        return tenantId;
    }

    private static String newKey() {
        return "provisioned-key-" + UUID.randomUUID();
    }

    private boolean accepted(String key) throws Exception {
        return lookup.findActiveByKeyHash(IngestSeed.hash(key)).isPresent();
    }

    private void revoke(UUID tenantId) throws Exception {
        try (Connection admin = adminConnection(); Statement statement = admin.createStatement()) {
            statement.executeUpdate("UPDATE eam.integration_sources SET deleted_at = CURRENT_TIMESTAMP"
                    + " WHERE tenant_id = '" + tenantId + "'");
        }
    }

    @Test
    void unsettingTheKeyStopsItWorkingAndKeepsTheSource() throws Exception {
        UUID tenantId = tenant();
        String key = newKey();
        provision("SCADA-PILOT", tenantId.toString(), key);

        provision("SCADA-PILOT", tenantId.toString(), "");

        assertThat(accepted(key)).isFalse();
        assertThat(column("deleted_at", tenantId)).containsExactly((String) null);

        provision("SCADA-PILOT", tenantId.toString(), key);
        assertThat(accepted(key)).isTrue();
        assertThat(column("id", tenantId)).hasSize(1);
    }

    @Test
    void onlyTheConfiguredSourceHasAWorkingKey() throws Exception {
        UUID tenantId = tenant();
        String first = newKey();
        String second = newKey();
        provision("SCADA-PILOT", tenantId.toString(), first);

        provision("SCADA-2", tenantId.toString(), second);
        assertThat(accepted(first)).isFalse();
        assertThat(accepted(second)).isTrue();

        UUID otherTenant = tenant();
        provision("SCADA-2", otherTenant.toString(), second);
        assertThat(lookup.findActiveByKeyHash(IngestSeed.hash(second)))
                .get().extracting(IntegrationSourceLookup.Source::tenantId).isEqualTo(otherTenant);
    }

    @Test
    void aRevokedKeyStaysRevokedAndStartupStillSucceeds() throws Exception {
        UUID tenantId = tenant();
        String key = newKey();
        provision("SCADA-PILOT", tenantId.toString(), key);
        revoke(tenantId);

        provision("SCADA-PILOT", tenantId.toString(), key);

        assertThat(accepted(key)).isFalse();

        String replacement = newKey();
        provision("SCADA-PILOT", tenantId.toString(), replacement);
        assertThat(accepted(replacement)).isTrue();

        provision("SCADA-PILOT", tenantId.toString(), key);
        assertThat(accepted(key)).isFalse();
        assertThat(accepted(replacement)).isFalse();
    }

    // CHG-010

    private void execute(String sql) throws Exception {
        try (Connection admin = adminConnection(); Statement statement = admin.createStatement()) {
            statement.execute(sql);
        }
    }

    @Test
    void aConfigurationThatCannotBeProvisionedLeavesTheWorkingKeyAlone() throws Exception {
        UUID tenantId = tenant();
        String key = newKey();
        provision("SCADA-PILOT", tenantId.toString(), key);

        provision("SCADA-PILOT", UUID.randomUUID().toString(), newKey());
        assertThat(accepted(key)).isTrue();

        assertThatThrownBy(() -> provision("S".repeat(51), tenantId.toString(), newKey()))
                .isInstanceOf(IllegalStateException.class).hasMessageContaining("50");
        assertThat(accepted(key)).isTrue();
    }

    @Test
    void aFailurePartWayRollsBackTheDisabling(CapturedOutput output) throws Exception {
        UUID tenantId = tenant();
        String key = newKey();
        provision("SCADA-PILOT", tenantId.toString(), key);
        execute("CREATE FUNCTION eam.test_refuse() RETURNS trigger LANGUAGE plpgsql AS "
                + "$$ BEGIN RAISE EXCEPTION 'refused'; END; $$");
        try {
            execute("CREATE TRIGGER trg_test_refuse BEFORE INSERT ON eam.integration_sources "
                    + "FOR EACH ROW WHEN (NEW.source_id = 'REFUSED') EXECUTE FUNCTION eam.test_refuse()");

            int beforeFailure = output.getAll().length();

            assertThatThrownBy(() -> provision("REFUSED", tenantId.toString(), newKey()))
                    .hasMessageContaining("refused");

            assertThat(accepted(key)).isTrue();
            // CHG-013: nothing was disabled, so nothing may say it was.
            assertThat(output.getAll().substring(beforeFailure)).doesNotContain("Disabled the key");
        } finally {
            execute("DROP TRIGGER IF EXISTS trg_test_refuse ON eam.integration_sources");
            execute("DROP FUNCTION eam.test_refuse()");
        }
    }

    @Test
    void disablingAKeyIsLoggedWithoutTheKey(CapturedOutput output) throws Exception {
        UUID tenantId = tenant();
        String key = newKey();
        provision("SCADA-LOGGED", tenantId.toString(), key);

        provision("SCADA-LOGGED", tenantId.toString(), "");

        assertThat(output).contains("Disabled the key of integration source SCADA-LOGGED (tenant " + tenantId + ")")
                .doesNotContain(key, IngestSeed.hash(key));
    }

    @Test
    void instancesStartingTogetherAllSucceed() throws Exception {
        ExecutorService instances = Executors.newFixedThreadPool(4);
        try {
            for (int round = 0; round < 10; round++) {
                String tenantId = tenant().toString();
                String key = newKey();
                Callable<Void> start = () -> {
                    provision("SCADA-PILOT", tenantId, key);
                    return null;
                };
                for (Future<Void> started : instances.invokeAll(Collections.nCopies(4, start))) {
                    started.get();
                }
                assertThat(accepted(key)).isTrue();
            }
        } finally {
            instances.shutdown();
        }
    }

    @Test
    void createsTheSourceThenRotatesItsKeyInPlace() throws Exception {
        UUID tenantId = UUID.randomUUID();
        TenantSeed.seedTenant(tenantId);
        String first = "first-key-first-key-first-key-" + tenantId;
        String second = "second-key-second-key-second-" + tenantId;

        provision("SCADA-PILOT", tenantId.toString(), first);
        assertThat(hashes(tenantId)).containsExactly(IngestSeed.hash(first));

        provision("SCADA-PILOT", tenantId.toString(), second);
        assertThat(hashes(tenantId)).containsExactly(IngestSeed.hash(second));
    }

    @Test
    void doesNothingWhenUnsetPartlySetOrTheTenantIsUnknown() throws Exception {
        UUID unknown = UUID.randomUUID();
        provision("", "", "");
        provision("SCADA-PILOT", unknown.toString(), "");
        provision("SCADA-PILOT", unknown.toString(), "k".repeat(40));

        assertThat(hashes(unknown)).isEmpty();
    }

    @Test
    void aShortKeyFailsStartup() {
        assertThatThrownBy(() -> provision("SCADA-PILOT", UUID.randomUUID().toString(), "k".repeat(31)))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("32");
    }
}
