package com.ishant.requestlogging;

import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import com.ishant.requestlogging.exception.GlobalExceptionHandler;
import com.ishant.requestlogging.filter.RequestLoggingFilter;
import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.util.List;
import java.util.stream.Collectors;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Captures what the filter and the exception handler actually write to the log
 * (a Logback ListAppender is attached to both loggers) and checks level, text and trace id.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("dev")
class RequestLoggingTest {

    private static final String FILTER = RequestLoggingFilter.class.getName();
    private static final String HANDLER = GlobalExceptionHandler.class.getName();

    @Autowired
    private MockMvc mvc;

    private ListAppender<ILoggingEvent> appender;
    private Logger filterLogger;
    private Logger handlerLogger;

    @BeforeEach
    void attachAppender() {
        appender = new ListAppender<>();
        appender.start();
        filterLogger = (Logger) LoggerFactory.getLogger(RequestLoggingFilter.class);
        handlerLogger = (Logger) LoggerFactory.getLogger(GlobalExceptionHandler.class);
        filterLogger.addAppender(appender);
        handlerLogger.addAppender(appender);
    }

    @AfterEach
    void detachAppender() {
        filterLogger.detachAppender(appender);
        handlerLogger.detachAppender(appender);
        appender.stop();
    }

    // ---------- helpers ----------
    private List<ILoggingEvent> eventsFrom(String loggerName) {
        return appender.list.stream().filter(e -> e.getLoggerName().equals(loggerName)).collect(Collectors.toList());
    }

    private boolean hasEvent(String loggerName, Level level, String textPart) {
        return eventsFrom(loggerName).stream()
                .anyMatch(e -> e.getLevel() == level && e.getFormattedMessage().contains(textPart));
    }

    private String traceIdOf(MvcResult result) {
        return result.getResponse().getHeader(RequestLoggingFilter.TRACE_HEADER);
    }

    // ---------- successful operations ----------
    @Test
    @DisplayName("successful GET: request and response are logged at INFO")
    void successfulGet_isLoggedAtInfo() throws Exception {
        mvc.perform(get("/api/products")).andExpect(status().isOk());

        assertThat(hasEvent(FILTER, Level.INFO, "--> GET /api/products")).isTrue();
        assertThat(hasEvent(FILTER, Level.INFO, "<-- GET /api/products 200")).isTrue();
    }

    @Test
    void successfulPost_isLoggedAtInfo() throws Exception {
        mvc.perform(post("/api/products").contentType(MediaType.APPLICATION_JSON)
                .content("{\"name\":\"Keyboard\",\"price\":1499}"))
           .andExpect(status().isCreated());

        assertThat(hasEvent(FILTER, Level.INFO, "<-- POST /api/products 201")).isTrue();
    }

    // ---------- failed operations ----------
    @Test
    @DisplayName("404: filter and handler log WARN, response carries the same trace id")
    void notFound_isLoggedAtWarn_withTraceId() throws Exception {
        MvcResult result = mvc.perform(get("/api/products/9999")).andExpect(status().isNotFound()).andReturn();

        assertThat(hasEvent(FILTER, Level.WARN, "<-- GET /api/products/9999 404")).isTrue();
        assertThat(hasEvent(HANDLER, Level.WARN, "Product not found with id 9999")).isTrue();

        String headerId = traceIdOf(result);
        String bodyId = JsonPath.read(result.getResponse().getContentAsString(), "$.traceId");
        assertThat(bodyId).isEqualTo(headerId);
    }

    @Test
    void validationError_isLoggedAtWarn() throws Exception {
        mvc.perform(post("/api/products").contentType(MediaType.APPLICATION_JSON)
                .content("{\"name\":\"\",\"price\":-5}"))
           .andExpect(status().isBadRequest());

        assertThat(hasEvent(FILTER, Level.WARN, "<-- POST /api/products 400")).isTrue();
        assertThat(hasEvent(HANDLER, Level.WARN, "Validation failed")).isTrue();
    }

    @Test
    @DisplayName("500: handler logs ERROR with stack trace, filter logs ERROR, client gets no internals")
    void serverError_isLoggedAtError_withStackTrace() throws Exception {
        MvcResult result = mvc.perform(get("/api/demo/crash")).andExpect(status().isInternalServerError()).andReturn();

        ILoggingEvent handlerEvent = eventsFrom(HANDLER).stream()
                .filter(e -> e.getLevel() == Level.ERROR).findFirst().orElseThrow();
        assertThat(handlerEvent.getThrowableProxy()).isNotNull();
        assertThat(handlerEvent.getThrowableProxy().getMessage()).contains("Simulated failure");

        assertThat(hasEvent(FILTER, Level.ERROR, "<-- GET /api/demo/crash 500")).isTrue();

        String body = result.getResponse().getContentAsString();
        assertThat(body).doesNotContain("Simulated failure").doesNotContain("IllegalStateException");
        assertThat((String) JsonPath.read(body, "$.traceId")).isEqualTo(traceIdOf(result));
    }

    @Test
    void unknownPath_isLoggedAtWarn() throws Exception {
        mvc.perform(get("/api/does-not-exist")).andExpect(status().isNotFound());

        assertThat(hasEvent(FILTER, Level.WARN, "<-- GET /api/does-not-exist 404")).isTrue();
    }

    // ---------- trace id behaviour ----------
    @Test
    void everyLogLineOfOneRequest_carriesTheResponseTraceId() throws Exception {
        MvcResult result = mvc.perform(get("/api/products/12345")).andReturn();
        String traceId = traceIdOf(result);

        assertThat(traceId).isNotBlank();
        List<ILoggingEvent> events = appender.list;
        assertThat(events).isNotEmpty();
        assertThat(events).allSatisfy(e ->
                assertThat(e.getMDCPropertyMap()).containsEntry(RequestLoggingFilter.MDC_KEY, traceId));
    }

    @Test
    void validTraceIdFromCaller_isReused() throws Exception {
        MvcResult result = mvc.perform(get("/api/products").header("X-Trace-Id", "client-trace-42")).andReturn();

        assertThat(traceIdOf(result)).isEqualTo("client-trace-42");
    }

    @Test
    void unsafeTraceIdFromCaller_isReplaced() throws Exception {
        MvcResult result = mvc.perform(get("/api/products").header("X-Trace-Id", "bad id!\tinjected")).andReturn();

        assertThat(traceIdOf(result)).matches("[A-Za-z0-9_-]{1,64}").isNotEqualTo("bad id!\tinjected");
    }

    @Test
    void mdcIsClearedAfterTheRequest() throws Exception {
        mvc.perform(get("/api/products"));

        assertThat(MDC.get(RequestLoggingFilter.MDC_KEY)).isNull();
    }

    // ---------- privacy ----------
    @Test
    @DisplayName("sensitive query parameters are masked in the log")
    void sensitiveQueryValues_areMasked() throws Exception {
        mvc.perform(get("/api/products").param("token", "SUPERSECRET").param("page", "1"));

        assertThat(appender.list).noneMatch(e -> e.getFormattedMessage().contains("SUPERSECRET"));
        assertThat(hasEvent(FILTER, Level.INFO, "token=***")).isTrue();
        assertThat(hasEvent(FILTER, Level.INFO, "page=1")).isTrue();
    }

    @Test
    void favicon_isNotLoggedByFilter() throws Exception {
        mvc.perform(get("/favicon.ico"));

        assertThat(eventsFrom(FILTER)).isEmpty();
    }
}
