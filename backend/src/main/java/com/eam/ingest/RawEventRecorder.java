package com.eam.ingest;

import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.ObjectReader;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.UUID;

/** Stores one delivery: new raw event, plain retry, or conflicting copy. Tenant must already be bound. */
@Component
public class RawEventRecorder {

    private static final int MAX_MESSAGE_ID = 200;

    private final JdbcTemplate jdbc;
    private final ObjectReader reader;

    public RawEventRecorder(JdbcTemplate jdbc, ObjectMapper objectMapper) {
        this.jdbc = jdbc;
        this.reader = objectMapper.reader().with(DeserializationFeature.FAIL_ON_TRAILING_TOKENS);
    }

    private record Existing(UUID id, String sha256) {
    }

    @Transactional
    public IngestResult record(IntegrationSourceLookup.Source source, byte[] payload) {
        String messageId = messageId(payload);
        String sha256 = Sha256.hex(payload);
        UUID id = UUID.randomUUID();
        IngestResult.Status fresh = messageId == null ? IngestResult.Status.INVALID : IngestResult.Status.RECEIVED;
        int inserted = jdbc.update("INSERT INTO eam.raw_events (id, tenant_id, source_fk, message_id, payload,"
                        + " payload_sha256, parse_status) VALUES (?, ?, ?, ?, ?, ?, ?) ON CONFLICT DO NOTHING",
                id, source.tenantId(), source.id(), messageId, payload, sha256, fresh.name());
        if (inserted == 1) {
            return new IngestResult(id, fresh);
        }
        Existing existing = existing(source, messageId, sha256);
        if (existing.sha256().equals(sha256)) {
            return new IngestResult(existing.id(), IngestResult.Status.DUPLICATE);
        }
        jdbc.update("INSERT INTO eam.raw_event_conflicts (id, tenant_id, raw_event_id, payload, payload_sha256)"
                        + " VALUES (?, ?, ?, ?, ?) ON CONFLICT DO NOTHING",
                UUID.randomUUID(), source.tenantId(), existing.id(), payload, sha256);
        return new IngestResult(existing.id(), IngestResult.Status.CONFLICT);
    }

    private Existing existing(IntegrationSourceLookup.Source source, String messageId, String sha256) {
        String match = messageId == null ? "message_id IS NULL AND payload_sha256 = ?" : "message_id = ?";
        return jdbc.queryForObject("SELECT id, payload_sha256 FROM eam.raw_events WHERE tenant_id = ?"
                        + " AND source_fk = ? AND deleted_at IS NULL AND " + match,
                (rs, i) -> new Existing(rs.getObject("id", UUID.class), rs.getString("payload_sha256")),
                source.tenantId(), source.id(), messageId == null ? sha256 : messageId);
    }

    /** The envelope's messageId, or null when the payload cannot be read as an event. */
    private String messageId(byte[] payload) {
        try {
            JsonNode node = reader.readTree(payload).get("messageId");
            if (node == null || !node.isTextual()) {
                return null;
            }
            String value = node.asText();
            // An unpaired surrogate cannot be stored: it would become '?' and collide with other IDs.
            boolean usable = !value.isEmpty() && value.length() <= MAX_MESSAGE_ID && value.indexOf('\0') < 0
                    && StandardCharsets.UTF_8.newEncoder().canEncode(value);
            return usable ? value : null;
        } catch (IOException e) {
            return null;
        }
    }
}
