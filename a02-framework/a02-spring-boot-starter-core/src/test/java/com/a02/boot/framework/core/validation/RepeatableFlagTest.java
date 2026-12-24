package com.a02.boot.framework.core.validation;

import jakarta.validation.Validation;
import jakarta.validation.Validator;
import jakarta.validation.ValidatorFactory;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class RepeatableFlagTest {
    private interface Create {}
    private interface Update {}

    private static final ValidatorFactory FACTORY = Validation.buildDefaultValidatorFactory();
    private static final Validator VALIDATOR = FACTORY.getValidator();

    private static class Request {
        @Flag(value = {"0"}, groups = Create.class, message = "create")
        @Flag(value = {"0", "1"}, groups = Update.class, message = "update")
        Integer status;
    }

    @AfterAll
    static void closeFactory() {
        FACTORY.close();
    }

    @Test
    void selectsAllowedValuesByGroup() {
        Request request = new Request();
        request.status = 1;
        var violations = VALIDATOR.validate(request, Create.class);
        assertEquals(1, violations.size());
        assertEquals("create", violations.iterator().next().getMessage());
        assertTrue(VALIDATOR.validate(request, Update.class).isEmpty());
        assertTrue(VALIDATOR.validate(request).isEmpty());

        request.status = 2;
        assertEquals(2, VALIDATOR.validate(request, Create.class, Update.class).size());
        request.status = null;
        assertTrue(VALIDATOR.validate(request, Create.class, Update.class).isEmpty());
    }

    @Test
    void validatesEachListElementInTheSelectedGroup() {
        class Batch {
            List<@Flag(value = "0", groups = Create.class)
                    @Flag(value = {"0", "1"}, groups = Update.class) Integer> statuses = List.of(0, 1);
        }
        Batch batch = new Batch();
        var violations = VALIDATOR.validate(batch, Create.class);
        assertEquals(1, violations.size());
        assertEquals(1, violations.iterator().next().getInvalidValue());
        assertTrue(VALIDATOR.validate(batch, Update.class).isEmpty());
    }
}
