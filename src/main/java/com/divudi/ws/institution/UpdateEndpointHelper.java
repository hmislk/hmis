/*
 * Open Hospital Management Information System
 * Dr M H B Ariyaratne
 * buddhika.ari@gmail.com
 */
package com.divudi.ws.institution;

import javax.ws.rs.core.Response;
import java.util.function.BiFunction;
import java.util.function.Consumer;

/**
 * Shared path/payload ID reconciliation and exception-to-status mapping for update endpoints (#26560).
 */
final class UpdateEndpointHelper {

    private UpdateEndpointHelper() {
    }

    static String validateAndBindPathId(Long pathId, Long bodyId, Consumer<Long> setId) {
        if (bodyId != null && !bodyId.equals(pathId)) {
            return "Path id and payload id mismatch";
        }
        setId.accept(pathId);
        return null;
    }

    /**
     * Returns an error text when an optional bill-number code is present but blank, else null (#26747).
     */
    static String validateOptionalCode(String value, String fieldName) {
        if (value != null && value.trim().isEmpty()) {
            return fieldName + " cannot be empty";
        }
        return null;
    }

    static Response handleUpdateException(
            Exception e,
            BiFunction<String, Integer, Response> errorBuilder,
            boolean includeNotSite) {
        String msg = e.getMessage();
        if (e instanceof IllegalArgumentException) {
            return errorBuilder.apply(msg != null ? msg : "Invalid update request", 400);
        }
        if (msg != null && (msg.contains("not found") || (includeNotSite && msg.contains("not a site")))) {
            return errorBuilder.apply(msg, 404);
        }
        return errorBuilder.apply("An error occurred: " + (msg != null ? msg : "Unknown error"), 500);
    }
}
