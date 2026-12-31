package com.eam.ingest;

import com.eam.tenant.TenantContextHolder;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

/** AC 3: what the administrator sees about raw event retention. */
@RestController
public class IntegrationStatusController {

    private final JdbcTemplate jdbc;

    public IntegrationStatusController(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @GetMapping("/api/v1/integration/status")
    @PreAuthorize("hasRole('SYSTEM_ADMIN')")
    @Transactional(readOnly = true)
    public List<IntegrationStatus> status() {
        return jdbc.query("SELECT s.source_id, count(e.id) AS events, max(e.received_at) AS last_received"
                        + " FROM eam.integration_sources s LEFT JOIN eam.raw_events e"
                        + " ON e.tenant_id = s.tenant_id AND e.source_fk = s.id AND e.deleted_at IS NULL"
                        + " WHERE s.tenant_id = ? AND s.deleted_at IS NULL"
                        + " GROUP BY s.id, s.source_id ORDER BY s.source_id",
                (rs, i) -> new IntegrationStatus(rs.getString("source_id"), rs.getLong("events"),
                        rs.getObject("last_received", OffsetDateTime.class)),
                UUID.fromString(TenantContextHolder.getTenantId()));
    }
}
