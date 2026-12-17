package com.a02.boot.demo;

import com.a02.boot.framework.web.log.annotation.WebLog;
import com.a02.boot.framework.web.log.aspect.LogAspect;
import com.a02.boot.framework.web.log.entity.ApiLog;
import com.a02.boot.framework.web.log.event.WebLogEvent;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.servlet.ServletRequest;
import jakarta.servlet.ServletResponse;
import jakarta.servlet.http.Part;
import org.junit.jupiter.api.Test;
import org.springframework.aop.aspectj.annotation.AspectJProxyFactory;
import org.springframework.web.multipart.MultipartFile;

import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class WebLogRequestTest {

    private final List<ApiLog> logs = new ArrayList<>();
    private final ObjectMapper mapper = new ObjectMapper();
    private final LogAspect aspect = new LogAspect(mapper,
            event -> logs.add(((WebLogEvent) event).getApiLog()));

    private OrderService service(OrderService next) {
        var factory = new AspectJProxyFactory(new OrderService(next));
        factory.addAspect(aspect);
        return factory.getProxy();
    }

    @Test
    void recordsSubmittedQuantityBeforeStockAdjustment() throws Exception {
        var order = new LinkedHashMap<>(Map.of("quantity", 10));
        assertEquals(3, service(null).adjust(order));
        assertEquals(3, order.get("quantity"));
        assertEquals("3", logs.get(0).getResponse());
        assertEquals(10, requestedQuantity(0));
    }

    @Test
    void exceptionDoesNotReplaceInputOrChangeFailureStatus() throws Exception {
        var order = new Order(10);
        var ex = assertThrows(IllegalStateException.class, () -> service(null).reject(order));
        assertEquals("缺货", ex.getMessage());
        assertEquals(1, logs.get(0).getStatus());
        assertEquals(10, requestedQuantity(0));
    }

    @Test
    void nestedCallsRecordTheirOwnEntryValues() throws Exception {
        var order = new LinkedHashMap<>(Map.of("quantity", 10));
        assertEquals(3, service(service(null)).adjust(order));
        assertEquals(2, logs.size());
        assertEquals(7, requestedQuantity(0));
        assertEquals(10, requestedQuantity(1));
    }

    @Test
    void disabledRequestLoggingDoesNotInspectArguments() {
        var order = new Order(10);
        service(null).skip(order);
        assertEquals(0, order.reads);
        assertEquals("", logs.get(0).getRequest());
    }

    @Test
    void loggingDoesNotConsumeNestedStreamOrIterator() {
        var lines = new Lines(Stream.of(2, 3), List.of(5).iterator());
        assertEquals(10, service(null).sum(lines));
        assertEquals(1, logs.size());
    }

    @Test
    void skipsServletAndUploadObjectsBeforeBusinessCodeRuns() {
        var form = new LinkedHashMap<String, Object>();
        for (Class<?> type : List.of(MultipartFile.class, Part.class, ServletRequest.class, ServletResponse.class)) {
            form.put(type.getSimpleName(), Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[]{type},
                    (proxy, method, args) -> { throw new AssertionError(method); }));
        }
        assertEquals(4, service(null).count(form));
        assertEquals(1, logs.size());
    }

    @Test
    void customMapperWithoutCopyKeepsOriginalLoggingPath() throws Exception {
        ObjectMapper custom = new ObjectMapper() {};
        var factory = new AspectJProxyFactory(new OrderService(null));
        factory.addAspect(new LogAspect(custom, event -> logs.add(((WebLogEvent) event).getApiLog())));
        OrderService service = factory.getProxy();
        assertEquals(3, service.adjust(new LinkedHashMap<>(Map.of("quantity", 10))));
        assertEquals(3, requestedQuantity(0));
    }

    private int requestedQuantity(int index) throws Exception {
        String json = logs.get(index).getRequest();
        return mapper.readTree(json).at("/order/quantity").asInt();
    }

    record Lines(Stream<Integer> items, Iterator<Integer> extras) {
    }

    static class Order {
        private int quantity;
        private int reads;

        Order(int quantity) {
            this.quantity = quantity;
        }

        public int getQuantity() {
            reads++;
            return quantity;
        }
    }

    static class OrderService {
        private final OrderService next;

        OrderService(OrderService next) {
            this.next = next;
        }

        @WebLog
        public int adjust(Map<String, Integer> order) {
            order.put("quantity", next == null ? 3 : 7);
            return next == null ? order.get("quantity") : next.adjust(order);
        }

        @WebLog
        public void reject(Order order) {
            order.quantity = 0;
            throw new IllegalStateException("缺货");
        }

        @WebLog(isSaveRequestData = false)
        public void skip(Order order) {
        }

        @WebLog
        public int count(Map<String, Object> form) {
            return form.size();
        }

        @WebLog
        public int sum(Lines lines) {
            return lines.items().mapToInt(Integer::intValue).sum() + lines.extras().next();
        }
    }
}
