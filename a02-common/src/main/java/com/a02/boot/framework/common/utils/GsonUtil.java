package com.a02.boot.framework.common.utils;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonParser;
import com.google.gson.TypeAdapter;
import com.google.gson.reflect.TypeToken;
import com.google.gson.stream.JsonReader;
import com.google.gson.stream.JsonWriter;

import java.io.IOException;
import java.lang.reflect.Type;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;

/**
 * Gson 工具类
 * <p>
 * 提供统一的 JSON 序列化与反序列化能力，默认忽略 null 字段，
 * 并与项目 Jackson 配置保持一致的时间格式（yyyy-MM-dd HH:mm:ss）。
 */
public final class GsonUtil {

    private static final String DEFAULT_DATE_FORMAT = "yyyy-MM-dd HH:mm:ss";
    private static final DateTimeFormatter DATE_TIME_FORMATTER = DateTimeFormatter.ofPattern(DEFAULT_DATE_FORMAT);

    private static final Gson GSON = createGson(false);
    private static final Gson PRETTY_GSON = createGson(true);

    private GsonUtil() {
    }

    /**
     * 获取默认 Gson 实例
     */
    public static Gson gson() {
        return GSON;
    }

    /**
     * 对象转 JSON 字符串
     */
    public static String toJson(Object obj) {
        return GSON.toJson(obj);
    }

    /**
     * 对象转格式化 JSON 字符串
     */
    public static String toJsonPretty(Object obj) {
        return PRETTY_GSON.toJson(obj);
    }

    /**
     * JSON 字符串转对象
     */
    public static <T> T fromJson(String json, Class<T> clazz) {
        return GSON.fromJson(json, clazz);
    }

    /**
     * JSON 字符串转对象（支持泛型）
     */
    public static <T> T fromJson(String json, Type type) {
        return GSON.fromJson(json, type);
    }

    /**
     * JSON 字符串转对象（TypeToken）
     */
    public static <T> T fromJson(String json, TypeToken<T> typeToken) {
        return GSON.fromJson(json, typeToken);
    }

    private static Gson createGson(boolean prettyPrinting) {
        GsonBuilder builder = new GsonBuilder()
                .disableHtmlEscaping()
                .registerTypeAdapter(LocalDateTime.class, new LocalDateTimeTypeAdapter().nullSafe());
        if (prettyPrinting) {
            builder.setPrettyPrinting();
        }
        return builder.create();
    }

    private static final class LocalDateTimeTypeAdapter extends TypeAdapter<LocalDateTime> {
        @Override
        public void write(JsonWriter out, LocalDateTime value) throws IOException {
            out.value(DATE_TIME_FORMATTER.format(value));
        }

        @Override
        public LocalDateTime read(JsonReader in) throws IOException {
            String value = JsonParser.parseReader(in).getAsString();
            try {
                return LocalDateTime.parse(value, DATE_TIME_FORMATTER);
            } catch (DateTimeParseException e) {
                throw new DateTimeParseException(
                        "Invalid LocalDateTime at " + in.getPreviousPath() + ", expected " + DEFAULT_DATE_FORMAT,
                        value, e.getErrorIndex(), e);
            }
        }
    }
}
