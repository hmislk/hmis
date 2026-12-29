package com.divudi.service.lab;

import javax.ejb.ApplicationException;

/**
 * Carries a failure out of {@link AnalyzerResultReceivingService#runLocked}
 * and rolls back the transaction of that call. It is an application
 * exception, so the container does not wrap it. The caller unwraps it with
 * {@link #getOriginal()} and throws the original failure, so the text of the
 * failure stays as it was before the save ran in a transaction.
 */
@ApplicationException(rollback = true)
public class AnalyzerResultSaveException extends RuntimeException {

    private static final long serialVersionUID = 1L;

    private final RuntimeException original;

    public AnalyzerResultSaveException(RuntimeException original) {
        super(original);
        this.original = original;
    }

    public RuntimeException getOriginal() {
        return original;
    }
}
