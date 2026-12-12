package com.divudi.bean.common;

import java.lang.reflect.Field;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Update Database must count only real failures (not "already exists") and
 * must not mark the schema current while one is left (issue #26861).
 * The JDBC call and the JSF and config side effects are replaced by recording
 * overrides; the counting and decision code is the real code.
 */
class DataAdministrationControllerUpdateDatabaseTest {

    private static final String DDL
            = "CREATE TABLE person (id bigint not null, name varchar(255), primary key (id));";

    private static class TestController extends DataAdministrationController {

        final List<String> executed = new ArrayList<>();
        final List<String> errors = new ArrayList<>();
        final List<String> successes = new ArrayList<>();
        final List<String> savedVersions = new ArrayList<>();
        int failureCode = 0; // 0 = no failure
        boolean failAlterOnly = true;

        @Override
        protected boolean requireAdmin() {
            return true;
        }

        @Override
        public String fetchWikiDdlVersion() {
            return "2.99.0";
        }

        @Override
        protected void executeDdlForDatabase(String databaseName, String sql) throws Exception {
            executed.add(sql);
            boolean isAlter = sql.toLowerCase().startsWith("alter table");
            if (failureCode != 0 && (isAlter || !failAlterOnly)) {
                throw new SQLException("simulated", "42000", failureCode);
            }
        }

        @Override
        protected void notifyError(String message) {
            errors.add(message);
        }

        @Override
        protected void notifySuccess(String message) {
            successes.add(message);
        }

        @Override
        protected void saveVersionAndMarkMigrationComplete(String version) {
            savedVersions.add(version);
        }
    }

    private static TestController controller() throws Exception {
        TestController c = new TestController();
        set(c, "allCreateStetements", DDL);
        set(c, "runOnMainDatabase", true);
        set(c, "runOnAuditDatabase", false);
        return c;
    }

    private static void set(Object o, String name, Object value) throws Exception {
        Field f = DataAdministrationController.class.getDeclaredField(name);
        f.setAccessible(true);
        f.set(o, value);
    }

    @Test
    void realAlterFailureKeepsSchemaPendingAndShowsCount() throws Exception {
        TestController c = controller();
        c.failureCode = 1054; // unknown column: a real failure
        c.createTablesAndFieldsForAllCreateStatements();

        assertTrue(c.executed.stream().anyMatch(s -> s.toLowerCase().startsWith("alter table")),
                "the test DDL must produce at least one ALTER");
        assertTrue(c.savedVersions.isEmpty(), "version must not be saved");
        assertTrue(c.successes.isEmpty(), "no success message");
        assertEquals(1, c.errors.size());
        long alters = c.executed.stream().filter(s -> s.toLowerCase().startsWith("alter table")).count();
        assertTrue(c.errors.get(0).startsWith(alters + " statements failed."), c.errors.get(0));
        assertTrue(c.errors.get(0).contains("not marked as up to date"));
    }

    @Test
    void onlyAlreadyExistsFailuresStillMarkSchemaCurrent() throws Exception {
        for (int code : new int[]{1060, 1050, 1061, 1068, 1022, 1826}) {
            TestController c = controller();
            c.failureCode = code;
            c.failAlterOnly = false; // CREATE TABLE fails too (table exists)
            c.createTablesAndFieldsForAllCreateStatements();

            assertTrue(c.errors.isEmpty(), "code " + code + " must not count: " + c.errors);
            assertEquals(1, c.savedVersions.size(), "code " + code);
            assertEquals("2.99.0", c.savedVersions.get(0));
            assertFalse(c.successes.isEmpty());
        }
    }

    @Test
    void alreadyExistsIsFoundInCauseChain() {
        assertTrue(DataAdministrationController.isAlreadyExistsError(
                new RuntimeException(new SQLException("x", "42S21", 1060))));
        assertFalse(DataAdministrationController.isAlreadyExistsError(new SQLException("x", "42S22", 1054)));
        assertFalse(DataAdministrationController.isAlreadyExistsError(new IllegalStateException("x")));
    }

    @Test
    void duplicateEntryCountsOnlyForInsertNotForAlter() throws Exception {
        assertFalse(DataAdministrationController.isAlreadyExistsError(new SQLException("dup", "23000", 1062)));
        assertTrue(DataAdministrationController.isAlreadyExistsError(new SQLException("dup", "23000", 1062), true));

        String ddl = "CREATE TABLE person (id bigint not null, primary key (id))\n"
                + "ALTER TABLE person ADD UNIQUE KEY UQ_P (id)\n";
        TestController c = new TestController() {
            @Override
            protected void executeDdlForDatabase(String databaseName, String sql) throws Exception {
                executed.add(sql);
                if (sql.contains("UQ_P")) {
                    throw new SQLException("dup entry", "23000", 1062);
                }
            }
        };
        set(c, "allCreateStetements", ddl);
        set(c, "runOnMainDatabase", true);
        set(c, "runOnAuditDatabase", false);
        c.createTablesAndFieldsForAllCreateStatements();
        assertTrue(c.savedVersions.isEmpty());
        assertEquals(1, c.errors.size());
        assertTrue(c.errors.get(0).startsWith("1 statements failed."), c.errors.get(0));
    }

    @Test
    void appendedStatementsRunOneByOneAndOnlyRealErrorsCount() throws Exception {
        String ddl = "CREATE TABLE person (id bigint not null, primary key (id))\n"
                + "ALTER TABLE person ADD COLUMN age int\n"
                + "ALTER TABLE person ADD CONSTRAINT FK_P FOREIGN KEY (id) REFERENCES other (id)\n"
                + "INSERT INTO person(id) values (1)\n"
                + "ALTER TABLE person ADD COLUMN bad int\n";
        TestController c = new TestController() {
            @Override
            protected void executeDdlForDatabase(String databaseName, String sql) throws Exception {
                executed.add(sql);
                if (sql.contains("FK_P")) {
                    throw new SQLException("dup fk", "HY000", 1826);
                }
                if (sql.startsWith("INSERT")) {
                    throw new SQLException("dup entry", "23000", 1062);
                }
                if (sql.contains("bad")) {
                    throw new SQLException("genuine", "42000", 1064);
                }
            }
        };
        set(c, "allCreateStetements", ddl);
        set(c, "runOnMainDatabase", true);
        set(c, "runOnAuditDatabase", false);
        c.createTablesAndFieldsForAllCreateStatements();

        assertTrue(c.executed.contains("CREATE TABLE person (id bigint not null, primary key (id))"), c.executed.toString());
        assertTrue(c.executed.contains("ALTER TABLE person ADD COLUMN age int"), c.executed.toString());
        assertTrue(c.executed.contains("INSERT INTO person(id) values (1)"), c.executed.toString());
        assertTrue(c.executed.contains("ALTER TABLE person ADD COLUMN bad int"), c.executed.toString());
        assertTrue(c.executed.stream().noneMatch(s -> s.contains("\n")), "no multi-statement text");
        assertTrue(c.savedVersions.isEmpty());
        assertEquals(1, c.errors.size());
        assertTrue(c.errors.get(0).startsWith("1 statements failed."), c.errors.get(0));
    }

    @Test
    void appendedStatementsWithOnlyAlreadyExistsErrorsMarkSchemaCurrent() throws Exception {
        String ddl = "CREATE TABLE person (id bigint not null, primary key (id))\n"
                + "ALTER TABLE person ADD CONSTRAINT FK_P FOREIGN KEY (id) REFERENCES other (id)\n"
                + "INSERT INTO person(id) values (1)\n";
        TestController c = new TestController() {
            @Override
            protected void executeDdlForDatabase(String databaseName, String sql) throws Exception {
                executed.add(sql);
                if (sql.startsWith("INSERT")) {
                    throw new SQLException("dup entry", "23000", 1062);
                }
                if (sql.contains("FK_P")) {
                    throw new SQLException("dup fk", "HY000", 1826);
                }
            }
        };
        set(c, "allCreateStetements", ddl);
        set(c, "runOnMainDatabase", true);
        set(c, "runOnAuditDatabase", false);
        c.createTablesAndFieldsForAllCreateStatements();
        assertTrue(c.errors.isEmpty(), c.errors.toString());
        assertEquals(1, c.savedVersions.size());
    }

    @Test
    void foreignKeyLinesAreSkippedNotExecutedNotCounted() throws Exception {
        String ddl = "CREATE TABLE person (id bigint not null, primary key (id))\n"
                + "ALTER TABLE person ADD COLUMN age int\n"
                + "ALTER TABLE person ADD CONSTRAINT FK_P FOREIGN KEY (id) REFERENCES other (id)\n"
                + "ALTER TABLE person ADD CONSTRAINT FK_Q FOREIGN KEY (age) REFERENCES other (id)\n"
                + "INSERT INTO person(id) values (1)\n";
        TestController c = controller();
        set(c, "allCreateStetements", ddl);
        c.failureCode = 1452; // would count as a real failure if a foreign key ran
        c.failAlterOnly = true;
        c.createTablesAndFieldsForAllCreateStatements();
        assertTrue(c.executed.stream().noneMatch(s -> s.contains("FOREIGN KEY")), c.executed.toString());
        assertTrue(c.executed.contains("INSERT INTO person(id) values (1)"));
        assertTrue(c.executed.contains("ALTER TABLE person ADD COLUMN age int"));
    }

    @Test
    void foreignKeySkipSummaryIsShownAndDoesNotBlockMarkingCurrent() throws Exception {
        String ddl = "CREATE TABLE person (id bigint not null, primary key (id))\n"
                + "ALTER TABLE person ADD CONSTRAINT FK_P FOREIGN KEY (id) REFERENCES other (id)\n"
                + "ALTER TABLE person ADD CONSTRAINT FK_Q FOREIGN KEY (id) REFERENCES other (id)\n";
        TestController c = controller();
        set(c, "allCreateStetements", ddl);
        c.createTablesAndFieldsForAllCreateStatements();
        assertTrue(c.errors.isEmpty(), c.errors.toString());
        assertEquals(1, c.savedVersions.size());
        assertTrue(c.getExecutionFeedback().contains("2 foreign key statements skipped"), c.getExecutionFeedback());
    }

    @Test
    void existingPrimaryKeyIsNotAddedAgain() throws Exception {
        String ddl = "CREATE TABLE bill (id bigint not null, primary key (id))";
        TestController c = new TestController() {
            @Override
            protected boolean tableHasPrimaryKey(String databaseName, String tableName) {
                return true;
            }

            @Override
            protected void executeDdlForDatabase(String databaseName, String sql) throws Exception {
                executed.add(sql);
                if (sql.toUpperCase().contains("ADD PRIMARY KEY")) {
                    throw new SQLException("Too many keys specified; max 64 keys allowed", "42000", 1069);
                }
            }
        };
        set(c, "allCreateStetements", ddl);
        set(c, "runOnMainDatabase", true);
        set(c, "runOnAuditDatabase", false);
        c.createTablesAndFieldsForAllCreateStatements();
        assertTrue(c.executed.stream().noneMatch(s -> s.toUpperCase().contains("ADD PRIMARY KEY")), c.executed.toString());
        assertTrue(c.errors.isEmpty(), c.errors.toString());
        assertEquals(1, c.savedVersions.size());
    }

    @Test
    void missingPrimaryKeyIsStillAddedAndFailureStillCounts() throws Exception {
        String ddl = "CREATE TABLE bill (id bigint not null, primary key (id))";
        TestController c = new TestController() {
            @Override
            protected boolean tableHasPrimaryKey(String databaseName, String tableName) {
                return false;
            }

            @Override
            protected void executeDdlForDatabase(String databaseName, String sql) throws Exception {
                executed.add(sql);
                if (sql.toUpperCase().contains("ADD PRIMARY KEY")) {
                    throw new SQLException("Too many keys specified; max 64 keys allowed", "42000", 1069);
                }
            }
        };
        set(c, "allCreateStetements", ddl);
        set(c, "runOnMainDatabase", true);
        set(c, "runOnAuditDatabase", false);
        c.createTablesAndFieldsForAllCreateStatements();
        assertTrue(c.executed.stream().anyMatch(s -> s.toUpperCase().contains("ADD PRIMARY KEY")), c.executed.toString());
        assertEquals(1, c.errors.size());
        assertTrue(c.savedVersions.isEmpty());
    }

    @Test
    void commentOnlyPreambleIsSkippedAndNotCountedAsFailure() throws Exception {
        TestController c = new TestController();
        c.failureCode = 1050; // the table already exists
        c.failAlterOnly = false;
        set(c, "allCreateStetements", "-- schema\nCREATE TABLE person (id bigint not null, primary key (id));");
        set(c, "runOnMainDatabase", true);
        set(c, "runOnAuditDatabase", false);
        c.createTablesAndFieldsForAllCreateStatements();

        assertTrue(c.executed.stream().noneMatch(s -> s.contains("-- schema")), c.executed.toString());
        assertTrue(c.errors.isEmpty(), c.errors.toString());
        assertEquals(1, c.savedVersions.size());
    }

    private static TestController withDdl(String ddl) throws Exception {
        TestController c = new TestController();
        set(c, "allCreateStetements", ddl);
        set(c, "runOnMainDatabase", true);
        set(c, "runOnAuditDatabase", false);
        return c;
    }

    @Test
    void sqlBeforeTheFirstCreateTableIsNotRunAndCountsAsOneFailure() throws Exception {
        TestController c = withDdl("ALTER TABLE person ADD COLUMN age int;");
        c.createTablesAndFieldsForAllCreateStatements();

        assertTrue(c.executed.isEmpty(), c.executed.toString());
        assertTrue(c.savedVersions.isEmpty());
        assertEquals(1, c.errors.size());
        assertTrue(c.errors.get(0).startsWith("1 statements failed."), c.errors.get(0));
        assertTrue(c.getExecutionFeedback().contains("Statements before the first CREATE TABLE were not run."));
    }

    @Test
    void sqlBeforeAValidCreateTableCountsAsOneFailureAndCreateStillRuns() throws Exception {
        TestController c = withDdl("ALTER TABLE person ADD COLUMN age int;\n"
                + "CREATE TABLE person (id bigint not null, primary key (id));");
        c.createTablesAndFieldsForAllCreateStatements();

        assertTrue(c.executed.stream().noneMatch(s -> s.contains("ADD COLUMN age")), c.executed.toString());
        assertTrue(c.executed.stream().anyMatch(s -> s.startsWith("CREATE TABLE person")), c.executed.toString());
        assertTrue(c.savedVersions.isEmpty());
        assertEquals(1, c.errors.size());
        assertTrue(c.errors.get(0).startsWith("1 statements failed."), c.errors.get(0));
    }

    @Test
    void commentOnlyHeaderBeforeCreateTableIsNotAFailure() throws Exception {
        TestController c = withDdl("-- header\n/* more */\nCREATE TABLE person (id bigint not null, primary key (id));");
        c.createTablesAndFieldsForAllCreateStatements();

        assertTrue(c.errors.isEmpty(), c.errors.toString());
        assertEquals(1, c.savedVersions.size());
    }

    @Test
    void mysqlConditionalCommentHeaderIsNotAFailure() throws Exception {
        TestController c = withDdl("/*!40101 SET NAMES utf8 */;\n# note\nCREATE TABLE person (id bigint not null, primary key (id));");
        c.createTablesAndFieldsForAllCreateStatements();

        assertTrue(c.errors.isEmpty(), c.errors.toString());
        assertEquals(1, c.savedVersions.size());
    }

    @Test
    void malformedCreateStillRunsItsAppendedStatementsAndCountsOnce() throws Exception {
        TestController c = withDdl("CREATE TABLE broken;\n"
                + "ALTER TABLE person ADD COLUMN age int\n"
                + "INSERT INTO person(id) values (1)\n");
        c.createTablesAndFieldsForAllCreateStatements();

        assertTrue(c.executed.contains("ALTER TABLE person ADD COLUMN age int"), c.executed.toString());
        assertTrue(c.executed.contains("INSERT INTO person(id) values (1)"), c.executed.toString());
        assertTrue(c.executed.stream().noneMatch(s -> s.startsWith("CREATE TABLE broken")), c.executed.toString());
        assertTrue(c.savedVersions.isEmpty());
        assertEquals(1, c.errors.size());
        assertTrue(c.errors.get(0).startsWith("1 statements failed."), c.errors.get(0));
    }

    @Test
    void unterminatedBlockCommentCountsOneFailureAndKeepsVersion() throws Exception {
        String ddl = "CREATE TABLE person (id bigint not null, primary key (id));\n"
                + "/* open comment\nCREATE TABLE other (id bigint not null, primary key (id));";
        TestController c = new TestController();
        set(c, "allCreateStetements", ddl);
        set(c, "runOnMainDatabase", true);
        set(c, "runOnAuditDatabase", false);
        c.createTablesAndFieldsForAllCreateStatements();

        assertTrue(c.executed.stream().anyMatch(s -> s.startsWith("CREATE TABLE person")));
        assertTrue(c.executed.stream().noneMatch(s -> s.contains("other")), "text after the comment is not run");
        assertTrue(c.savedVersions.isEmpty(), "version must not be saved");
        assertEquals(1, c.errors.size());
        assertTrue(c.errors.get(0).startsWith("1 statements failed."), c.errors.get(0));
    }

    @Test
    void createTableFollowedByOnlyACommentCountsOneFailure() throws Exception {
        TestController c = new TestController();
        set(c, "allCreateStetements", "CREATE TABLE /* pending */");
        set(c, "runOnMainDatabase", true);
        set(c, "runOnAuditDatabase", false);
        c.createTablesAndFieldsForAllCreateStatements();

        assertTrue(c.executed.isEmpty());
        assertTrue(c.savedVersions.isEmpty());
        assertEquals(1, c.errors.size());
        assertTrue(c.errors.get(0).startsWith("1 statements failed."), c.errors.get(0));
    }

    @Test
    void closedCommentsStillMarkSchemaCurrent() throws Exception {
        TestController c = new TestController();
        set(c, "allCreateStetements", "/* head */ -- note\n" + DDL + "\n/* tail */");
        set(c, "runOnMainDatabase", true);
        set(c, "runOnAuditDatabase", false);
        c.createTablesAndFieldsForAllCreateStatements();

        assertTrue(c.errors.isEmpty(), c.errors.toString());
        assertEquals(1, c.savedVersions.size());
    }
}
