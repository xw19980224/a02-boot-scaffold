package com.a02.boot.framework.common.utils;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;

/**
 * 格式化工具类
 * <p>
 * 提供常用的格式化功能，包括字节大小、时间戳、时长等
 *
 * @author MaxWell
 * @since 2026/3/14 17:11
 */
public class FormatUtils {
    private static final String[] DECIMAL_UNITS = {"B", "kB", "MB", "GB", "TB", "PB", "EB"};
    
    /**
     * 格式化字节大小
     * <p>
     * 每 1024 进一档（B、KB、MB、GB）。标称容量按 1000 进位时请用 {@link #formatDecimalBytes(long)}。
     *
     * @param bytes 字节数
     * @return 格式化后的字符串，如 "1.50 MB"
     */
    public static String formatBytes(long bytes) {
        if (bytes < 1024) return bytes + " B";
        if (bytes < 1024 * 1024) return String.format("%.2f KB", bytes / 1024.0);
        if (bytes < 1024 * 1024 * 1024) return String.format("%.2f MB", bytes / (1024.0 * 1024));
        return String.format("%.2f GB", bytes / (1024.0 * 1024 * 1024));
    }

    /**
     * 按十进制显示设备标称容量，每 1000 进一档，例如 1_000_000 字节显示为 1.00 MB。
     * 字节显示整数，较大单位四舍五入到两位小数，固定使用小数点。仅供展示。
     *
     * @param bytes 非负字节数
     * @return 十进制容量，单位从 B 到 EB
     * @throws IllegalArgumentException 字节数为负时
     */
    public static String formatDecimalBytes(long bytes) {
        if (bytes < 0) {
            throw new IllegalArgumentException("容量不能为负数");
        }
        if (bytes < 1000) return bytes + " B";

        int unit = 0;
        for (long whole = bytes; whole >= 1000; whole /= 1000) {
            unit++;
        }
        BigDecimal value = BigDecimal.valueOf(bytes, unit * 3).setScale(2, RoundingMode.HALF_UP);
        // 例如 999_995 B 舍入到 1000.00 kB，换成 1.00 MB。
        if (value.intValue() == 1000) {
            unit++;
            value = BigDecimal.ONE.setScale(2);
        }
        return value.toPlainString() + " " + DECIMAL_UNITS[unit];
    }

    /**
     * 格式化时间戳
     * <p>
     * 将毫秒时间戳转换为 "yyyy-MM-dd HH:mm:ss" 格式的字符串
     *
     * @param timestamp 毫秒时间戳
     * @return 格式化后的时间字符串，如 "2026-03-14 17:11:30"
     */
    public static String formatTime(long timestamp) {
        return LocalDateTime.ofInstant(
                java.time.Instant.ofEpochMilli(timestamp),
                java.time.ZoneId.systemDefault()
        ).format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss"));
    }

    /**
     * 格式化时长
     * <p>
     * 将毫秒数转换为 "X天X小时X分X秒" 格式的字符串
     *
     * @param millis 毫秒数
     * @return 格式化后的时长字符串，如 "1天2小时30分45秒"
     */
    public static String formatDuration(long millis) {
        long seconds = millis / 1000;
        long days = seconds / 86400;
        long hours = (seconds % 86400) / 3600;
        long minutes = (seconds % 3600) / 60;
        long secs = seconds % 60;
        return String.format("%d天%d小时%d分%d秒", days, hours, minutes, secs);
    }
}
