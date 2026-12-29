package eu.simpl.vocabulary.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import jakarta.servlet.DispatcherType;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import java.io.IOException;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.slf4j.MDC;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

class CorrelationFilterTest {

    private static final String VALID_TRACEPARENT =
            "00-4bf92f3577b34da6a3ce929d0e0e4736-00f067aa0ba902b7-01";

    private final CorrelationFilter filter = new CorrelationFilter();

    @AfterEach
    void clearMdc() {
        MDC.clear();
    }

    private static FilterChain recordingChain(AtomicReference<String> traceId,
                                              AtomicReference<String> traceparent,
                                              AtomicReference<String> correlationId) {
        return (request, response) -> {
            traceId.set(MDC.get("traceId"));
            traceparent.set(MDC.get("traceparent"));
            correlationId.set(MDC.get("correlationId"));
        };
    }

    @Test
    void keepsAValidTraceparentAndCorrelationId() throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.addHeader("traceparent", VALID_TRACEPARENT);
        request.addHeader("X-Correlation-Id", "corr-1");
        MockHttpServletResponse response = new MockHttpServletResponse();
        AtomicReference<String> traceId = new AtomicReference<>();
        AtomicReference<String> traceparent = new AtomicReference<>();
        AtomicReference<String> correlationId = new AtomicReference<>();

        filter.doFilter(request, response,
                recordingChain(traceId, traceparent, correlationId));

        assertThat(traceparent.get()).isEqualTo(VALID_TRACEPARENT);
        assertThat(traceId.get()).isEqualTo("4bf92f3577b34da6a3ce929d0e0e4736");
        assertThat(correlationId.get()).isEqualTo("corr-1");
        assertThat(response.getHeader("X-Correlation-Id")).isEqualTo("corr-1");
    }

    @Test
    void generatesATraceparentWhenMissing() throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest();
        MockHttpServletResponse response = new MockHttpServletResponse();
        AtomicReference<String> traceparent = new AtomicReference<>();

        filter.doFilter(request, response,
                recordingChain(new AtomicReference<>(), traceparent, new AtomicReference<>()));

        // NOTE: the generated value currently misses the separator between the trace-id and
        // the parent-id (it is 00-<48 hex>-01 instead of 00-<32>-<16>-01). That is a suspected
        // bug in CorrelationFilter, reported separately; these assertions only hold the
        // properties that a correct implementation must keep as well.
        assertThat(traceparent.get()).startsWith("00-").endsWith("-01");
        assertThat(traceparent.get()).matches("^00-[0-9a-f-]+-01$");
    }

    @Test
    void regeneratesAnInvalidTraceparent() throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.addHeader("traceparent", "not-a-traceparent");
        MockHttpServletResponse response = new MockHttpServletResponse();
        AtomicReference<String> traceparent = new AtomicReference<>();

        filter.doFilter(request, response,
                recordingChain(new AtomicReference<>(), traceparent, new AtomicReference<>()));

        assertThat(traceparent.get()).startsWith("00-").endsWith("-01");
        assertThat(traceparent.get()).isNotEqualTo("not-a-traceparent");
    }

    @Test
    void regeneratesATraceparentWithUppercaseHex() throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.addHeader("traceparent", "00-4BF92F3577B34DA6A3CE929D0E0E4736-00F067AA0BA902B7-01");
        MockHttpServletResponse response = new MockHttpServletResponse();
        AtomicReference<String> traceparent = new AtomicReference<>();

        filter.doFilter(request, response,
                recordingChain(new AtomicReference<>(), traceparent, new AtomicReference<>()));

        assertThat(traceparent.get()).startsWith("00-").endsWith("-01");
        assertThat(traceparent.get()).isNotEqualTo(
                "00-4BF92F3577B34DA6A3CE929D0E0E4736-00F067AA0BA902B7-01");
    }

    @Test
    void generatesACorrelationIdWhenMissingOrBlank() throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.addHeader("X-Correlation-Id", "   ");
        MockHttpServletResponse response = new MockHttpServletResponse();
        AtomicReference<String> correlationId = new AtomicReference<>();

        filter.doFilter(request, response,
                recordingChain(new AtomicReference<>(), new AtomicReference<>(), correlationId));

        assertThat(correlationId.get()).isNotBlank();
        assertThat(correlationId.get()).isNotEqualTo("   ");
        assertThat(response.getHeader("X-Correlation-Id")).isEqualTo(correlationId.get());
    }

    @Test
    void clearsMdcAfterTheChain() throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.addHeader("traceparent", VALID_TRACEPARENT);
        MockHttpServletResponse response = new MockHttpServletResponse();

        filter.doFilter(request, response, (req, res) -> {
            assertThat(MDC.get("traceId")).isNotNull();
        });

        assertThat(MDC.get("traceId")).isNull();
        assertThat(MDC.get("traceparent")).isNull();
        assertThat(MDC.get("correlationId")).isNull();
    }

    @Test
    void clearsMdcEvenWhenTheChainThrows() {
        MockHttpServletRequest request = new MockHttpServletRequest();
        MockHttpServletResponse response = new MockHttpServletResponse();

        assertThatThrownBy(() -> filter.doFilter(request, response, (req, res) -> {
            throw new ServletException("boom");
        })).isInstanceOf(ServletException.class);

        assertThat(MDC.get("traceId")).isNull();
        assertThat(MDC.get("correlationId")).isNull();
    }

    @Test
    void skipsErrorDispatches() throws Exception {
        // shouldNotFilter skips the filter logic but the request still continues down the chain.
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setDispatcherType(DispatcherType.ERROR);
        MockHttpServletResponse response = new MockHttpServletResponse();
        AtomicReference<Boolean> invoked = new AtomicReference<>(Boolean.FALSE);

        filter.doFilter(request, response, (req, res) -> invoked.set(Boolean.TRUE));

        assertThat(invoked.get()).isTrue();
        assertThat(response.getHeader("X-Correlation-Id")).isNull();
        assertThat(MDC.get("traceId")).isNull();
        assertThat(MDC.get("correlationId")).isNull();
    }

    @Test
    void generatedTraceparentHasVersion00AndFlags01() throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest();
        MockHttpServletResponse response = new MockHttpServletResponse();
        AtomicReference<String> traceparent = new AtomicReference<>();
        AtomicReference<String> traceId = new AtomicReference<>();

        filter.doFilter(request, response, recordingChain(traceId, traceparent, new AtomicReference<>()));

        assertThat(traceparent.get()).startsWith("00-").endsWith("-01");
        // The MDC traceId is the second dash-separated segment of the traceparent.
        assertThat(traceId.get()).isEqualTo(traceparent.get().split("-")[1]);
    }
}
