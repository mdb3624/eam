package com.eam.support;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.util.HexFormat;
import java.util.UUID;

/** Inserts integration sources as the bootstrap admin (bypasses RLS). */
public final class IngestSeed {

    private IngestSeed() {
    }

    public static String hash(String key) throws Exception {
        return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256")
                .digest(key.getBytes(StandardCharsets.UTF_8)));
    }

    public static UUID seedSource(UUID tenantId, String sourceId, String key) throws Exception {
        UUID id = UUID.randomUUID();
        try (Connection admin = AbstractPostgresIT.adminConnection();
             PreparedStatement insert = admin.prepareStatement(
                     "INSERT INTO eam.integration_sources (id, tenant_id, source_id, key_hash) VALUES (?, ?, ?, ?)")) {
            insert.setObject(1, id);
            insert.setObject(2, tenantId);
            insert.setString(3, sourceId);
            insert.setString(4, hash(key));
            insert.executeUpdate();
        }
        return id;
    }
}
