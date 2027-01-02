package eu.simpl.vocabularymanager.trace;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import jakarta.servlet.FilterChain;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.slf4j.MDC;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

class TraceContextFilterTest {

    private static final String VALID_TRACEPARENT = "00-4bf92f3577b34da6a3ce929d0e0e4736-00f067aa0ba902b7-01";

    private final TraceContextFilter filter = new TraceContextFilter();

    @AfterEach
    void clearMdc() {
        MDC.clear();
    }

    private static class Captured {
        String traceId;
        String correlationId;
        String traceparent;
    }

    private Captured run(MockHttpServletRequest request, MockHttpServletResponse response) throws Exception {
        Captured captured = new Captured();
        AtomicReference<Captured> ref = new AtomicReference<>(captured);
        FilterChain chain = (req, res) -> {
            Captured c = ref.get();
            c.traceId = MDC.get("traceId");
            c.correlationId = MDC.get("correlationId");
            c.traceparent = MDC.get("traceparent");
        };
        filter.doFilter(request, response, chain);
        return captured;
    }

    @Test
    void aValidTraceparentIsKept() throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.addHeader("traceparent", VALID_TRACEPARENT);
        request.addHeader("X-Correlation-Id", "corr-1");
        MockHttpServletResponse response = new MockHttpServletResponse();
        Captured captured = run(request, response);
        assertEquals("4bf92f3577b34da6a3ce929d0e0e4736", captured.traceId);
        assertEquals("corr-1", captured.correlationId);
        assertEquals(VALID_TRACEPARENT, captured.traceparent);
        assertEquals("corr-1", response.getHeader("X-Correlation-Id"));
        assertNull(MDC.get("traceId"));
        assertNull(MDC.get("correlationId"));
        assertNull(MDC.get("traceparent"));
    }

    @Test
    void anInvalidTraceparentIsReplaced() throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.addHeader("traceparent", "not-valid");
        MockHttpServletResponse response = new MockHttpServletResponse();
        Captured captured = run(request, response);
        assertNotNull(captured.traceId);
        assertTrue(captured.traceId.matches("[0-9a-f]{32}"));
        assertTrue(captured.traceparent.matches("00-[0-9a-f]{32}-[0-9a-f]{16}-01"));
        assertNotNull(response.getHeader("X-Correlation-Id"));
    }

    @Test
    void aCorrelationIdIsGeneratedWhenAbsentOrBlank() throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest();
        MockHttpServletResponse response = new MockHttpServletResponse();
        Captured captured = run(request, response);
        String generated = response.getHeader("X-Correlation-Id");
        assertNotNull(generated);
        UUID.fromString(generated);
        assertEquals(generated, captured.correlationId);

        MockHttpServletRequest blank = new MockHttpServletRequest();
        blank.addHeader("X-Correlation-Id", "  ");
        MockHttpServletResponse blankResponse = new MockHttpServletResponse();
        run(blank, blankResponse);
        UUID.fromString(blankResponse.getHeader("X-Correlation-Id"));
    }

    @Test
    void mdcValuesAreClearedAfterTheRequest() throws Exception {
        MDC.put("operationId", "op");
        MDC.put("vocabularyName", "v");
        MDC.put("version", "1");
        MDC.put("userId", "u");
        MockHttpServletRequest request = new MockHttpServletRequest();
        MockHttpServletResponse response = new MockHttpServletResponse();
        run(request, response);
        assertNull(MDC.get("operationId"));
        assertNull(MDC.get("vocabularyName"));
        assertNull(MDC.get("version"));
        assertNull(MDC.get("userId"));
    }

    @Test
    void traceparentValidation() {
        assertTrue(TraceContextFilter.valid(VALID_TRACEPARENT));
        assertFalse(TraceContextFilter.valid("ff-4bf92f3577b34da6a3ce929d0e0e4736-00f067aa0ba902b7-01"));
        assertFalse(TraceContextFilter.valid("00-00000000000000000000000000000000-00f067aa0ba902b7-01"));
        assertFalse(TraceContextFilter.valid("00-4bf92f3577b34da6a3ce929d0e0e4736-0000000000000000-01"));
        assertFalse(TraceContextFilter.valid("00-4bf92f3577b34da6a3ce929d0e0e4736-00f067aa0ba902b7"));
        assertFalse(TraceContextFilter.valid("00-4BF92F3577B34DA6A3CE929D0E0E4736-00f067aa0ba902b7-01"));
        assertFalse(TraceContextFilter.valid(""));
    }
}
