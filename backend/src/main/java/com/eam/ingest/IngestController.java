package com.eam.ingest;

import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RestController;

import java.io.IOException;

/** Source-facing endpoint. Authenticated by the per-source key, not by a user token. */
@RestController
public class IngestController {

    static final int MAX_BYTES = 64 * 1024;

    private final IngestService service;

    public IngestController(IngestService service) {
        this.service = service;
    }

    /** The body is read as bytes so it is retained exactly as sent. */
    @PostMapping("/api/v1/ingest/events")
    public ResponseEntity<IngestResult> receive(@RequestHeader(name = "X-Source-Key", required = false) String key,
                                                HttpServletRequest request) throws IOException {
        byte[] payload = request.getInputStream().readNBytes(MAX_BYTES + 1);
        if (payload.length > MAX_BYTES) {
            throw new IngestException(HttpStatus.PAYLOAD_TOO_LARGE, "PAYLOAD_TOO_LARGE", "The event is over 64 KB.");
        }
        IngestResult result = service.receive(key, payload);
        boolean created = result.status() == IngestResult.Status.RECEIVED
                || result.status() == IngestResult.Status.INVALID;
        // Fixed type: negotiating after the commit would answer 406 for an event that is already stored.
        return ResponseEntity.status(created ? HttpStatus.CREATED : HttpStatus.OK)
                .contentType(MediaType.APPLICATION_JSON)
                .body(result);
    }
}
