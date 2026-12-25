package com.divudi.bean.common;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.divudi.bean.RecordingFacesContext;
import com.divudi.core.entity.ConfigOption;
import com.divudi.core.entity.WebUser;
import java.util.Set;
import org.junit.jupiter.api.Test;

/**
 * Hardening, tracked under #26862. A session without the Admin privilege (or
 * SuperAdmin for migrations) must run nothing in the config, migration and
 * data-fix actions. The facade fields stay null, so any call that got past the
 * check would throw.
 */
class ConfigMigrationDataFixGuardTest {

    private static final String REFUSAL = "You are not allowed to do this. Log in as an administrator.";

    private static SessionController session(boolean isLoggedIn, boolean hasUser, boolean userHasId) {
        return new SessionController() {
            @Override
            public boolean isLogged() {
                return isLoggedIn;
            }

            @Override
            public WebUser getLoggedUser() {
                if (!hasUser) {
                    return null;
                }
                WebUser u = new WebUser();
                if (userHasId) {
                    u.setId(1L);
                }
                return u;
            }
        };
    }

    private static WebUserController privileges(Set<String> held) {
        return new WebUserController() {
            @Override
            public boolean hasPrivilege(String privilege) {
                return held.contains(privilege);
            }
        };
    }

    private static ConfigOptionController configController(boolean logged, boolean withUser, boolean hasId, Set<String> held) {
        ConfigOptionController c = new ConfigOptionController();
        c.sessionController = session(logged, withUser, hasId);
        c.webUserController = privileges(held);
        return c;
    }

    @Test
    void configRequireAdminMatrix() {
        RecordingFacesContext ctx = new RecordingFacesContext();
        ctx.install();
        try {
            assertFalse(configController(false, true, true, Set.of("Admin")).requireAdmin());
            assertFalse(configController(true, false, true, Set.of("Admin")).requireAdmin());
            assertFalse(configController(true, true, false, Set.of("Admin")).requireAdmin());
            assertFalse(configController(true, true, true, Set.of("AdminManagingUsers")).requireAdmin());
            assertEquals(4, ctx.messages.size());
            assertEquals(REFUSAL, ctx.messages.get(0));
            assertTrue(configController(true, true, true, Set.of("Admin")).requireAdmin());
            assertEquals(4, ctx.messages.size());
        } finally {
            ctx.uninstall();
        }
    }

    @Test
    void configWritesRunNothingForNonAdmin() {
        RecordingFacesContext ctx = new RecordingFacesContext();
        ctx.install();
        try {
            ConfigOptionController c = configController(true, true, true, Set.of());
            c.saveOption(new ConfigOption());
            c.saveNewOption(null);
            c.deleteOption(new ConfigOption());
            c.bulkDeleteSelectedOptions();
            assertNull(c.importOptionsFromCsv());
            assertNull(c.importAndReplaceOptionsFromCsv());
            assertNull(c.importMissingOnlyOptionsFromCsv());
            c.importOptionsFromFile(null);
            c.handleFileUpload(null);
            c.saveDepartmentOption();
            c.retireDuplicateGroup(null);
            c.setPreventPasswordReuse(true);
            assertEquals(12, ctx.messages.size());
            for (String m : ctx.messages) {
                assertEquals(REFUSAL, m);
            }
        } finally {
            ctx.uninstall();
        }
    }

    private static DatabaseMigrationController migrationController(Set<String> held) {
        DatabaseMigrationController c = new DatabaseMigrationController();
        c.sessionController = session(true, true, true);
        c.webUserController = privileges(held);
        return c;
    }

    @Test
    void migrationActionsRunNothingForNonSuperAdmin() {
        RecordingFacesContext ctx = new RecordingFacesContext();
        ctx.install();
        try {
            // Admin alone is not enough: the migration page asks for SuperAdmin.
            DatabaseMigrationController c = migrationController(Set.of("Admin"));
            c.reExecuteMigration("1");
            c.executeSingleMigration("1");
            c.executeAllFailedMigrations();
            c.reExecuteAllMigrations();
            c.executeAllPendingMigrations();
            c.rollbackMigration("1");
            assertEquals(6, ctx.messages.size());
            for (String m : ctx.messages) {
                assertEquals(REFUSAL, m);
            }
            assertTrue(migrationController(Set.of("SuperAdmin")).requireSuperAdmin());
            assertEquals(6, ctx.messages.size());
        } finally {
            ctx.uninstall();
        }
    }

    @Test
    void billDataFixActionsRunNothingForNonAdmin() {
        RecordingFacesContext ctx = new RecordingFacesContext();
        ctx.install();
        try {
            BillController b = new BillController();
            b.sessionController = session(true, true, true);
            b.webUserController = privileges(Set.of());
            b.addMissingRefundStatusForCcRefunds();
            b.addMissingValuesForCcCancellationBillItems();
            OpdBatchBillCancellationController o = new OpdBatchBillCancellationController();
            o.sessionController = session(true, true, true);
            o.webUserController = privileges(Set.of());
            o.addMissingRefundStatusForCcRefunds();
            o.addMissingValuesForCcCancellationBillItems();
            assertEquals(4, ctx.messages.size());
            assertEquals(REFUSAL, ctx.messages.get(3));
            b.webUserController = privileges(Set.of("Admin"));
            assertTrue(b.requireAdmin());
        } finally {
            ctx.uninstall();
        }
    }

    @Test
    void encounterDischargeAndMembershipRetireRunNothingForNonAdmin() {
        RecordingFacesContext ctx = new RecordingFacesContext();
        ctx.install();
        try {
            DataAdministrationController d = new DataAdministrationController();
            d.sessionController = session(true, true, true);
            d.webUserController = privileges(Set.of());
            d.dischargeOldDuplicateEncounters();
            d.dischargeStaleEncounters();
            d.retireAllMembershipData();
            assertEquals(3, ctx.messages.size());
            assertEquals(REFUSAL, ctx.messages.get(0));
        } finally {
            ctx.uninstall();
        }
    }
}
