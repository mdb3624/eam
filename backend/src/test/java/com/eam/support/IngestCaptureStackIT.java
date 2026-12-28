package com.eam.support;

import com.eam.auth.AuthProperties;
import com.eam.auth.AuthenticatedUser;
import com.eam.auth.JwtService;
import com.eam.auth.Role;
import com.eam.ingest.SourceProvisioner;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.UUID;

/**
 * Not a test: boots the real app on port 9192 with the US-004 capture fixtures. Skipped unless
 * -Deam.capture.ingest=true. The source comes from the real env wiring (EAM_SCADA_TENANT_ID and
 * EAM_SCADA_KEY). Writes DIR/tokens.txt then DIR/ready, and serves until DIR/stop exists.
 */
@EnabledIfSystemProperty(named = "eam.capture.ingest", matches = "true")
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.DEFINED_PORT, properties = "server.port=9192")
class IngestCaptureStackIT extends AbstractPostgresIT {

    private static final Duration MAX_WAIT = Duration.ofMinutes(30);
    private static final String SECRET = "integration-test-secret-integration-test-secret";

    @Autowired
    private SourceProvisioner provisioner;

    @Test
    void serveCaptureFixtures() throws Exception {
        Path dir = Path.of(System.getProperty("eam.capture.dir"));
        Files.createDirectories(dir);

        UUID pilot = UUID.fromString(System.getenv("EAM_SCADA_TENANT_ID"));
        TenantSeed.seedTenant(pilot);
        provisioner.run(null);
        UUID empty = UUID.randomUUID();
        TenantSeed.seedTenant(empty);
        IngestSeed.seedSource(empty, "SCADA-PILOT", "capture-empty-source-key-" + empty);
        UUID none = UUID.randomUUID();
        TenantSeed.seedTenant(none);

        String password = new BCryptPasswordEncoder().encode("capture-password-1");
        UUID admin = TenantSeed.seedUser(pilot, "sam@utility.test", password, "SYSTEM_ADMIN", true);
        UUID operator = TenantSeed.seedUser(pilot, "maria@utility.test", password, "OPERATOR", true);
        UUID adminEmpty = TenantSeed.seedUser(empty, "empty@utility.test", null, "SYSTEM_ADMIN", true);
        UUID adminNone = TenantSeed.seedUser(none, "none@utility.test", null, "SYSTEM_ADMIN", true);

        JwtService live = new JwtService(new AuthProperties(SECRET, Duration.ofHours(1)));
        JwtService past = new JwtService(new AuthProperties(SECRET, Duration.ofSeconds(-60)));
        Files.writeString(dir.resolve("tokens.txt"),
                "admin=" + live.issue(new AuthenticatedUser(admin, pilot, Role.SYSTEM_ADMIN)) + "\n"
                        + "adminempty=" + live.issue(new AuthenticatedUser(adminEmpty, empty, Role.SYSTEM_ADMIN)) + "\n"
                        + "adminnone=" + live.issue(new AuthenticatedUser(adminNone, none, Role.SYSTEM_ADMIN)) + "\n"
                        + "operator=" + live.issue(new AuthenticatedUser(operator, pilot, Role.OPERATOR)) + "\n"
                        + "expired=" + past.issue(new AuthenticatedUser(admin, pilot, Role.SYSTEM_ADMIN)) + "\n");
        Files.writeString(dir.resolve("ready"), "ok");

        long deadline = System.nanoTime() + MAX_WAIT.toNanos();
        while (!Files.exists(dir.resolve("stop")) && System.nanoTime() < deadline) {
            Thread.sleep(500);
        }
    }
}
