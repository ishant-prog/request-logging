package com.ishant.requestlogging.exception;

import com.fasterxml.jackson.annotation.JsonInclude;

import java.time.Instant;
import java.util.Map;

/** Error body returned to clients. The traceId lets support find the matching log lines. */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record ApiError(Instant timestamp, int status, String message, String path,
                       String traceId, Map<String, String> errors) {
}
