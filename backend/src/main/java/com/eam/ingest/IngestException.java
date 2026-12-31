package com.eam.ingest;

import org.springframework.http.HttpStatus;

/** A delivery that is refused and not stored. */
public class IngestException extends RuntimeException {

    private final HttpStatus status;
    private final String code;

    public IngestException(HttpStatus status, String code, String message) {
        super(message);
        this.status = status;
        this.code = code;
    }

    public HttpStatus status() {
        return status;
    }

    public String code() {
        return code;
    }
}
