package com.eam.ingest;

// Story: US-004. AC 1 (any content type is retained) and AC 4 (only a bad key answers 401).
// Runs on a real server: MockMvc neither parses multipart bodies nor makes the error dispatch.

import com.eam.support.AbstractPostgresIT;
import com.eam.support.IngestSeed;
import com.eam.support.TenantSeed;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.Statement;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class IngestServerIT extends AbstractPostgresIT {

    private static final String PAYLOAD =
            "--zz\r\nContent-Disposition: form-data; name=\"a\"\r\n\r\n{\"messageId\":\"MSG-1\"}\r\n--zz--\r\n";

    @LocalServerPort
    private int port;
    @MockitoSpyBean
    private RawEventRecorder recorder;

    private UUID tenantId;
    private String key;

    @BeforeEach
    void seed() throws Exception {
        tenantId = UUID.randomUUID();
        TenantSeed.seedTenant(tenantId);
        key = "server-source-key-" + UUID.randomUUID();
        IngestSeed.seedSource(tenantId, "SCADA-PILOT", key);
    }

    private HttpResponse<String> send(String contentType, String body) throws Exception {
        return send(key, "*/*", contentType, body);
    }

    private HttpResponse<String> send(String sourceKey, String accept, String contentType, String body)
            throws Exception {
        HttpRequest request = HttpRequest.newBuilder(
                        URI.create("http://localhost:" + port + "/api/v1/ingest/events"))
                .header("X-Source-Key", sourceKey)
                .header("Accept", accept)
                .header("Content-Type", contentType)
                .POST(HttpRequest.BodyPublishers.ofString(body))
                .build();
        return HttpClient.newHttpClient().send(request, HttpResponse.BodyHandlers.ofString());
    }

    private String stored() throws Exception {
        try (Connection admin = adminConnection(); Statement statement = admin.createStatement();
             ResultSet rs = statement.executeQuery("SELECT convert_from(payload, 'UTF8') FROM eam.raw_events"
                     + " WHERE tenant_id = '" + tenantId + "'")) {
            return rs.next() ? rs.getString(1) : null;
        }
    }

    @ParameterizedTest
    @ValueSource(strings = {"application/json", "multipart/form-data; boundary=zz", "multipart/form-data",
            "multipart/mixed; boundary=zz", "application/x-www-form-urlencoded", "text/plain"})
    void theBodyIsRetainedAsSentWhateverTheContentType(String contentType) throws Exception {
        assertThat(send(contentType, PAYLOAD).statusCode()).isEqualTo(201);

        assertThat(stored()).isEqualTo(PAYLOAD);
    }

    // CHG-011: the answer never depends on what the sender says it accepts.
    @ParameterizedTest
    @ValueSource(strings = {"text/xml", "text/html", "not a media type;;"})
    void theAnswerIsJsonWhateverTheSenderAccepts(String accept) throws Exception {
        HttpResponse<String> stored = send(key, accept, "application/json", "{\"messageId\":\"MSG-1\"}");
        HttpResponse<String> refused = send("wrong-key", accept, "application/json", "{}");

        assertThat(stored.statusCode()).isEqualTo(201);
        assertThat(stored.body()).contains("RECEIVED");
        assertThat(refused.statusCode()).isEqualTo(401);
        assertThat(refused.body()).contains("INVALID_SOURCE_KEY");
    }

    @Test
    void aServerFaultIsNotReportedAsABadKey() throws Exception {
        doThrow(new DataAccessResourceFailureException("database is down")).when(recorder).record(any(), any());

        HttpResponse<String> response = send("application/json", "{\"messageId\":\"MSG-1\"}");

        assertThat(response.statusCode()).isEqualTo(500);
        assertThat(response.body()).doesNotContain("database is down", "Exception");
    }
}
