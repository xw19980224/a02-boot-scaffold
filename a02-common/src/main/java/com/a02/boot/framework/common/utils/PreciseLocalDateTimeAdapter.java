package com.a02.boot.framework.common.utils;

import com.google.gson.JsonSyntaxException;
import com.google.gson.TypeAdapter;
import com.google.gson.stream.JsonReader;
import com.google.gson.stream.JsonToken;
import com.google.gson.stream.JsonWriter;

import java.io.IOException;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeFormatterBuilder;
import java.time.format.DateTimeParseException;
import java.time.format.ResolverStyle;
import java.util.Locale;

import static java.time.temporal.ChronoField.NANO_OF_SECOND;

/**
 * 在需要保留小数秒的 LocalDateTime 字段上使用
 * {@code @JsonAdapter(PreciseLocalDateTimeAdapter.class)}。
 * 接受原有整秒文本和 1 至 9 位小数秒。沿用注解默认的 nullSafe=true。
 */
public final class PreciseLocalDateTimeAdapter extends TypeAdapter<LocalDateTime> {
    private static final DateTimeFormatter FORMAT = new DateTimeFormatterBuilder()
            .appendPattern("uuuu-MM-dd HH:mm:ss")
            .appendFraction(NANO_OF_SECOND, 0, 9, true)
            .toFormatter(Locale.ROOT).withResolverStyle(ResolverStyle.STRICT);

    @Override
    public void write(JsonWriter out, LocalDateTime value) throws IOException {
        out.value(FORMAT.format(value));
    }

    @Override
    public LocalDateTime read(JsonReader in) throws IOException {
        String path = in.getPath();
        if (in.peek() != JsonToken.STRING) {
            throw new JsonSyntaxException("Expected local date-time string at " + path);
        }
        String text = in.nextString();
        if (text.endsWith(".")) {
            throw new JsonSyntaxException("Missing fractional digits at " + path);
        }
        try {
            return LocalDateTime.parse(text, FORMAT);
        } catch (DateTimeParseException e) {
            throw new JsonSyntaxException("Invalid local date-time at " + path, e);
        }
    }
}
