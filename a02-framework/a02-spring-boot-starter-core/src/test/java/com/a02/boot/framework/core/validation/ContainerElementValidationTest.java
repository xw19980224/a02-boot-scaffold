package com.a02.boot.framework.core.validation;

import com.a02.boot.framework.common.enums.BasicEnum;
import jakarta.validation.ConstraintViolation;
import jakarta.validation.ElementKind;
import jakarta.validation.Path;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import jakarta.validation.ValidatorFactory;
import jakarta.validation.constraints.NotBlank;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ContainerElementValidationTest {

    private static final ValidatorFactory FACTORY = Validation.buildDefaultValidatorFactory();
    private static final Validator VALIDATOR = FACTORY.getValidator();

    @AfterAll
    static void closeFactory() {
        FACTORY.close();
    }

    @Test
    void reportsIndexOfInvalidMobileAndLeavesRequiredCheckToNotBlank() {
        class Request {
            List<@Mobile String> mobiles = Arrays.asList("13800138000", "123", null);
            List<@NotBlank @Mobile String> required = Arrays.asList("13800138000", null);
        }
        Request request = new Request();
        assertEquals(1, element(VALIDATOR.validateProperty(request, "mobiles"), Mobile.class).getIndex());
        assertEquals(1, element(VALIDATOR.validateProperty(request, "required"), NotBlank.class).getIndex());
    }

    @Test
    void reportsKeyOfInvalidMapValueAndHonorsFlagOptions() {
        class Request {
            Map<String, @Flag({"0", "1"}) Integer> flags = Map.of("start", 0, "end", 2);
        }
        var errors = VALIDATOR.validate(new Request());
        assertEquals("end", element(errors, Flag.class).getKey());
        assertEquals("状态值不在允许范围 [0, 1] 内", errors.iterator().next().getMessage());
    }

    @Test
    void preservesCustomFlagMessageAndAcceptsNull() {
        class Request {
            @Flag(value = {"-1", "2"}, message = "请选择订单状态")
            Integer status;
        }
        assertTrue(VALIDATOR.validateValue(Request.class, "status", null).isEmpty());
        assertTrue(VALIDATOR.validateValue(Request.class, "status", -1).isEmpty());
        var errors = VALIDATOR.validateValue(Request.class, "status", 0);
        assertEquals(1, errors.size());
        assertEquals("请选择订单状态", errors.iterator().next().getMessage());
    }

    @Test
    void validatesNestedEnumCodes() {
        class Request {
            Map<String, List<@InEnum(State.class) Integer>> states = Map.of("row", List.of(1, 2));
        }
        assertEquals(1, element(VALIDATOR.validate(new Request()), InEnum.class).getIndex());
    }

    @Test
    void checksMapKeysAndListElementsWithoutChangingScalarValidation() {
        class Request {
            Map<@Chinese String, Integer> labels = Map.of("测试", 1, "ABC", 2);
            List<@Email String> emails = List.of("bad");
            List<@IdCard String> ids = List.of("short");
            List<@Xss String> texts = List.of("<b>hello</b>");
            @Mobile String phone = "123";
        }
        Request request = new Request();
        Set<ConstraintViolation<Request>> violations = VALIDATOR.validate(request);
        assertEquals(5, violations.size());
        assertEquals(Set.of("labels", "emails", "ids", "texts", "phone"), violations.stream()
                .map(v -> v.getPropertyPath().iterator().next().getName()).collect(Collectors.toSet()));
        assertTrue(VALIDATOR.validateValue(Request.class, "phone", "13800138000").isEmpty());
    }

    private static Path.Node element(Set<? extends ConstraintViolation<?>> errors, Class<?> annotation) {
        assertEquals(1, errors.size());
        ConstraintViolation<?> error = errors.iterator().next();
        assertEquals(annotation, error.getConstraintDescriptor().getAnnotation().annotationType());
        var nodes = error.getPropertyPath().iterator();
        Path.Node last = nodes.next();
        while (nodes.hasNext()) {
            last = nodes.next();
        }
        assertEquals(ElementKind.CONTAINER_ELEMENT, last.getKind());
        return last;
    }

    private enum State implements BasicEnum<Integer, State> {
        ACTIVE;

        @Override
        public Integer getCode() {
            return 1;
        }
    }
}
