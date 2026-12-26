package com.a02.boot.demo;

import com.a02.boot.demo.controller.DemoController.UserVO;
import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

import static org.assertj.core.api.Assertions.assertThat;

class DesensitizeSerializerTest {

    @Test
    void nonEmptyOmitsEmptyContactFieldsButStillMasksValues() {
        ObjectMapper mapper = new ObjectMapper().setDefaultPropertyInclusion(JsonInclude.Include.NON_EMPTY);
        UserVO user = new UserVO();
        user.setMobile("");
        user.setEmail("");
        JsonNode empty = mapper.valueToTree(user);
        assertThat(empty.has("mobile")).isFalse();
        assertThat(empty.has("email")).isFalse();

        user.setMobile("13800138000");
        user.setEmail("alice@example.com");
        JsonNode filled = mapper.valueToTree(user);
        assertThat(filled.path("mobile").textValue()).isEqualTo("138****8000");
        assertThat(filled.path("email").textValue()).isEqualTo("a***@example.com");
    }

    @ParameterizedTest
    @EnumSource(value = JsonInclude.Include.class, names = {"ALWAYS", "NON_NULL"})
    void otherInclusionRulesKeepEmptyStrings(JsonInclude.Include inclusion) {
        ObjectMapper mapper = new ObjectMapper().setDefaultPropertyInclusion(inclusion);
        UserVO user = new UserVO();
        user.setEmail("");
        JsonNode data = mapper.valueToTree(user);
        assertThat(data.path("email").textValue()).isEmpty();
    }
}
