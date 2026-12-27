package com.divudi.core.data.lab;

/**
 * The state of one raw message that an analyzer or a middleware program sent.
 */
public enum AnalyzerMessageStatus {
    /** Saved, not finished yet (or the server stopped before it finished). */
    RECEIVED,
    /** Every result of the message was saved. */
    PROCESSED,
    /** Some results of the message were saved. */
    PARTIAL,
    /** No result was saved, or the server had a fault before the first save. */
    FAILED,
    /** The same message came before; the results were processed in the same way as before. */
    DUPLICATE
}
