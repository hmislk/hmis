package com.divudi.bean.common;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Generated ALTER statements must split a CREATE TABLE body only at top-level
 * commas, so a composite key stays whole (issue #26861).
 */
class DataAdministrationControllerDdlSplitTest {

    private final DataAdministrationController controller = new DataAdministrationController();

    @Test
    void compositePrimaryKeyStaysOneConstraint() {
        String sql = "CREATE TABLE x (MaintenanceWindow_ID bigint not null, departments_ID bigint not null, "
                + "PRIMARY KEY (MaintenanceWindow_ID, departments_ID));";
        String out = controller.generateAlterStatements(sql);
        assertTrue(out.contains("ALTER TABLE x ADD PRIMARY KEY (MaintenanceWindow_ID, departments_ID);"), out);
        assertEquals(1, out.split("ADD PRIMARY KEY", -1).length - 1);
    }

    @Test
    void decimalColumnStaysOneColumn() {
        String sql = "CREATE TABLE x (id bigint not null, amount DECIMAL(10,2), name varchar(10) default 'a,b', PRIMARY KEY (id));";
        String out = controller.generateAlterStatements(sql);
        assertTrue(out.contains("ALTER TABLE x ADD COLUMN amount DECIMAL(10,2);"), out);
        assertTrue(out.contains("ADD COLUMN name varchar(10) default 'a,b';"), out);
        assertTrue(out.contains("ALTER TABLE x ADD PRIMARY KEY (id);"), out);
    }
}
