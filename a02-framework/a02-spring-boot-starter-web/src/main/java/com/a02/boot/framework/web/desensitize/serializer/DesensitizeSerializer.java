package com.a02.boot.framework.web.desensitize.serializer;

import com.a02.boot.framework.web.desensitize.annotation.Desensitize;
import com.a02.boot.framework.web.desensitize.util.DesensitizeUtils;
import com.fasterxml.jackson.core.JsonGenerator;
import com.fasterxml.jackson.databind.BeanProperty;
import com.fasterxml.jackson.databind.JsonSerializer;
import com.fasterxml.jackson.databind.SerializerProvider;
import com.fasterxml.jackson.databind.ser.ContextualSerializer;

import java.io.IOException;
import java.util.Objects;

/**
 * 脱敏序列化器
 */
public class DesensitizeSerializer extends JsonSerializer<String> implements ContextualSerializer {

    private Desensitize desensitize;

    public DesensitizeSerializer() {
    }

    public DesensitizeSerializer(Desensitize desensitize) {
        this.desensitize = desensitize;
    }

    /** 让 Jackson 的 NON_EMPTY 按原始字符串判空，不把空白字符当成空串。 */
    @Override
    public boolean isEmpty(SerializerProvider provider, String value) {
        return value == null || value.isEmpty();
    }

    @Override
    public void serialize(String value, JsonGenerator gen, SerializerProvider serializers) throws IOException {
        if (value == null || desensitize == null) {
            gen.writeString(value);
            return;
        }

        String maskedValue = switch (desensitize.type()) {
            case PHONE -> DesensitizeUtils.phone(value);
            case ID_CARD -> DesensitizeUtils.idCard(value);
            case EMAIL -> DesensitizeUtils.email(value);
            case BANK_CARD -> DesensitizeUtils.bankCard(value);
            case NAME -> DesensitizeUtils.name(value);
            case ADDRESS -> DesensitizeUtils.address(value);
            case PASSWORD -> DesensitizeUtils.password();
            case CUSTOM -> DesensitizeUtils.custom(value, desensitize.prefixLength(),
                    desensitize.suffixLength(), desensitize.maskChar());
        };

        gen.writeString(maskedValue);
    }

    @Override
    public JsonSerializer<?> createContextual(SerializerProvider prov, BeanProperty property) {
        if (property == null) {
            return this;
        }

        Desensitize annotation = property.getAnnotation(Desensitize.class);
        if (annotation == null) {
            annotation = property.getContextAnnotation(Desensitize.class);
        }

        if (annotation != null && Objects.equals(String.class, property.getType().getRawClass())) {
            return new DesensitizeSerializer(annotation);
        }

        return this;
    }
}
