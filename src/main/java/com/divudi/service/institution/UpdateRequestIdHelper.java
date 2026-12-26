/*
 * Open Hospital Management Information System
 * Dr M H B Ariyaratne
 * buddhika.ari@gmail.com
 */
package com.divudi.service.institution;

import java.util.function.BooleanSupplier;
import java.util.function.Consumer;

/**
 * Reconciles path and payload IDs on institution, department, and site update requests (#26560).
 */
final class UpdateRequestIdHelper {

    private UpdateRequestIdHelper() {
    }

    static void applyAndValidate(Long pathId, Long bodyId, Consumer<Long> setId, BooleanSupplier isValid) {
        if (bodyId != null && !bodyId.equals(pathId)) {
            throw new IllegalArgumentException("Path id and payload id mismatch");
        }
        setId.accept(pathId);
        if (!isValid.getAsBoolean()) {
            throw new IllegalArgumentException("Valid update request is required");
        }
    }
}
