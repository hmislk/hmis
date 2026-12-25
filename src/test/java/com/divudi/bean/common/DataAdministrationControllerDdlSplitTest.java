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

    @Test
    void escapedQuoteDoesNotCloseTheLiteral() {
        String sql = "CREATE TABLE x (id bigint not null, note varchar(10) default 'it\\'s, ok', code int, PRIMARY KEY (id));";
        String out = controller.generateAlterStatements(sql);
        assertTrue(out.contains("ADD COLUMN note varchar(10) default 'it\\'s, ok';"), out);
        assertTrue(out.contains("ADD COLUMN code int;"), out);
        assertTrue(out.contains("ALTER TABLE x ADD PRIMARY KEY (id);"), out);
    }

    @Test
    void doubledQuoteStaysInsideTheLiteral() {
        String sql = "CREATE TABLE x (id bigint not null, note varchar(10) default 'it''s, ok', code int, PRIMARY KEY (id));";
        String out = controller.generateAlterStatements(sql);
        assertTrue(out.contains("ADD COLUMN note varchar(10) default 'it''s, ok';"), out);
        assertTrue(out.contains("ADD COLUMN code int;"), out);
    }

    @Test
    void partWithAppendedStatementsSplitsIntoSeparateStatements() {
        java.util.List<String> st = DataAdministrationController.splitPartIntoStatements(
                "CREATE TABLE a (id bigint)\nALTER TABLE a ADD COLUMN b int\nALTER TABLE a ADD CONSTRAINT fk FOREIGN KEY (b) REFERENCES c (id);\nINSERT INTO a(id) values (1)\n");
        assertEquals(4, st.size(), st.toString());
        assertEquals("CREATE TABLE a (id bigint)", st.get(0));
        assertEquals("ALTER TABLE a ADD COLUMN b int", st.get(1));
        assertEquals("ALTER TABLE a ADD CONSTRAINT fk FOREIGN KEY (b) REFERENCES c (id)", st.get(2));
        assertEquals("INSERT INTO a(id) values (1)", st.get(3));
    }

    @Test
    void lineCommentInsideCreateTableStaysOnItsOwnLine() {
        java.util.List<String> st = DataAdministrationController.splitPartIntoStatements(
                "CREATE TABLE x (\n id bigint -- identifier\n);\nINSERT INTO x(id) values (1);\n");
        assertEquals(2, st.size(), st.toString());
        assertEquals("CREATE TABLE x (\nid bigint -- identifier\n);", st.get(0));
        assertEquals("INSERT INTO x(id) values (1)", st.get(1));
    }

    @Test
    void lineCommentsAreDroppedFromGeneratedAlterStatements() {
        String sql = "CREATE TABLE x (\n id bigint not null, -- identifier\n code varchar(10), -- code, short\n"
                + " name varchar(10) -- last\n);";
        String out = controller.generateAlterStatements(sql);
        assertTrue(out.contains("ALTER TABLE x ADD COLUMN id bigint not null;"), out);
        assertTrue(out.contains("ALTER TABLE x ADD COLUMN code varchar(10);"), out);
        assertTrue(out.contains("ALTER TABLE x ADD COLUMN name varchar(10);"), out);
        assertTrue(!out.contains("--"), out);
    }

    @Test
    void whitespaceInsideQuotedDefaultIsKept() {
        String sql = "CREATE TABLE x (id bigint not null, note varchar(10) default 'a\tb\nc', code int);";
        String out = controller.generateAlterStatements(sql);
        assertTrue(out.contains("default 'a\tb\nc';"), out);
    }
}
