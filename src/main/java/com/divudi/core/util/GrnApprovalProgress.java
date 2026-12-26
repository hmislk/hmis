package com.divudi.core.util;

/**
 * How far a legacy GRN approval got (#23810). That approval is not one
 * transaction. Its claim on the GRN may be given back only while nothing was
 * written to item batches, stock or purchase order quantities.
 */
public class GrnApprovalProgress {

    private boolean stockWriteStarted;
    private int linesDone;

    /** Call just before the first write of a line, not after it. */
    public void stockWriteStarting() {
        stockWriteStarted = true;
    }

    public void lineDone() {
        linesDone++;
    }

    public boolean mayReleaseClaim() {
        return !stockWriteStarted;
    }

    public int getLinesDone() {
        return linesDone;
    }
}
