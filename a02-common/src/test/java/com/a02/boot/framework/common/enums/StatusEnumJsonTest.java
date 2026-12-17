package com.a02.boot.framework.common.enums;

import com.a02.boot.framework.common.domain.ApiResponse;
import com.a02.boot.framework.common.utils.GsonUtil;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.google.gson.reflect.TypeToken;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

class StatusEnumJsonTest {

    private record Product(int id, StatusEnum state) {
    }

    @Test
    void readsJacksonStatusCodesInApiResponse() throws Exception {
        var products = List.of(new Product(1, StatusEnum.ENABLE), new Product(2, StatusEnum.DISABLE));
        String json = new ObjectMapper().writeValueAsString(ApiResponse.success(products));

        var response = GsonUtil.fromJson(json, new TypeToken<ApiResponse<List<Product>>>() {});
        assertEquals(products, response.getData());
    }

    @ParameterizedTest
    @EnumSource(StatusEnum.class)
    void acceptsNumericAndQuotedCodesWithoutChangingOutput(StatusEnum state) throws Exception {
        String code = state.getCode().toString();
        String name = "\"" + state.name() + "\"";

        assertEquals(code, new ObjectMapper().writeValueAsString(state));
        assertEquals(name, GsonUtil.toJson(state));
        assertEquals(name, GsonUtil.toJsonPretty(state));
        assertEquals(state, GsonUtil.fromJson(name, StatusEnum.class));
        assertEquals(state, GsonUtil.fromJson(code, StatusEnum.class));
        assertEquals(state, GsonUtil.fromJson("\"" + code + "\"", StatusEnum.class));
    }

    @Test
    void nullAndUnknownCodesStillHaveNoMatchingState() {
        assertNull(GsonUtil.fromJson("null", StatusEnum.class));
        assertNull(GsonUtil.fromJson("2", StatusEnum.class));
        assertNull(GsonUtil.fromJson("\"unknown\"", StatusEnum.class));
    }
}
