package com.a02.boot.framework.common.utils;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonDeserializationContext;
import com.google.gson.JsonDeserializer;
import com.google.gson.JsonElement;
import com.google.gson.JsonNull;
import com.google.gson.JsonParseException;
import com.google.gson.JsonPrimitive;
import com.google.gson.JsonSerializationContext;
import com.google.gson.JsonSerializer;
import com.google.gson.reflect.TypeToken;

import java.lang.reflect.Type;
import java.time.DateTimeException;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.time.format.ResolverStyle;
import java.util.Date;
import java.util.regex.Pattern;

/**
 * Gson 工具类
 * <p>
 * 提供统一的 JSON 序列化与反序列化能力，默认忽略 null 字段，
 * {@link LocalDateTime} 使用 yyyy-MM-dd HH:mm:ss。
 * {@link Date} 也可按系统时区读取该格式，写出时仍采用 Gson 默认格式。
 * 本地时间处于夏令时跳过或重复的时段时，应传入带偏移量的 ISO 时间。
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
                .registerTypeAdapter(Date.class, new DateReader())
                .registerTypeAdapter(LocalDateTime.class, new LocalDateTimeTypeAdapter());
        if (prettyPrinting) {
            builder.setPrettyPrinting();
        }
        return builder.create();
    }

    private static final class DateReader implements JsonDeserializer<Date> {
        private static final Pattern LOCAL_TEXT = Pattern.compile(
                "[0-9]{4}-[0-9]{2}-[0-9]{2} [0-9]{2}:[0-9]{2}:[0-9]{2}");
        private static final DateTimeFormatter LOCAL_SECONDS = DateTimeFormatter
                .ofPattern("uuuu-MM-dd HH:mm:ss").withResolverStyle(ResolverStyle.STRICT);
        private static final Gson DEFAULT_GSON = new Gson();

        @Override
        public Date deserialize(JsonElement json, Type type, JsonDeserializationContext context) {
            if (json.isJsonPrimitive() && json.getAsJsonPrimitive().isString()) {
                String text = json.getAsString();
                if (LOCAL_TEXT.matcher(text).matches()) {
                    return readLocalTime(text);
                }
            }
            return DEFAULT_GSON.fromJson(json, Date.class);
        }

        private static Date readLocalTime(String text) {
            try {
                LocalDateTime time = LocalDateTime.parse(text, LOCAL_SECONDS);
                var offsets = ZoneId.systemDefault().getRules().getValidOffsets(time);
                if (offsets.size() != 1) {
                    throw new JsonParseException("Local date requires an explicit UTC offset");
                }
                return Date.from(time.toInstant(offsets.get(0)));
            } catch (DateTimeException e) {
                throw new JsonParseException("Expected " + DEFAULT_DATE_FORMAT, e);
            }
        }
    }

    private static final class LocalDateTimeTypeAdapter implements JsonSerializer<LocalDateTime>, JsonDeserializer<LocalDateTime> {

        @Override
        public JsonElement serialize(LocalDateTime src, Type typeOfSrc, JsonSerializationContext context) {
            if (src == null) {
                return JsonNull.INSTANCE;
            }
            return new JsonPrimitive(DATE_TIME_FORMATTER.format(src));
        }

        @Override
        public LocalDateTime deserialize(JsonElement json, Type typeOfT, JsonDeserializationContext context)
                throws JsonParseException {
            if (json == null || json.isJsonNull()) {
                return null;
            }
            return LocalDateTime.parse(json.getAsString(), DATE_TIME_FORMATTER);
        }
    }
}
