package com.example.aispringboot.common;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;

/**
 * 统一的时间格式化工具。
 * 接口返回给前端的时间统一用 "yyyy-MM-dd HH:mm:ss"、"yyyy-MM-dd"，
 * 这样表格里直接展示就很好看，不依赖 Jackson 的全局日期配置。
 */
public final class TimeFormatter {

    private static final DateTimeFormatter DATE_TIME = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");
    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("yyyy-MM-dd");

    private TimeFormatter() {
    }

    public static String format(LocalDateTime value) {
        return value == null ? null : DATE_TIME.format(value);
    }

    public static String format(LocalDate value) {
        return value == null ? null : DATE.format(value);
    }
}
