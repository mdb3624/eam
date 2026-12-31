package com.eam.ingest;

import java.time.OffsetDateTime;

public record IntegrationStatus(String sourceId, long eventCount, OffsetDateTime lastReceivedAt) {
}
