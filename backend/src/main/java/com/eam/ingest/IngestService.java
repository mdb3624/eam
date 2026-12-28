package com.eam.ingest;

import com.eam.tenant.TenantContextHolder;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

import java.nio.charset.StandardCharsets;

/** Authenticates the source key, binds its tenant, then records the event. */
@Service
public class IngestService {

    private final IntegrationSourceLookup lookup;
    private final RawEventRecorder recorder;

    public IngestService(IntegrationSourceLookup lookup, RawEventRecorder recorder) {
        this.lookup = lookup;
        this.recorder = recorder;
    }

    public IngestResult receive(String key, byte[] payload) {
        IntegrationSourceLookup.Source source = (key == null ? java.util.Optional.<IntegrationSourceLookup.Source>empty()
                : lookup.findActiveByKeyHash(Sha256.hex(key.getBytes(StandardCharsets.UTF_8))))
                .orElseThrow(() -> new IngestException(HttpStatus.UNAUTHORIZED, "INVALID_SOURCE_KEY",
                        "The source key is missing or wrong."));
        if (payload.length == 0) {
            throw new IngestException(HttpStatus.BAD_REQUEST, "EMPTY_PAYLOAD", "The event has no content.");
        }
        TenantContextHolder.setTenantId(source.tenantId().toString());
        try {
            return recorder.record(source, payload);
        } finally {
            TenantContextHolder.clear();
        }
    }
}
