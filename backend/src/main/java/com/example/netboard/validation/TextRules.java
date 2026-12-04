package com.example.netboard.validation;

import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Central text rules shared by Bean Validation DTOs and the PATCH request parser.
 */
public final class TextRules {

    private TextRules() {
    }

    public static String normalizeOptional(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.strip();
        return trimmed.isEmpty() ? null : trimmed;
    }

    public static String requireText(String field, String value, int min, int max, Map<String, String> errors) {
        String normalized = value == null ? null : value.strip();
        int length = normalized == null ? 0 : normalized.codePointCount(0, normalized.length());
        if (normalized == null || length < min || length > max) {
            errors.put(field, field + " 长度必须为 " + min + " 到 " + max + " 个字符");
            return normalized;
        }
        return normalized;
    }

    public static void validateOptionalText(String field, String value, int max, Map<String, String> errors) {
        if (value == null) {
            return;
        }
        int length = value.codePointCount(0, value.length());
        if (length > max) {
            errors.put(field, field + " 长度不能超过 " + max + " 个字符");
        }
    }

    public static void validateDueDate(LocalDate dueDate, Map<String, String> errors) {
        if (dueDate == null) {
            return;
        }
        // Guard against absurd dates caused by client typos; MySQL DATE supports wider ranges.
        if (dueDate.getYear() < 1900 || dueDate.getYear() > 2200) {
            errors.put("dueDate", "截止日期年份必须在 1900 到 2200 之间");
        }
    }

    public static Map<String, String> newErrors() {
        return new LinkedHashMap<>();
    }
}