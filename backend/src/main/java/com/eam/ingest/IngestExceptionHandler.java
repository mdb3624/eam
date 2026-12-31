package com.eam.ingest;

import com.eam.auth.ApiError;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

@RestControllerAdvice(assignableTypes = IngestController.class)
public class IngestExceptionHandler {

    @ExceptionHandler(IngestException.class)
    public ResponseEntity<ApiError> refused(IngestException e) {
        return ResponseEntity.status(e.status())
                .contentType(MediaType.APPLICATION_JSON)
                .body(new ApiError(e.code(), e.getMessage()));
    }
}
