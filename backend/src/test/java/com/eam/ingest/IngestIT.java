package com.eam.ingest;

// Story: US-004. AC 1 to AC 5 and the malformed-payload edge case.

import com.eam.auth.AuthProperties;
import com.eam.auth.AuthenticatedUser;
import com.eam.auth.JwtService;
import com.eam.auth.Role;
import com.eam.support.AbstractPostgresIT;
import com.eam.support.IngestSeed;
import com.eam.support.TenantSeed;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import java.nio.charset.StandardCharsets;
import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@AutoConfigureMockMvc
class IngestIT extends AbstractPostgresIT {

    private static final String PAYLOAD = "{\"messageId\":\"MSG-1001\",  \"tag\":\"S3_RTU_COMM\"}\r\n";

    @Autowired
    private MockMvc mockMvc;
    @Autowired
    private AuthProperties properties;

    private UUID tenantId;
    private String key;

    @BeforeEach
    void seed() throws Exception {
        tenantId = UUID.randomUUID();
        TenantSeed.seedTenant(tenantId);
        key = "test-source-key-" + UUID.randomUUID();
        IngestSeed.seedSource(tenantId, "SCADA-PILOT", key);
    }

    private ResultActions send(String sourceKey, String body) throws Exception {
        var request = post("/api/v1/ingest/events").content(body.getBytes(StandardCharsets.UTF_8));
        if (sourceKey != null) {
            request.header("X-Source-Key", sourceKey);
        }
        return mockMvc.perform(request);
    }

    private List<String> column(String sql) throws Exception {
        try (Connection admin = adminConnection(); Statement statement = admin.createStatement();
             ResultSet rs = statement.executeQuery(sql)) {
            List<String> values = new ArrayList<>();
            while (rs.next()) {
                values.add(rs.getString(1));
            }
            return values;
        }
    }

    private List<String> events(String column) throws Exception {
        return column("SELECT " + column + " FROM eam.raw_events WHERE tenant_id = '" + tenantId + "'");
    }

    private List<String> conflicts() throws Exception {
        return column("SELECT convert_from(payload, 'UTF8') FROM eam.raw_event_conflicts WHERE tenant_id = '"
                + tenantId + "'");
    }

    @Test
    void storesThePayloadByteForByteWithMessageIdAndReceiptTime() throws Exception {
        send(key, PAYLOAD)
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("RECEIVED"))
                .andExpect(jsonPath("$.rawEventId").isNotEmpty());

