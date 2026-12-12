package com.divudi.bean.dataAdmin;

import static org.junit.jupiter.api.Assertions.assertEquals;

import com.divudi.bean.RecordingFacesContext;
import com.divudi.bean.common.WebUserController;
import org.junit.jupiter.api.Test;

/**
 * Hardening, tracked under #26862. A session that is not a logged-in
 * administrator must run nothing in the patient merge actions.
 */
class PatientMergeGuardTest {

    @Test
    void mergeActionsRunNothingForNonAdmin() {
        RecordingFacesContext ctx = new RecordingFacesContext();
        ctx.install();
        try {
            PatientMergeController c = new PatientMergeController();
            c.webUserController = new WebUserController() {
                @Override
                public boolean isLoggedAdmin() {
                    return false;
                }
            };
            c.executeMerge();
            c.executeUnmerge();
            // pair arguments are null: reaching the merge body would throw.
            c.mergeDeterministicPair(null);
            c.mergeProbabilisticPair(null);
            assertEquals(4, ctx.messages.size());
            assertEquals("You are not allowed to do this. Log in as an administrator.", ctx.messages.get(0));
        } finally {
            ctx.uninstall();
        }
    }
}
