package com.example.netboard.service;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;

import java.util.List;

/**
 * Converts the {@code tasks.tags} JSON-array text into a list and back. Invalid or stale data
 * degrades to an empty list instead of breaking the task endpoint.
 */
public final class TagsCodec {

    private static final ObjectMapper MAPPER = new ObjectMapper();
    private static final TypeReference<List<String>> TYPE = new TypeReference<>() {
    };

    private TagsCodec() {
    }

    public static List<String> parse(String json) {
        if (json == null || json.isBlank()) {
            return List.of();
        }
        try {
            List<String> tags = MAPPER.readValue(json, TYPE);
            return tags == null ? List.of() : List.copyOf(tags);
        } catch (Exception e) {
            return List.of();
        }
    }

    public static String format(List<String> tags) {
        if (tags == null || tags.isEmpty()) {
            return null;
        }
        try {
            return MAPPER.writeValueAsString(tags);
        } catch (Exception e) {
            return null;
        }
    }
}