        assertThat(events("convert_from(payload, 'UTF8')")).containsExactly(PAYLOAD);
        assertThat(events("message_id")).containsExactly("MSG-1001");
        assertThat(events("received_at IS NOT NULL")).containsExactly("t");
    }

    @Test
    void redeliveryCreatesNoSecondRawEvent() throws Exception {
        send(key, PAYLOAD).andExpect(status().isCreated());
        send(key, PAYLOAD).andExpect(status().isOk()).andExpect(jsonPath("$.status").value("DUPLICATE"));

        assertThat(events("id")).hasSize(1);
        assertThat(conflicts()).isEmpty();
    }

    @Test
    void differentContentUnderTheSameIdKeepsTheFirstAndRecordsOneConflict() throws Exception {
        String other = "{\"messageId\":\"MSG-1001\",\"tag\":\"CHANGED\"}";
        send(key, PAYLOAD).andExpect(status().isCreated());
        send(key, other).andExpect(status().isOk()).andExpect(jsonPath("$.status").value("CONFLICT"));
        send(key, other).andExpect(status().isOk()).andExpect(jsonPath("$.status").value("CONFLICT"));

        assertThat(events("convert_from(payload, 'UTF8')")).containsExactly(PAYLOAD);
        assertThat(conflicts()).containsExactly(other);
    }

    @ParameterizedTest
    @ValueSource(strings = {"missing", "wrong-key-wrong-key-wrong-key-wrong"})
    void missingOrWrongKeyIsRejectedAndNothingIsStored(String sourceKey) throws Exception {
        send("missing".equals(sourceKey) ? null : sourceKey, PAYLOAD)
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("INVALID_SOURCE_KEY"));

        assertThat(events("id")).isEmpty();
    }

    @Test
    void aRevokedSourceIsRejected() throws Exception {
        try (Connection admin = adminConnection(); Statement statement = admin.createStatement()) {
            statement.executeUpdate("UPDATE eam.integration_sources SET deleted_at = CURRENT_TIMESTAMP"
                    + " WHERE tenant_id = '" + tenantId + "'");
        }
        send(key, PAYLOAD).andExpect(status().isUnauthorized());
    }

    @ParameterizedTest
    @ValueSource(strings = {"not json {", "[1,2]", "{\"tag\":\"x\"}", "{\"messageId\":7}", "{\"messageId\":\"\"}",
            "{\"messageId\":\"A\"} trailing", "{\"messageId\":\"bad\\u0000id\"}"})
    void unreadableEnvelopesAreRetainedAndFlaggedInvalid(String body) throws Exception {
        send(key, body).andExpect(status().isCreated()).andExpect(jsonPath("$.status").value("INVALID"));
        send(key, body).andExpect(status().isOk()).andExpect(jsonPath("$.status").value("DUPLICATE"));

        assertThat(events("parse_status")).containsExactly("INVALID");
        assertThat(events("message_id")).containsExactly((String) null);
    }

    @ParameterizedTest
    @ValueSource(strings = {"{\"messageId\":\"\\ud800\"}", "{\"messageId\":\"A\\udc00\"}"})
    void messageIdsThatAreNotValidTextAreInvalidAndNeverCollide(String body) throws Exception {
        send(key, "{\"messageId\":\"?\"}").andExpect(jsonPath("$.status").value("RECEIVED"));

        send(key, body).andExpect(status().isCreated()).andExpect(jsonPath("$.status").value("INVALID"));

        assertThat(conflicts()).isEmpty();
    }

    @Test
    void aMessageIdOutsideTheBasicPlaneIsReceived() throws Exception {
        send(key, "{\"messageId\":\"\\ud83d\\ude00\"}").andExpect(jsonPath("$.status").value("RECEIVED"));
    }

    @Test
    void messageIdsLongerThan200CharactersAreInvalid() throws Exception {
        send(key, "{\"messageId\":\"" + "a".repeat(201) + "\"}").andExpect(jsonPath("$.status").value("INVALID"));
        send(key, "{\"messageId\":\"" + "a".repeat(200) + "\"}").andExpect(jsonPath("$.status").value("RECEIVED"));
    }

    @Test
    void emptyAndOversizedBodiesAreNotStored() throws Exception {
        send(key, "").andExpect(status().isBadRequest());
        send(key, "x".repeat(65_537)).andExpect(status().isPayloadTooLarge());

        assertThat(events("id")).isEmpty();
        send(key, "x".repeat(65_536)).andExpect(status().isCreated());
    }

    // AC 3

    private ResultActions statusFor(UUID tenant, Role role) throws Exception {
        String token = new JwtService(properties).issue(new AuthenticatedUser(UUID.randomUUID(), tenant, role));
        return mockMvc.perform(get("/api/v1/integration/status").header("Authorization", "Bearer " + token));
    }

    @Test
    void administratorSeesCountAndLastReceiptForOwnTenantOnly() throws Exception {
        statusFor(tenantId, Role.SYSTEM_ADMIN).andExpect(status().isOk())
                .andExpect(jsonPath("$[0].sourceId").value("SCADA-PILOT"))
                .andExpect(jsonPath("$[0].eventCount").value(0))
                .andExpect(jsonPath("$[0].lastReceivedAt").doesNotExist());

        send(key, PAYLOAD);
        send(key, "{\"messageId\":\"MSG-1002\"}");

        statusFor(tenantId, Role.SYSTEM_ADMIN)
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].eventCount").value(2))
                .andExpect(jsonPath("$[0].lastReceivedAt").isNotEmpty());

        UUID otherTenant = UUID.randomUUID();
        TenantSeed.seedTenant(otherTenant);
        statusFor(otherTenant, Role.SYSTEM_ADMIN).andExpect(jsonPath("$.length()").value(0));
    }

    @Test
    void otherRolesAndAnonymousCannotReadStatus() throws Exception {
        statusFor(tenantId, Role.OPERATOR).andExpect(status().isForbidden());
        mockMvc.perform(get("/api/v1/integration/status")).andExpect(status().isUnauthorized());
    }
}
