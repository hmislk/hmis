package com.divudi.bean.dataAdmin;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.divudi.bean.PagePrivilegeStubs;
import com.divudi.bean.RecordingFacesContext;
import java.util.Set;
import org.junit.jupiter.api.Test;

/**
 * Hardening, tracked under #26862. The merge actions need Admin or MergePatients.
 */
class PatientMergeGuardTest {

    private static final String REFUSAL = "You are not allowed to do this. Log in as an administrator.";

    private static PatientMergeController with(Set<String> held) {
        PatientMergeController c = new PatientMergeController();
        c.webUserController = PagePrivilegeStubs.loggedInWith(held);
        return c;
    }

    @Test
    void mergeActionsRunNothingWithoutThePagePrivilege() {
        RecordingFacesContext ctx = new RecordingFacesContext();
        ctx.install();
        try {
            PatientMergeController c = with(Set.of("AdminInactivePatients"));
            c.executeMerge();
            c.executeUnmerge();
            // pair arguments are null: reaching the merge body would throw.
            c.mergeDeterministicPair(null);
            c.mergeProbabilisticPair(null);
            assertEquals(4, ctx.messages.size());
            for (String m : ctx.messages) {
                assertEquals(REFUSAL, m);
            }
        } finally {
            ctx.uninstall();
        }
    }

    @Test
    void pagePrivilegeAndAdminPassTheGuard() {
        RecordingFacesContext ctx = new RecordingFacesContext();
        ctx.install();
        try {
            assertTrue(with(Set.of("MergePatients")).requireAdmin());
            assertTrue(with(Set.of("Admin")).requireAdmin());
            assertFalse(with(Set.of()).requireAdmin());
            assertEquals(1, ctx.messages.size());
        } finally {
            ctx.uninstall();
        }
    }
}
