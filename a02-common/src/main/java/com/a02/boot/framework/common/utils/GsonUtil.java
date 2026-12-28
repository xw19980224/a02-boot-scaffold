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
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;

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
                .registerTypeAdapter(LocalDateTime.class, new LocalDateTimeTypeAdapter());
        if (prettyPrinting) {
            builder.setPrettyPrinting();
        }
        return builder.create();
    }

    private static final class LocalDateTimeTypeAdapter implements JsonSerializer<LocalDateTime>, JsonDeserializer<LocalDateTime> {

        // 两位数文本仅在类初始化时创建，时间字段共用，避免逐字段临时对象。
        private static final String[] PAIRS = new String[100];

        static {
            for (int i = 0; i < PAIRS.length; i++) {
                PAIRS[i] = i < 10 ? "0" + i : Integer.toString(i);
            }
        }

        @Override
        public JsonElement serialize(LocalDateTime src, Type typeOfSrc, JsonSerializationContext context) {
            if (src == null) {
                return JsonNull.INSTANCE;
            }
            int year = src.getYear();
            if (year < 1 || year > 9999) {
                // 零年、负年份及五位以上年份仍交给原格式器处理。
                return new JsonPrimitive(DATE_TIME_FORMATTER.format(src));
            }
            return new JsonPrimitive(PAIRS[year / 100] + PAIRS[year % 100]
                    + "-" + PAIRS[src.getMonthValue()] + "-" + PAIRS[src.getDayOfMonth()]
                    + " " + PAIRS[src.getHour()] + ":" + PAIRS[src.getMinute()] + ":" + PAIRS[src.getSecond()]);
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
