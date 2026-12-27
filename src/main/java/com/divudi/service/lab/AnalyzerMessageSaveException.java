package com.divudi.service.lab;

import javax.ejb.ApplicationException;

/**
 * A failure of the save of a message row. It has the class names of the
 * failure and no text from it: the text of a database error can hold a part of
 * the message. It is an application exception, so the container does not write
 * it to the server log as a system error, and the transaction is rolled back.
 */
@ApplicationException(rollback = true)
public class AnalyzerMessageSaveException extends RuntimeException {

    private final boolean bodyDataError;

    public AnalyzerMessageSaveException(String step, Throwable cause) {
        super("Analyzer message " + step + " failed: " + cause.getClass().getName());
        this.bodyDataError = AnalyzerMessageRecorder.isBodyDataError(cause);
    }

    /** True when the cause was about the data of the body (it can be tried again without the body). */
    public boolean isBodyDataError() {
        return bodyDataError;
    }
}
