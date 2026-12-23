package com.a02.boot.demo;

import com.a02.boot.framework.web.trace.TraceIdFilter;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;
import org.slf4j.MDC;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

import java.io.IOException;
import java.util.Map;

import static com.a02.boot.framework.common.constants.CommonConstants.TRACE_ID;
import static com.a02.boot.framework.common.constants.CommonConstants.TRACE_ID_HEADER;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.junit.jupiter.api.Assertions.fail;

class TraceIdFilterTest {

    private final TraceIdFilter filter = new TraceIdFilter();
    private final MockHttpServletRequest request = new MockHttpServletRequest();
    private final MockHttpServletResponse response = new MockHttpServletResponse();
    private Map<String, String> original;

    @BeforeEach
    void isolateMdc() {
        original = MDC.getCopyOfContextMap();
        MDC.clear();
    }

    @AfterEach
    void restoreMdc() {
        if (original == null) {
            MDC.clear();
        } else {
            MDC.setContextMap(original);
        }
    }

    @Test
    void restoresOuterTraceOnlyAfterSuccessfulRequest() throws Exception {
        MDC.put(TRACE_ID, "outer");
        request.addHeader(TRACE_ID_HEADER, "incoming");

        filter.doFilter(request, response, (req, res) -> {
            assertThat(MDC.get(TRACE_ID)).isEqualTo("incoming");
            assertThat(response.getHeader(TRACE_ID_HEADER)).isEqualTo("incoming");
            MDC.put("operation", "done");
        });

        assertThat(MDC.get(TRACE_ID)).isEqualTo("outer");
        assertThat(MDC.get("operation")).isEqualTo("done");
    }

    @Test
    void restoresOuterTraceWhenChainThrows() {
        MDC.put(TRACE_ID, "outer");
        IOException failure = new IOException("chain failed");

        assertThatThrownBy(() -> filter.doFilter(request, response, (req, res) -> {
            throw failure;
        })).isSameAs(failure);

        assertThat(MDC.get(TRACE_ID)).isEqualTo("outer");
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = "outer")
    void restoresTraceWhenHeaderWriteFails(String previous) {
        if (previous != null) {
            MDC.put(TRACE_ID, previous);
        }
        request.addHeader(TRACE_ID_HEADER, "incoming");
        IllegalStateException failure = new IllegalStateException("header rejected");
        var rejectingResponse = new MockHttpServletResponse() {
            @Override
            public void setHeader(String name, String value) {
                throw failure;
            }
        };

        assertThatThrownBy(() -> filter.doFilter(request, rejectingResponse,
                (req, res) -> fail("chain must not run"))).isSameAs(failure);

        assertThat(MDC.get(TRACE_ID)).isEqualTo(previous);
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = "   ")
    void generatesAndRemovesTraceWhenNoOuterTraceExists(String header) throws Exception {
        if (header != null) {
            request.addHeader(TRACE_ID_HEADER, header);
        }

        filter.doFilter(request, response, (req, res) -> {
            String generated = response.getHeader(TRACE_ID_HEADER);
            assertThat(generated).matches("[0-9a-fA-F]{32}");
            assertThat(MDC.get(TRACE_ID)).isEqualTo(generated);
        });

        assertThat(MDC.get(TRACE_ID)).isNull();
    }
}
