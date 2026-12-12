package com.divudi.bean.common;

import java.util.List;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Comments before or between CREATE TABLE statements must be ignored in the
 * same way by Update Database, the table picker and the single-table load
 * (issue #26872).
 */
class DataAdministrationControllerDdlCommentTest {

    private static final String TABLE = "CREATE TABLE person (id bigint not null, PRIMARY KEY (id));";

    @Test
    void dashDashPreambleIsDropped() {
        List<String> parts = DataAdministrationController.splitCreateTableParts("-- header\n-- more\n" + TABLE);
        assertEquals(1, parts.size(), parts.toString());
        assertEquals("person", DataAdministrationController.extractTableName(parts.get(0)));
    }

    @Test
    void blockAndMysqldumpHeadersAreDropped() {
        String ddl = "/* header\n spanning lines */\n/*!40101 SET NAMES utf8 */;\n" + TABLE;
        List<String> parts = DataAdministrationController.splitCreateTableParts(ddl);
        assertEquals(1, parts.size(), parts.toString());
        assertEquals("person", DataAdministrationController.extractTableName(parts.get(0)));
    }

    @Test
    void hashCommentIsDropped() {
        List<String> parts = DataAdministrationController.splitCreateTableParts("# note\n" + TABLE);
        assertEquals(1, parts.size(), parts.toString());
    }

    @Test
    void commentContainingCreateTableWordsDoesNotSplit() {
        String ddl = "-- This file has CREATE TABLE statements\n" + TABLE;
        List<String> parts = DataAdministrationController.splitCreateTableParts(ddl);
        assertEquals(1, parts.size(), parts.toString());
        assertEquals("person", DataAdministrationController.extractTableName(parts.get(0)));
    }

    @Test
    void commentOnlyTextGivesNoParts() {
        assertTrue(DataAdministrationController.splitCreateTableParts("-- a\n# b\n/* c */\n").isEmpty());
        assertTrue(DataAdministrationController.splitCreateTableParts("-- CREATE TABLE x\n").isEmpty());
    }

    @Test
    void commentsBetweenTablesAreDropped() {
        String ddl = TABLE + "\n/* between */\n-- next\nCREATE TABLE room (id bigint);\n# end\n";
        List<String> parts = DataAdministrationController.splitCreateTableParts(ddl);
        assertEquals(2, parts.size(), parts.toString());
        assertEquals("room", DataAdministrationController.extractTableName(parts.get(1)));
    }

    @Test
    void commentMarkersInsideQuotesStay() {
        String sql = "CREATE TABLE t (id bigint, note varchar(20) default '-- x # y /* z */', `a#b` int);";
        assertEquals(sql, DataAdministrationController.stripSqlComments(sql));
    }

    @Test
    void backslashIsNotAnEscapeInsideBackticks() {
        String sql = "CREATE TABLE t (`a\\` int); -- tail";
        assertEquals("CREATE TABLE t (`a\\` int); ", DataAdministrationController.stripSqlComments(sql));
    }

    @Test
    void extractTableNameIsSafeOnBadInput() {
        assertNull(DataAdministrationController.extractTableName("CREATE TABLE"));
        assertNull(DataAdministrationController.extractTableName("CREATE TABLE   "));
        assertNull(DataAdministrationController.extractTableName("CREATE TABLE x"));
        assertNull(DataAdministrationController.extractTableName("not a statement"));
        assertNull(DataAdministrationController.extractTableName(null));
        assertEquals("x", DataAdministrationController.extractTableName("CREATE TABLE IF NOT EXISTS `x` (id int)"));
    }

    @Test
    void tablePickerListsOnlyTheRealTable() {
        DataAdministrationController c = new DataAdministrationController();
        c.setWikiFetchedDdlForTest("/*!40101 SET NAMES utf8 */;\n# note\n-- This file has CREATE TABLE statements\n" + TABLE);
        assertEquals(List.of("person"), c.getWikiTableNames());
    }

    @Test
    void quotedLiteralKeepsLineBreaksAndSpaces() {
        List<String> st = DataAdministrationController.splitPartIntoStatements(
                "CREATE TABLE a (id bigint, note varchar(30) default 'one\n\n   two')\nALTER TABLE a ADD COLUMN c int");
        assertEquals(2, st.size(), st.toString());
        assertEquals("CREATE TABLE a (id bigint, note varchar(30) default 'one\n\n   two')", st.get(0));
    }

    @Test
    void generateAlterOnTextWithoutTableDoesNotThrow() {
        DataAdministrationController c = new DataAdministrationController();
        String out = c.generateAlterStatements("-- just a comment");
        assertTrue(out.startsWith("--"), out);
    }

    @Test
    void unterminatedBlockCommentIsDetectedAndDoesNotThrow() {
        String ddl = TABLE + "\n/* open\n" + TABLE;
        assertTrue(DataAdministrationController.hasUnterminatedBlockComment(ddl));
        assertEquals(1, DataAdministrationController.splitCreateTableParts(ddl).size());
        assertFalse(DataAdministrationController.hasUnterminatedBlockComment("/* a */ " + TABLE));
        assertFalse(DataAdministrationController.hasUnterminatedBlockComment("select '/* x'"));
    }

    @Test
    void emptySectionAfterCreateTableIsKept() {
        List<String> parts = DataAdministrationController.splitCreateTableParts("CREATE TABLE /* pending */");
        assertEquals(1, parts.size());
        assertNull(DataAdministrationController.extractTableName(parts.get(0)));
        assertEquals(2, DataAdministrationController.splitCreateTableParts("CREATE TABLE -- x\n" + TABLE).size());
        assertTrue(DataAdministrationController.splitCreateTableParts("/* CREATE TABLE */ -- c").isEmpty());
    }
}
