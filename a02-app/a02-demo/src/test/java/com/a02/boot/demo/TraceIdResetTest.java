package com.a02.boot.demo;

import com.a02.boot.framework.web.trace.TraceIdFilter;
import jakarta.servlet.http.HttpServletResponse;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.slf4j.MDC;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

import static com.a02.boot.framework.common.constants.CommonConstants.TRACE_ID;
import static com.a02.boot.framework.common.constants.CommonConstants.TRACE_ID_HEADER;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalStateException;

class TraceIdResetTest {

    @ParameterizedTest
    @NullSource
    @ValueSource(strings = "from-client")
    void resetsKeepOnlyTheOriginalTraceIdAndTheNewBody(String incoming) throws Exception {
        var request = new MockHttpServletRequest();
        if (incoming != null) {
            request.addHeader(TRACE_ID_HEADER, incoming);
        }
        var response = new MockHttpServletResponse();

        new TraceIdFilter().doFilter(request, response, (req, res) -> {
            var http = (HttpServletResponse) res;
            String id = MDC.get(TRACE_ID);
            assertThat(id).isNotBlank();
            if (incoming != null) {
                assertThat(id).isEqualTo(incoming);
            }
            for (int i = 0; i < 2; i++) {
                http.setHeader("X-Stale", "old");
                http.getOutputStream().write(1);
                http.reset();
                assertThat(http.getHeaders(TRACE_ID_HEADER)).containsExactly(id);
                assertThat(http.containsHeader("X-Stale")).isFalse();
            }
            http.getOutputStream().write(2);
            http.flushBuffer();
            assertThat(response.getHeaders(TRACE_ID_HEADER)).containsExactly(id);
        });

        assertThat(response.getContentAsByteArray()).containsExactly(2);
    }

    @Test
    void resetStillFailsAfterCommit() throws Exception {
        var response = new MockHttpServletResponse();
        new TraceIdFilter().doFilter(new MockHttpServletRequest(), response, (req, res) -> {
            res.flushBuffer();
            assertThatIllegalStateException().isThrownBy(res::reset);
            assertThat(response.getHeader(TRACE_ID_HEADER)).isEqualTo(MDC.get(TRACE_ID));
        });
    }
}
