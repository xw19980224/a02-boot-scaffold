package com.a02.boot.demo.controller;

import com.a02.boot.framework.common.domain.ApiResponse;
import com.a02.boot.framework.common.enums.ResponseEnum;
import com.a02.boot.module.shipping.ShippingCalculator;
import com.fasterxml.jackson.core.JsonFactory;
import com.fasterxml.jackson.core.JsonParser;
import com.fasterxml.jackson.core.JsonToken;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validator;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import lombok.RequiredArgsConstructor;
import org.springframework.util.StringUtils;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RestController;

import java.io.IOException;
import java.math.BigDecimal;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.HashSet;
import java.util.Set;

/** 演示如何在应用层校验请求并调用独立的业务模块。 */
@RestController
@RequiredArgsConstructor
public class ShippingQuoteController {

    private static final JsonFactory JSON_FACTORY = new JsonFactory();

    private final ShippingCalculator calculator;
    private final ObjectMapper objectMapper;
    private final Validator validator;

    /** 试算单件包裹运费，不创建订单。 */
    @PostMapping("/demo/shipping/quote")
    public ApiResponse<ShippingCalculator.Quote> quote(HttpServletRequest httpRequest) throws IOException {
        byte[] body = httpRequest.getInputStream().readAllBytes();
        if (hasDuplicateRootWeight(body)) {
            return ApiResponse.failed(ResponseEnum.BAD_REQUEST.getCode(), "weightKg 字段重复，请只提供一个重量");
        }

        QuoteRequest request;
        try {
            request = objectMapper.readValue(body, QuoteRequest.class);
        } catch (IOException ex) {
            return ApiResponse.failed(ResponseEnum.BAD_REQUEST);
        }
        if (request == null) {
            return ApiResponse.failed(ResponseEnum.BAD_REQUEST);
        }

        Set<ConstraintViolation<QuoteRequest>> violations = validator.validate(request);
        if (!violations.isEmpty()) {
            String message = violations.stream()
                    .map(ConstraintViolation::getMessage)
                    .filter(StringUtils::hasText)
                    .findFirst()
                    .orElse("参数校验失败");
            return ApiResponse.failed(ResponseEnum.BAD_REQUEST.getCode(), message);
        }
        return ApiResponse.success(calculator.quote(request.weightKg()));
    }

    /**
     * 只检查根对象里重复出现的 weightKg。
     * 嵌套对象里的同名字段不会参与报价，保持原来的忽略行为。
     */
    static boolean hasDuplicateRootWeight(byte[] body) {
        if (body == null || body.length == 0) {
            return false;
        }
        Deque<Set<String>> objects = new ArrayDeque<>();
        int objectDepth = 0;
        boolean duplicate = false;
        try (JsonParser parser = JSON_FACTORY.createParser(body)) {
            JsonToken token;
            while ((token = parser.nextToken()) != null) {
                if (token == JsonToken.START_OBJECT) {
                    objectDepth++;
                    objects.push(new HashSet<>());
                } else if (token == JsonToken.END_OBJECT) {
                    if (!objects.isEmpty()) {
                        objects.pop();
                    }
                    objectDepth--;
                } else if (token == JsonToken.FIELD_NAME && objectDepth == 1 && !objects.isEmpty()) {
                    String name = parser.currentName();
                    if (!objects.peek().add(name) && "weightKg".equals(name)) {
                        duplicate = true;
                    }
                }
            }
        } catch (IOException ex) {
            return duplicate;
        }
        return duplicate;
    }

    /** @param weightKg 包裹重量（公斤） */
    public record QuoteRequest(
            @NotNull(message = "重量不能为空")
            @Positive(message = "重量必须大于 0")
            @Max(value = ShippingCalculator.MAX_KG, message = "重量不能超过 {value} 公斤")
            BigDecimal weightKg) {
    }
}