package com.a02.boot.framework.web.desensitize.serializer;

import com.a02.boot.framework.web.desensitize.annotation.Desensitize;
import com.a02.boot.framework.web.desensitize.util.DesensitizeUtils;
import com.fasterxml.jackson.core.JsonGenerator;
import com.fasterxml.jackson.databind.BeanProperty;
import com.fasterxml.jackson.databind.JavaType;
import com.fasterxml.jackson.databind.JsonMappingException;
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
    public JsonSerializer<?> createContextual(SerializerProvider prov, BeanProperty property) throws JsonMappingException {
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

        JavaType type = property.getType();
        if (annotation != null && type.isContainerType()) {
            if (!type.getContentType().hasRawClass(String.class)) {
                return prov.reportBadDefinition(type, "@Desensitize 只支持字符串元素或字符串 Map 值");
            }
            // 让 Jackson 处理容器结构、空值和键，contentUsing 只处理每个字符串。
            return prov.findValueSerializer(type, property);
        }
        return this;
    }

    /** 容器元素共用所在字段的脱敏规则，不再按字段类型查找容器序列化器。 */
    public static final class Element extends DesensitizeSerializer {
        @Override
        public JsonSerializer<?> createContextual(SerializerProvider prov, BeanProperty property) {
            return new DesensitizeSerializer(property.getAnnotation(Desensitize.class));
        }
    }
}
