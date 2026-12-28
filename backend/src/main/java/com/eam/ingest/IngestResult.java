package com.eam.ingest;

import java.util.UUID;

public record IngestResult(UUID rawEventId, Status status) {

    public enum Status { RECEIVED, INVALID, DUPLICATE, CONFLICT }
}
