package com.tracker.config;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.ObjectMapper;

/**
 * Provides a shared, thread-safe Jackson {@link ObjectMapper}.
 */
public final class JsonMapper {

    private static final ObjectMapper INSTANCE = new ObjectMapper()
            .configure(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES, false)
            .configure(DeserializationFeature.ACCEPT_FLOAT_AS_INT, false);

    private JsonMapper() {
    }

    public static ObjectMapper getInstance() {
        return INSTANCE;
    }

    public static String toJson(Object value) {
        try {
            return INSTANCE.writeValueAsString(value);
        } catch (JsonProcessingException ex) {
            throw new IllegalStateException("Failed to serialize object to JSON", ex);
        }
    }

    public static <T> T fromJson(String json, Class<T> type) throws JsonProcessingException {
        return INSTANCE.readValue(json, type);
    }
}
