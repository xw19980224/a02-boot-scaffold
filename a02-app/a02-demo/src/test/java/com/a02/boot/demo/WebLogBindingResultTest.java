package com.a02.boot.demo;

import com.a02.boot.framework.web.log.annotation.WebLog;
import com.a02.boot.framework.web.log.aspect.LogAspect;
import com.a02.boot.framework.web.log.entity.ApiLog;
import com.a02.boot.framework.web.log.event.WebLogEvent;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.aop.aspectj.annotation.AspectJProxyFactory;
import org.springframework.validation.BeanPropertyBindingResult;
import org.springframework.validation.BindingResult;
import org.springframework.validation.Errors;
import org.springframework.validation.SimpleErrors;

import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class WebLogBindingResultTest {

    private final ObjectMapper mapper = new ObjectMapper();
    private final List<ApiLog> events = new ArrayList<>();
    private final Endpoint endpoint;

    WebLogBindingResultTest() {
        AspectJProxyFactory proxy = new AspectJProxyFactory(new Endpoint());
        proxy.addAspect(new LogAspect(mapper, event -> events.add(((WebLogEvent) event).getApiLog())));
        endpoint = proxy.getProxy();
    }

    @Test
    void validFormAndBindingResultRemainReadableAsJson() throws Exception {
        Form form = new Form("A-17");
        BindingResult result = new BeanPropertyBindingResult(form, "form");

        endpoint.save(form, result);

        assertRequest("""
                {"form":{"item":"A-17"},"result":{"errorCount":0}}
                """);
    }

    @Test
    void recordsFieldAndGlobalErrorsWithoutRepeatingTheExcludedForm() throws Exception {
        Form form = new Form("A-17");
        BindingResult result = new BeanPropertyBindingResult(form, "form");
        result.rejectValue("item", "unavailable");
        result.reject("invalidOrder");

        assertThat(endpoint.check(form, result, 42)).isEqualTo(2);

        assertRequest("""
                {"form":"******","errors":{"errorCount":2},"batch":42}
                """);
    }

    @Test
    void acceptsErrorsWithoutABindingResult() throws Exception {
        Form form = new Form("A-17");
        Errors errors = new SimpleErrors(form);
        errors.reject("invalidOrder");

        assertThat(endpoint.check(form, errors, 42)).isOne();
        assertRequest("""
                {"form":"******","errors":{"errorCount":1},"batch":42}
                """);
    }

    @Test
    void explicitExclusionTakesPrecedenceOverTheSummary() throws Exception {
        endpoint.hide(new BeanPropertyBindingResult(new Form("A-17"), "form"));

        assertRequest("""
                {"result":"******"}
                """);
    }

    private void assertRequest(String expected) throws Exception {
        assertThat(events).hasSize(1);
        assertThat(mapper.readTree(events.get(0).getRequest())).isEqualTo(mapper.readTree(expected));
    }

    record Form(String item) {
    }

    static class Endpoint {
        @WebLog
        public void save(Form form, BindingResult result) {
        }

        @WebLog(excludeParamNames = "form")
        public int check(Form form, Errors errors, int batch) {
            return errors.getErrorCount();
        }

        @WebLog(excludeParamNames = "result")
        public void hide(BindingResult result) {
        }
    }
}
