package com.ishant.requestlogging.filter;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.UUID;
import java.util.regex.Pattern;

/**
 * Logs every incoming HTTP request and its outcome, and gives each request a trace id.
 *
 *  --> GET /api/products?page=1 from 127.0.0.1            (when the request arrives)
 *  <-- GET /api/products 200 in 12 ms                     (INFO for 2xx/3xx, WARN for 4xx, ERROR for 5xx)
 *
 * The trace id is stored in the MDC (so every log line of this request contains it), returned in the
 * X-Trace-Id response header, and included in error responses. A valid X-Trace-Id sent by the caller
 * is reused, so one id can follow a call across several services.
 *
 * Request bodies and headers are deliberately NOT logged (they may contain passwords or personal data),
 * and values of sensitive query parameters are masked.
 */
@Component
@Order(Ordered.HIGHEST_PRECEDENCE)
public class RequestLoggingFilter extends OncePerRequestFilter {

    public static final String TRACE_HEADER = "X-Trace-Id";
    public static final String MDC_KEY = "traceId";

    private static final Logger log = LoggerFactory.getLogger(RequestLoggingFilter.class);

    /** Only accept safe ids from clients (prevents log injection via the header). */
    private static final Pattern VALID_TRACE_ID = Pattern.compile("^[A-Za-z0-9_-]{1,64}$");
    private static final Pattern SENSITIVE_PARAM =
            Pattern.compile("(?i)(password|passwd|pwd|token|secret|apikey|api_key|authorization)=([^&]*)");
    private static final int MAX_QUERY_LENGTH = 500;

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        String path = request.getRequestURI();
        return path.equals("/favicon.ico") || path.startsWith("/actuator");
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response,
                                    FilterChain chain) throws ServletException, IOException {
        String traceId = resolveTraceId(request.getHeader(TRACE_HEADER));
        MDC.put(MDC_KEY, traceId);
        response.setHeader(TRACE_HEADER, traceId);

        long start = System.nanoTime();
        boolean failed = false;
        log.info("--> {} {} from {}", request.getMethod(), describeUri(request), request.getRemoteAddr());
        try {
            chain.doFilter(request, response);
        } catch (Exception ex) {
            failed = true;                       // exception that no @ExceptionHandler dealt with
            log.error("Unhandled exception while processing {} {}", request.getMethod(),
                    request.getRequestURI(), ex);
            throw ex;
        } finally {
            long millis = (System.nanoTime() - start) / 1_000_000;
            int status = failed ? 500 : response.getStatus();
            logResult(request, status, millis);
            MDC.remove(MDC_KEY);                 // never leak the id to the next request on this thread
        }
    }

    private void logResult(HttpServletRequest request, int status, long millis) {
        String method = request.getMethod();
        String uri = request.getRequestURI();
        if (status >= 500) {
            log.error("<-- {} {} {} in {} ms", method, uri, status, millis);
        } else if (status >= 400) {
            log.warn("<-- {} {} {} in {} ms", method, uri, status, millis);
        } else {
            log.info("<-- {} {} {} in {} ms", method, uri, status, millis);
        }
    }

    private String resolveTraceId(String incoming) {
        if (incoming != null && VALID_TRACE_ID.matcher(incoming).matches()) {
            return incoming;
        }
        return UUID.randomUUID().toString().replace("-", "").substring(0, 12);
    }

    private String describeUri(HttpServletRequest request) {
        String query = request.getQueryString();
        if (query == null || query.isEmpty()) {
            return request.getRequestURI();
        }
        if (query.length() > MAX_QUERY_LENGTH) {
            query = query.substring(0, MAX_QUERY_LENGTH) + "...";
        }
        return request.getRequestURI() + "?" + SENSITIVE_PARAM.matcher(query).replaceAll("$1=***");
    }
}
