/*
 * Author
 * Dr. M H B Ariyaratne, MO(Health Information), email : buddhika.ari@gmail.com
 */
package com.divudi.core.facade;

import com.divudi.core.data.dataStructure.ItemQuantityAndValues;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Date;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.logging.Level;
import java.util.logging.Logger;
import java.util.stream.Collectors;
import javax.persistence.CacheRetrieveMode;
import javax.persistence.CacheStoreMode;
import javax.persistence.EntityManager;
import javax.persistence.LockModeType;
import javax.persistence.NoResultException;
import javax.persistence.NonUniqueResultException;
import javax.persistence.Query;
import javax.persistence.TemporalType;
import javax.persistence.TypedQuery;
import javax.persistence.criteria.ParameterExpression;
import javax.persistence.criteria.Predicate;
import org.eclipse.persistence.config.QueryHints;
import org.eclipse.persistence.descriptors.ClassDescriptor;
import org.eclipse.persistence.jpa.JpaHelper;

/**
 *
 * @author Dr. M H B Ariyaratne <buddhika.ari at gmail.com>
 * @param <T>
 */
public abstract class AbstractFacade<T> {

    private static final Logger logger = Logger.getLogger(AbstractFacade.class.getName());

    private Class<T> entityClass;

    /**
     * Logs a query failure that a helper below catches and turns into an
     * empty list, null or zero. Without this, a schema mismatch (for example
     * an entity field whose column is missing from the database) looks to
     * the caller exactly like "no rows" and leaves nothing in the server log
     * (issue #25075: every login showed "Invalid User" with an empty log).
     * The helpers still return their usual default; only the logging is new.
     * A {@link NoResultException} from getSingleResult is an expected
     * "nothing found" and is not logged.
     * <p>
     * The exception itself is deliberately NOT passed to the logger: an
     * EclipseLink DatabaseException message carries the SQL call with its
     * {@code bind => [...]} parameter values and the {@code Query:} text,
     * which can hold patient data, usernames or password hashes. Only the
     * sanitized cause chain from {@link #sanitizedCauseChain(Throwable)} is
     * logged.
     */
    private void logSwallowedQueryFailure(String method, String jpql, Exception e) {
        if (e instanceof NoResultException) {
            return;
        }
        String entityName = entityClass == null ? "?" : entityClass.getSimpleName();
        logger.log(Level.SEVERE, "AbstractFacade." + method + " (" + entityName
                + ") query failed; returning an empty/default result. JPQL: " + sanitizedJpql(jpql)
                + " | Cause: " + sanitizedCauseChain(e));
    }

    /**
     * Some callers build JPQL with typed search text inside quoted literals,
     * so every quoted literal is replaced with '[redacted]'. Typed text may
     * hold an unescaped apostrophe ({@code '%O'Brien%'}), so a quote only
     * closes a literal when a JPQL boundary (whitespace, ')', ',', a
     * comparison operator, '|' or the end) follows it. If a stray quote is
     * still left after that, everything from the first quote to the end is
     * redacted. Whitespace is collapsed to keep the log entry on one line,
     * and the result is capped at MAX_MESSAGE_LENGTH.
     * <p>
     * The JPQL is cut to MAX_INPUT_LENGTH before any regex runs (a literal cut
     * in half is caught by the redact-to-end fallback), and any Throwable,
     * such as a StackOverflowError, gives a fixed "[unloggable: ...]" text,
     * because this runs inside the facade's catch block and must never throw.
     * Package-private for unit testing.
     */
    static String sanitizedJpql(String jpql) {
        if (jpql == null) {
            return null;
        }
        try {
            boolean truncated = jpql.length() > MAX_INPUT_LENGTH;
            String input = truncated ? jpql.substring(0, MAX_INPUT_LENGTH) : jpql;
            String s = JPQL_LITERAL_PATTERN.matcher(input).replaceAll("'[redacted]'");
            if (s.replace("'[redacted]'", "").indexOf('\'') >= 0) {
                s = input.substring(0, input.indexOf('\'')) + "'[redacted]";
            }
            s = WHITESPACE_PATTERN.matcher(s).replaceAll(" ").trim();
            if (truncated) {
                s = s + TRUNCATED_MARKER;
            }
            return s.length() > MAX_MESSAGE_LENGTH ? s.substring(0, MAX_MESSAGE_LENGTH) + "..." : s;
        } catch (Throwable t) {
            return unloggable(t);
        }
    }

    /**
     * The fixed text logged in place of a value the sanitizer could not
     * process. It names only the exception class, never the input.
     */
    static String unloggable(Throwable t) {
        return "[unloggable: " + (t == null ? "?" : t.getClass().getName()) + "]";
    }

    private static final int MAX_CAUSE_DEPTH = 10;
    private static final int MAX_MESSAGE_LENGTH = 1000;
    /**
     * Input longer than this is cut before any regex runs, so the patterns
     * never see more than a few thousand characters.
     */
    static final int MAX_INPUT_LENGTH = 4000;
    static final String TRUNCATED_MARKER = "\u2026[truncated]";
    private static final java.util.regex.Pattern WHITESPACE_PATTERN
            = java.util.regex.Pattern.compile("\\s+");
    /**
     * The bind, Call and Query patterns run over the whole message with
     * DOTALL, so a value that spans several lines is removed too. A bind
     * segment runs to the last closing bracket in the message (a value may
     * itself contain ']'), or to the end of the message when there is none.
     * Call and Query text runs to the next bind/Call/Query marker or to the
     * end of the message.
     */
    private static final java.util.regex.Pattern BIND_PATTERN
            = java.util.regex.Pattern.compile("bind\\s*=>(?:\\s*\\[.*\\]|.*)",
                    java.util.regex.Pattern.DOTALL);
    private static final java.util.regex.Pattern CALL_PATTERN
            = java.util.regex.Pattern.compile("(^|\\s)Call:.*?(?=\\s*bind\\s*=>|\\sQuery:|\\z)",
                    java.util.regex.Pattern.DOTALL);
    private static final java.util.regex.Pattern QUERY_PATTERN
            = java.util.regex.Pattern.compile("(^|\\s)Query:.*?(?=\\s*bind\\s*=>|\\sCall:|\\z)",
                    java.util.regex.Pattern.DOTALL);
    /**
     * Quoted MySQL values such as {@code Duplicate entry 'x'} are also
     * matched over the whole message, so a value that contains a line break
     * is removed in full. MySQL does not escape a quote inside the value
     * (e.g. {@code 'O'Brien'}), so the value runs to the quote before the
     * following " for key" / " for column" text; without that text it ends at
     * the next quote, or at the end of the message when the value is not
     * closed (for example when the message was cut at MAX_INPUT_LENGTH).
     */
    private static final java.util.regex.Pattern QUOTED_VALUE_PATTERN
            = java.util.regex.Pattern.compile(
                    "(Duplicate entry |value: ?)'(?:.*?'(?= for (?:key|column)\\b)|[^']*+(?:'|\\z))",
                    java.util.regex.Pattern.DOTALL);
    /**
     * A JPQL literal: a quote, then runs of non-quote characters and quotes
     * that are not followed by a JPQL boundary, then a quote that is. The
     * runs are possessive and the loop repeats once per inner quote, not per
     * character, so a long literal cannot overflow the regex stack.
     */
    private static final java.util.regex.Pattern JPQL_LITERAL_PATTERN
            = java.util.regex.Pattern.compile(
                    "'[^']*+(?:'(?![\\s),=<>!|]|$)[^']*+)*+'(?=[\\s),=<>!|]|$)");

    /**
     * Describes a throwable and its causes as "Class: message" items joined
     * by " <- ", with bound values removed (see {@link #redactBoundValues}).
     * Package-private for unit testing.
     */
    static String sanitizedCauseChain(Throwable t) {
        try {
            return describeCauseChain(t);
        } catch (Throwable e) {
            return unloggable(e);
        }
    }

    private static String describeCauseChain(Throwable t) {
        StringBuilder sb = new StringBuilder();
        Set<Throwable> seen = java.util.Collections.newSetFromMap(new java.util.IdentityHashMap<>());
        Throwable current = t;
        int depth = 0;
        while (current != null && depth < MAX_CAUSE_DEPTH && seen.add(current)) {
            if (depth > 0) {
                sb.append(" <- ");
            }
            sb.append(current.getClass().getName());
            String message = redactBoundValues(current.getMessage());
            if (message != null && !message.isEmpty()) {
                sb.append(": ").append(message);
            }
            current = current.getCause();
            depth++;
        }
        return sb.toString();
    }

    /**
     * Removes parameter values from an exception message. Across the whole
     * message (values may span lines) it replaces an EclipseLink
     * {@code bind => [...]} segment with {@code bind => [redacted]} and the
     * {@code Call:} and {@code Query:} text with {@code [redacted]}, and
     * quoted MySQL values such as {@code Duplicate entry 'x'} with
     * {@code '[redacted]'}. Only then is the message split into lines, which
     * are joined with " / " so the log entry stays on one line.
     * <p>
     * The message is cut to MAX_INPUT_LENGTH before any regex runs (an
     * unclosed bind, Call, Query or quoted value is redacted to the end), and
     * any Throwable gives a fixed "[unloggable: ...]" text instead.
     * Package-private for unit testing.
     */
    static String redactBoundValues(String message) {
        if (message == null) {
            return null;
        }
        try {
            return redactBoundValuesUnguarded(message);
        } catch (Throwable t) {
            return unloggable(t);
        }
    }

    private static String redactBoundValuesUnguarded(String message) {
        boolean truncated = message.length() > MAX_INPUT_LENGTH;
        if (truncated) {
            message = message.substring(0, MAX_INPUT_LENGTH);
        }
        String redacted = BIND_PATTERN.matcher(message).replaceAll("bind => [redacted]");
        redacted = CALL_PATTERN.matcher(redacted).replaceAll("$1Call: [redacted]");
        redacted = QUERY_PATTERN.matcher(redacted).replaceAll("$1Query: [redacted]");
        redacted = QUOTED_VALUE_PATTERN.matcher(redacted).replaceAll("$1'[redacted]'");
        StringBuilder sb = new StringBuilder();
        for (String line : redacted.split("\\r?\\n")) {
            String cleaned = line.trim();
            if (cleaned.isEmpty()) {
                continue;
            }
            if (sb.length() > 0) {
                sb.append(" / ");
            }
            sb.append(cleaned);
        }
        String result = sb.toString();
        if (truncated) {
            result = result + TRUNCATED_MARKER;
        }
        if (result.length() > MAX_MESSAGE_LENGTH) {
            result = result.substring(0, MAX_MESSAGE_LENGTH) + "...";
        }
        return result;
    }

    /**
     * Executes native SQL query.
     *
     * WARNING: This method does not provide SQL injection protection.
     * Use executeNativeSql(String sql, List<Object> parameters) for dynamic queries.
     * This method should ONLY be used for:
     * - Static SQL from trusted sources (migration files, hardcoded statements)
     * - Admin operations with proper access control and input validation
     *
     * @param sql The SQL statement to execute (must be from trusted source)
     * @throws Exception if query fails
     */
    public void executeNativeSql(String sql) throws Exception {
        if (sql == null || sql.trim().isEmpty()) {
            throw new IllegalArgumentException("SQL statement cannot be null or empty");
        }

        try {
            // Execute the native SQL query
            Query query = getEntityManager().createNativeQuery(sql);

            // Check if this is a SELECT query
            String trimmedSql = sql.trim().toUpperCase();
            if (trimmedSql.startsWith("SELECT") || trimmedSql.startsWith("SHOW") ||
                trimmedSql.startsWith("DESCRIBE") || trimmedSql.startsWith("EXPLAIN")) {
                // For SELECT queries, execute and get results but don't return them
                // This allows SELECT statements to run without throwing "executeUpdate with result sets" error
                query.getResultList();
            } else {
                // For DML statements (INSERT, UPDATE, DELETE, ALTER, etc.)
                query.executeUpdate();
            }
        } catch (Exception e) {
            throw e; // Rethrow exception to be handled in calling method
        }
    }

    /**
     * Executes native SQL using positional parameters, suitable for MySQL.
     *
     * Automatically detects query type:
     * - Read-only queries (SELECT, SHOW, DESCRIBE, EXPLAIN): Uses getResultList()
     * - DML/DDL statements (INSERT, UPDATE, DELETE, ALTER, etc.): Uses executeUpdate()
     *
     * Healthcare Usage:
     * - Database migrations and schema updates
     * - Bulk data corrections under admin supervision
     * - System maintenance operations
     *
     * IMPORTANT: Use this method for dynamic queries requiring parameterization.
     * Never concatenate user input into SQL strings.
     *
     * @param sql The SQL with positional placeholders (e.g., "UPDATE table SET
     * col = ? WHERE id = ?")
     * @param parameters List of parameter values in exact order.
     * @throws Exception if query fails.
     */
    public void executeNativeSql(String sql, List<Object> parameters) throws Exception {
        if (sql == null || sql.trim().isEmpty()) {
            throw new IllegalArgumentException("SQL statement cannot be null or empty");
        }

        try {
            Query query = getEntityManager().createNativeQuery(sql);
            for (int i = 0; i < parameters.size(); i++) {
                query.setParameter(i + 1, parameters.get(i));
            }

            // Check if this is a SELECT query
            String trimmedSql = sql.trim().toUpperCase();
            if (trimmedSql.startsWith("SELECT") || trimmedSql.startsWith("SHOW") ||
                trimmedSql.startsWith("DESCRIBE") || trimmedSql.startsWith("EXPLAIN")) {
                // For SELECT queries, execute and get results but don't return them
                // This allows SELECT statements to run without throwing "executeUpdate with result sets" error
                query.getResultList();
            } else {
                // For DML statements (INSERT, UPDATE, DELETE, ALTER, etc.)
                query.executeUpdate();
            }
        } catch (Exception e) {
            throw e;
        }
    }

    /**
     * Executes a native SELECT returning a single scalar value (e.g. a count or sequence value).
     * Returns null if no rows found.
     */
    public Object nativeScalarQuery(String sql, List<Object> parameters) {
        if (sql == null || sql.trim().isEmpty()) {
            throw new IllegalArgumentException("SQL statement cannot be null or empty");
        }
        Query query = getEntityManager().createNativeQuery(sql);
        if (parameters != null) {
            for (int i = 0; i < parameters.size(); i++) {
                query.setParameter(i + 1, parameters.get(i));
            }
        }
        query.setMaxResults(1);
        List<?> results = query.getResultList();
        return results.isEmpty() ? null : results.get(0);
    }

    public void flush() {
        getEntityManager().flush();

    }

    /**
     * Flushes pending changes to the database and then clears the persistence
     * context (EclipseLink L1 cache).
     *
     * <p><b>Warning:</b> after this call every previously managed entity
     * becomes <em>detached</em>. Any subsequent access to a lazy-loaded
     * association on those detached instances will throw a
     * {@link javax.persistence.EntityNotFoundException} or cause a
     * {@code LazyInitializationException}. Re-attach entities with
     * {@code em.merge()} or {@code em.find()} / {@code getReference()} before
     * accessing their lazy relations.</p>
     */
    public void flushAndClear() {
        getEntityManager().flush();
        getEntityManager().clear();
    }

    /**
     * Returns the actual database table name for this entity as known to
     * EclipseLink. This correctly reflects the case used by the database
     * (e.g. "PatientEncounter" vs "patientencounter") regardless of the
     * MySQL lower_case_table_names setting, avoiding hard-coded table name
     * issues in native SQL queries.
     *
     * Closes #19648
     */
    public String getTableName() {
        ClassDescriptor descriptor = JpaHelper
                .getServerSession(getEntityManager().getEntityManagerFactory())
                .getDescriptor(entityClass);
        return descriptor.getTableName();
    }

    public List<?> executeQuery(Class<?> entityType, String jpqlQuery) {
        return getEntityManager().createQuery(jpqlQuery, entityType).getResultList();
    }

    /**
     * Execute JPQL query that returns Object[] results (for aggregations,
     * projections)
     */
    public List<Object[]> findObjectArrayByJpql(String jpql, Map<String, Object> parameters, TemporalType temporalType) {
        Query query = getEntityManager().createQuery(jpql);
        if (parameters != null) {
            Set<String> keys = parameters.keySet();
            for (String key : keys) {
                Object value = parameters.get(key);
                if (value instanceof Date && temporalType != null) {
                    query.setParameter(key, (Date) value, temporalType);
                } else {
                    query.setParameter(key, value);
                }
            }
        }
        return query.getResultList();
    }

    public <T> T executeQueryFirstResult(Class<T> entityType, String jpqlQuery) {
        try {
            return getEntityManager().createQuery(jpqlQuery, entityType)
                    .setMaxResults(1)
                    .getSingleResult();
        } catch (NoResultException e) {
            return null; // Handle the case where no entities are found
        } catch (NonUniqueResultException e) {
            // This exception won't be thrown since we're setting max results to 1
            return null;
        } catch (Exception e) {
            throw e; // Rethrow any other exceptions
        }
    }

    public T findFirstByJpql(String jpql) {
        TypedQuery<T> qry = getEntityManager().createQuery(jpql, entityClass);
        qry.setMaxResults(1);
        List<T> results = qry.getResultList();
        if (results.isEmpty()) {
            return null;
        }
        return results.get(0);
    }

    public List<T> findByJpql(String jpql, Map<String, Object> parameters, Map<String, TemporalType> temporalTypes) {
        TypedQuery<T> qry = getEntityManager().createQuery(jpql, entityClass);

        for (Map.Entry<String, Object> param : parameters.entrySet()) {
            String paramName = param.getKey();
            Object paramValue = param.getValue();

            if (paramValue instanceof Date && temporalTypes.containsKey(paramName)) {
                TemporalType tt = temporalTypes.get(paramName);
                qry.setParameter(paramName, (Date) paramValue, tt);
            } else {
                qry.setParameter(paramName, paramValue);
            }
        }

        return qry.getResultList();
    }

    public List<Object> findObjects(String jpql, Map<String, Object> parameters) {
        return findObjects(jpql, parameters, TemporalType.DATE);
    }

    public List<Object> findObjects(String jpql, Map<String, Object> parameters, TemporalType tt) {
        TypedQuery<Object> qry = getEntityManager().createQuery(jpql, Object.class);
        Set s = parameters.entrySet();
        Iterator it = s.iterator();
        while (it.hasNext()) {
            Map.Entry m = (Map.Entry) it.next();
            Object pVal = m.getValue();
            String pPara = (String) m.getKey();
            if (pVal instanceof Date) {
                Date pDate = (Date) pVal;
                qry.setParameter(pPara, pDate, TemporalType.DATE);
            } else {
                qry.setParameter(pPara, pVal);
            }
        }
        try {
            return qry.getResultList();
        } catch (Exception e) {
            logSwallowedQueryFailure("findObjects", jpql, e);
            return null;
        }
    }

    public List<Long> findLongList(String jpql, Map<String, Object> parameters) {
        return findLongList(jpql, parameters, TemporalType.DATE);
    }

    public List<Long> findLongList(String jpql, Map<String, Object> parameters, TemporalType tt) {
        TypedQuery<Long> qry = getEntityManager().createQuery(jpql, Long.class);
        Set s = parameters.entrySet();
        Iterator it = s.iterator();
        while (it.hasNext()) {
            Map.Entry m = (Map.Entry) it.next();
            Object pVal = m.getValue();
            String pPara = (String) m.getKey();
            if (pVal instanceof Date) {
                Date pDate = (Date) pVal;
                qry.setParameter(pPara, pDate, TemporalType.DATE);
            } else {
                qry.setParameter(pPara, pVal);
            }
        }
        try {
            return qry.getResultList();
        } catch (Exception e) {
            logSwallowedQueryFailure("findLongList", jpql, e);
            return null;
        }
    }

    public List<T> findRange(int[] range) {
        javax.persistence.criteria.CriteriaQuery cq = getEntityManager().getCriteriaBuilder().createQuery();
        cq.select(cq.from(entityClass));
        javax.persistence.Query q = getEntityManager().createQuery(cq);
        q.setMaxResults(range[1] - range[0] + 1);
        q.setFirstResult(range[0]);
        return q.getResultList();
    }

//    public T findFirstByJpql(String jpql, Map<String, Object> parameters, boolean withoutGettingWholeList) {
//        T t = null;
//        List<T> ts = AbstractFacade.this.findByJpql(jpql, parameters);
//        if (ts != null) {
//            if (!ts.isEmpty()) {
//                t = ts.get(0);
//            }
//        }
//        return t;
//    }
    public T findFreshByJpql(String jpql, Map<String, Object> parameters) {
        TypedQuery<T> qry = getEntityManager().createQuery(jpql, entityClass);
        qry.setHint("javax.persistence.cache.storeMode", "REFRESH"); // Bypass cache
        qry.setHint("javax.persistence.cache.retrieveMode", "BYPASS");
        for (Map.Entry<String, Object> entry : parameters.entrySet()) {
            String param = entry.getKey();
            Object value = entry.getValue();
            if (value instanceof Date) {
                qry.setParameter(param, (Date) value, TemporalType.DATE);
            } else {
                qry.setParameter(param, value);
            }
        }
        qry.setMaxResults(1);
        try {
            return qry.getSingleResult();
        } catch (NoResultException e) {
            return null;
        }
    }

    public T findFirstByJpql(String jpql, Map<String, Object> parameters) {
        TypedQuery<T> qry = getEntityManager().createQuery(jpql, entityClass);
        Set s = parameters.entrySet();
        Iterator it = s.iterator();
        qry.setMaxResults(1);
        while (it.hasNext()) {
            Map.Entry m = (Map.Entry) it.next();
            String pPara = (String) m.getKey();
            if (m.getValue() instanceof Date) {
                Date pVal = (Date) m.getValue();
                qry.setParameter(pPara, pVal, TemporalType.DATE);
            } else {
                Object pVal = (Object) m.getValue();
                qry.setParameter(pPara, pVal);
            }
        }
        List<T> results = qry.getResultList();
        if (results.isEmpty()) {
            return null;
        }
        return results.get(0);
    }

    public T findFirstByJpql(String jpql, Map<String, Object> parameters, boolean withoutCache) {
        TypedQuery<T> qry = getEntityManager().createQuery(jpql, entityClass);
        Set s = parameters.entrySet();
        Iterator it = s.iterator();
        qry.setMaxResults(1);
        if (withoutCache) {
            qry.setHint("javax.persistence.cache.storeMode", "REFRESH");
            qry.setHint("javax.persistence.cache.retrieveMode", "BYPASS");
        }

        while (it.hasNext()) {
            Map.Entry m = (Map.Entry) it.next();
            String pPara = (String) m.getKey();
            if (m.getValue() instanceof Date) {
                Date pVal = (Date) m.getValue();
                qry.setParameter(pPara, pVal, TemporalType.DATE);
            } else {
                Object pVal = (Object) m.getValue();
                qry.setParameter(pPara, pVal);
            }
        }
        List<T> results = qry.getResultList();
        if (results.isEmpty()) {
            return null;
        }
        return results.get(0);

    }

    public AbstractFacade(Class<T> entityClass) {
        this.entityClass = entityClass;
    }

    protected abstract EntityManager getEntityManager();

    public void create(T entity) {
        getEntityManager().persist(entity);
    }

    /**
     * Creates entity and immediately flushes to database WITHOUT clearing persistence context.
     * Entities remain managed after this operation.
     *
     * Use this when you need immediate database writes (e.g., to generate IDs)
     * but want to keep entities managed for further operations.
     */
    public void createAndFlush(T entity) {
        getEntityManager().persist(entity);
        getEntityManager().flush(); // Immediately write to the database
        // NO clear() - entities remain managed
    }

    /**
     * Edits entity and immediately flushes to database WITHOUT clearing persistence context.
     * Entities remain managed after this operation.
     *
     * This is different from editAndCommit() which calls clear() and detaches entities.
     * Use this when you need immediate database writes but want to keep entities managed.
     */
    public void editAndFlush(T entity) {
        getEntityManager().merge(entity);
        getEntityManager().flush(); // Immediately write to the database
        // NO clear() - entities remain managed
    }

    public void refresh(T entity) {
        getEntityManager().refresh(entity);
    }

    public void edit(T entity) {
        getEntityManager().merge(entity);
    }

    public void batchEdit(List<T> entities) {
        batchEdit(entities, 25); // Default batch size set to 25
    }

    public void batchEdit(List<T> entities, int batchSize) {
        int i = 0;
        for (T entity : entities) {
            getEntityManager().merge(entity);
            i++;
            if (i % batchSize == 0) {
                getEntityManager().flush();
                getEntityManager().clear();
            }
        }
        // Flush one final time
        getEntityManager().flush();
        getEntityManager().clear();
    }

    public void batchCreate(List<T> entities) {
        batchCreate(entities, 25); // Default batch size set to 25
    }

    public void batchCreate(List<T> entities, int batchSize) {
        int i = 0;
        for (T entity : entities) {
            getEntityManager().persist(entity);
            i++;
            if (i % batchSize == 0) {
                getEntityManager().flush();
                getEntityManager().clear();
            }
        }
        // Flush one final time
        getEntityManager().flush();
        getEntityManager().clear();
    }

    public void editAndCommit(T entity) {
        Object id = getEntityManager().getEntityManagerFactory().getPersistenceUnitUtil().getIdentifier(entity);
        getEntityManager().merge(entity);
        getEntityManager().flush(); // Write to DB immediately
        getEntityManager().clear(); // Clear first-level (persistence context) cache
        if (id != null) {
            getEntityManager().getEntityManagerFactory().getCache().evict(entityClass, id); // Evict from second-level cache
        }
    }

    /**
     * Removes one entity from the shared (second-level) cache so the next load
     * reads it, and its lazy collections, from the database. Use it after
     * children were saved on their own (child.setParent + create) without
     * adding them to the parent's collection.
     */
    public void evictFromSharedCache(Object id) {
        if (id == null) {
            return;
        }
        getEntityManager().getEntityManagerFactory().getCache().evict(entityClass, id);
    }

    public void remove(T entity) {
        getEntityManager().remove(getEntityManager().merge(entity));
    }

    public T find(Object id) {
        if (id == null) {
            return null;
        }
        try {
            return getEntityManager().find(entityClass, id);
        } catch (IllegalArgumentException e) {
            return null;
        }
    }

    /**
     * Get a reference (proxy) to an entity without loading it from database.
     * Use this when you only need the entity reference for relationships,
     * not the entity's data. Much faster than find() as it doesn't query the database.
     *
     * @param id The entity ID
     * @return Proxy reference to the entity
     */
    public T getReference(Object id) {
        if (id == null) {
            return null;
        }
        try {
            return getEntityManager().getReference(entityClass, id);
        } catch (IllegalArgumentException e) {
            return null;
        }
    }

    public T findWithoutCache(Object id) {
        Map<String, Object> props = new HashMap<>();
        props.put("javax.persistence.cache.retrieveMode", CacheRetrieveMode.BYPASS);
        props.put("javax.persistence.cache.storeMode", CacheStoreMode.REFRESH);
        return getEntityManager().find(entityClass, id, props);
    }

    public T findWithLock(Object id) {
        Map<String, Object> props = new HashMap<>();
        props.put("javax.persistence.cache.retrieveMode", CacheRetrieveMode.BYPASS);
        props.put("javax.persistence.cache.storeMode", CacheStoreMode.REFRESH);
        return getEntityManager().find(entityClass, id, LockModeType.PESSIMISTIC_WRITE, props);
    }

    public List<T> findAll(boolean withoutRetired) {
        javax.persistence.criteria.CriteriaBuilder cb = getEntityManager().getCriteriaBuilder();
        javax.persistence.criteria.CriteriaQuery<T> cq = cb.createQuery(entityClass);
        javax.persistence.criteria.Root<T> rt = cq.from(entityClass);
        ParameterExpression<String> p = cb.parameter(String.class);
        Predicate predicateRetired = cb.equal(rt.<Boolean>get("retired"), false);
        if (withoutRetired) {
            cq.where(predicateRetired);
        }
        return getEntityManager().createQuery(cq).getResultList();
    }

    public List<T> findAll() {
        javax.persistence.criteria.CriteriaBuilder cb = getEntityManager().getCriteriaBuilder();
        javax.persistence.criteria.CriteriaQuery<T> cq = cb.createQuery(entityClass);

        List<T> ts;
        try {
            ts = getEntityManager().createQuery(cq).getResultList();
        } catch (Exception e) {
            logSwallowedQueryFailure("findAll", "<criteria: all " + entityClass.getSimpleName() + ">", e);
            ts = new ArrayList<>();
        }
        return ts;
    }

    public List<T> findAll(String fieldName) {
        return findAll(fieldName, "", false);
    }

    public List<T> findAll(String fieldName, boolean withoutRetired) {
        return findAll(fieldName, "", withoutRetired);
    }

    public List<T> findAll(String fieldName, String fieldValue) {
        return findAll(fieldName, fieldValue, false);
    }

    public List<T> findByJpql(String jpql) {
        TypedQuery<T> qry = getEntityManager().createQuery(jpql, entityClass);
        return qry.getResultList();
    }

    // ChatGPT Contribution - Overloaded method to support optional cache bypass and refresh
    public List<T> findByJpql(String jpql, boolean noCache) {
        TypedQuery<T> qry = getEntityManager().createQuery(jpql, entityClass);

        if (noCache) {
            qry.setHint("javax.persistence.cache.storeMode", "REFRESH");
            qry.setHint("javax.persistence.cache.retrieveMode", "BYPASS");
        }

        return qry.getResultList();
    }

    public List<T> findByJpql(String jpql, Map<String, Object> parameters, boolean withoutCache) {
        TypedQuery<T> qry = getEntityManager().createQuery(jpql, entityClass);
        if (withoutCache) {
            qry.setHint("javax.persistence.cache.storeMode", "REFRESH");
            qry.setHint("javax.persistence.cache.retrieveMode", "BYPASS");
        }
        for (Map.Entry<String, Object> m : parameters.entrySet()) {
            String pPara = m.getKey();
            if (m.getValue() instanceof Date) {
                qry.setParameter(pPara, (Date) m.getValue(), TemporalType.DATE);
            } else {
                qry.setParameter(pPara, m.getValue());
            }
        }
        List<T> ts;
        try {
            ts = qry.getResultList();
        } catch (Exception e) {
            logSwallowedQueryFailure("findByJpql", jpql, e);
            ts = new ArrayList<>();
        }
        return ts;
    }

    // ChatGPT contributed - 2025-05
    public List<T> findByJpqlWithRange(String jpql, int startPosition, int maxResults) {
        return getEntityManager()
                .createQuery(jpql, entityClass)
                .setFirstResult(startPosition)
                .setMaxResults(maxResults)
                .getResultList();
    }

    /**
     * Paginated query with named parameters.
     *
     * <p>Prefer this over {@code findByJpql(jpql, params, fromRecord, toRecord)} for paging:
     * that method takes an inclusive end index and skips {@code setMaxResults} entirely when
     * it works out to 0, so asking for the single first row (offset 0, one result) silently
     * returns the whole result set. Here {@code maxResults} is a plain count and is always
     * applied.
     */
    public List<T> findByJpqlWithRange(String jpql, Map<String, Object> parameters,
            int startPosition, int maxResults) {
        TypedQuery<T> qry = getEntityManager().createQuery(jpql, entityClass);
        if (parameters != null) {
            for (Map.Entry<String, Object> entry : parameters.entrySet()) {
                if (entry.getValue() instanceof Date) {
                    qry.setParameter(entry.getKey(), (Date) entry.getValue(), TemporalType.TIMESTAMP);
                } else {
                    qry.setParameter(entry.getKey(), entry.getValue());
                }
            }
        }
        qry.setFirstResult(Math.max(startPosition, 0));
        qry.setMaxResults(Math.max(maxResults, 1));
        try {
            return qry.getResultList();
        } catch (Exception e) {
            logSwallowedQueryFailure("findByJpqlWithRange", jpql, e);
            return new ArrayList<>();
        }
    }

    /**
     * Same paging as {@link #findByJpqlWithRange(String, Map, int, int)}, but a query
     * failure propagates instead of being turned into an empty list.
     *
     * <p>Use this where an empty page is read as "nothing there" — an API that callers
     * poll to decide whether a record already exists, or a listing a client pages through
     * until it runs dry — so a database error surfaces as an error rather than as the end
     * of the data.
     */
    public List<T> findByJpqlWithRangeStrict(String jpql, Map<String, Object> parameters,
            int startPosition, int maxResults) {
        TypedQuery<T> qry = getEntityManager().createQuery(jpql, entityClass);
        if (parameters != null) {
            for (Map.Entry<String, Object> entry : parameters.entrySet()) {
                if (entry.getValue() instanceof Date) {
                    qry.setParameter(entry.getKey(), (Date) entry.getValue(), TemporalType.TIMESTAMP);
                } else {
                    qry.setParameter(entry.getKey(), entry.getValue());
                }
            }
        }
        qry.setFirstResult(Math.max(startPosition, 0));
        qry.setMaxResults(Math.max(maxResults, 1));
        return qry.getResultList();
    }

    /**
     * Runs the query and lets any failure propagate, unlike the findLightsByJpql
     * family, which logs the failure and returns an empty list. Use where an empty
     * result would be read as "nothing found" and let an unsafe action go ahead.
     */
    public List<?> findLightsByJpqlStrict(String jpql, Map<String, Object> parameters) {
        Query qry = getEntityManager().createQuery(jpql);
        for (Map.Entry<String, Object> entry : parameters.entrySet()) {
            qry.setParameter(entry.getKey(), entry.getValue());
        }
        return qry.getResultList();
    }

    /**
     * Same as {@link #findLightsByJpql(String, Map, TemporalType, int)} but a query
     * failure propagates instead of being turned into an empty list.
     */
    public List<?> findLightsByJpqlStrict(String jpql, Map<String, Object> parameters, TemporalType tt, int maxRecords) {
        Query qry = getEntityManager().createQuery(jpql);
        for (Map.Entry<String, Object> entry : parameters.entrySet()) {
            if (entry.getValue() instanceof Date) {
                qry.setParameter(entry.getKey(), (Date) entry.getValue(), tt);
            } else {
                qry.setParameter(entry.getKey(), entry.getValue());
            }
        }
        qry.setMaxResults(maxRecords);
        return qry.getResultList();
    }

    /** Single count result; any query failure propagates (findLongByJpql returns 0 instead). */
    public long findLongByJpqlStrict(String jpql, Map<String, Object> parameters) {
        TypedQuery<Long> qry = getEntityManager().createQuery(jpql, Long.class);
        for (Map.Entry<String, Object> entry : parameters.entrySet()) {
            qry.setParameter(entry.getKey(), entry.getValue());
        }
        Long n = qry.getSingleResult();
        return n == null ? 0L : n;
    }

    public List<?> findLightsByJpql(String jpql) {
        Query qry = getEntityManager().createQuery(jpql);
        return qry.getResultList();
    }

    private List<Long> executeLongJpqlQuery(String jpql, Map<String, Object> parameters, TemporalType tt) {
        Query qry = getEntityManager().createQuery(jpql);

        for (Map.Entry<String, Object> entry : parameters.entrySet()) {
            String paramName = entry.getKey();
            Object paramValue = entry.getValue();

            if (paramValue instanceof Date) {
                qry.setParameter(paramName, (Date) paramValue, tt);
            } else {
                qry.setParameter(paramName, paramValue);
            }
        }

        List<Long> resultList;
        try {
            resultList = qry.getResultList();
        } catch (Exception e) {
            logSwallowedQueryFailure("executeLongJpqlQuery", jpql, e);
            resultList = new ArrayList<>();
        }

        return resultList;
    }

    public List<Long> findLongValuesByJpql(String jpql, Map<String, Object> parameters) {
        return executeLongJpqlQuery(jpql, parameters, TemporalType.DATE);
    }

    public List<Long> findLongValuesByJpql(String jpql, Map<String, Object> parameters, TemporalType tt) {
        return executeLongJpqlQuery(jpql, parameters, tt);
    }

    public List<?> findLightsByJpql(String jpql, Map<String, Object> parameters) {
        return findDTOsByJpql(jpql, parameters);
    }

    public List<?> findDTOsByJpql(String jpql, Map<String, Object> parameters) {
        Query qry = getEntityManager().createQuery(jpql);
        Set<Map.Entry<String, Object>> entries = parameters.entrySet();

        for (Map.Entry<String, Object> entry : entries) {
            String paramName = entry.getKey();
            Object paramValue = entry.getValue();

            if (paramValue instanceof Date) {
                qry.setParameter(paramName, (Date) paramValue, TemporalType.DATE);
            } else {
                qry.setParameter(paramName, paramValue);
            }
        }

        List<?> resultList;
        try {
            resultList = qry.getResultList();
        } catch (Exception e) {
            logSwallowedQueryFailure("findDTOsByJpql", jpql, e);
            resultList = new ArrayList<>();
        }

        return resultList;
    }

    public List<?> findLightsByJpql(String jpql, Map<String, Object> parameters, TemporalType tt) {
        return findDTOsByJpql(jpql, parameters, tt);
    }

    public List<?> findDTOsByJpql(String jpql, Map<String, Object> parameters, TemporalType tt) {
        Query qry = getEntityManager().createQuery(jpql);
        Set<Map.Entry<String, Object>> entries = parameters.entrySet();

        for (Map.Entry<String, Object> entry : entries) {
            String paramName = entry.getKey();
            Object paramValue = entry.getValue();

            if (paramValue instanceof Date) {
                qry.setParameter(paramName, (Date) paramValue, tt);
            } else {
                qry.setParameter(paramName, paramValue);
            }
        }

        List<?> resultList;
        try {
            resultList = qry.getResultList();
        } catch (Exception e) {
            logSwallowedQueryFailure("findDTOsByJpql", jpql, e);
            resultList = new ArrayList<>();
        }

        return resultList;
    }

    // ChatGPT Contribution - Overloaded method to support optional cache bypass and refresh
    public List<?> findLightsByJpql(String jpql, Map<String, Object> parameters, TemporalType tt, boolean noCache) {
        return findDTOsByJpql(jpql, parameters, tt, noCache);
    }

    public List<?> findDTOsByJpql(String jpql, Map<String, Object> parameters, TemporalType tt, boolean noCache) {
        Query qry = getEntityManager().createQuery(jpql);

        if (noCache) {
            qry.setHint("javax.persistence.cache.storeMode", "REFRESH");
            qry.setHint("javax.persistence.cache.retrieveMode", "BYPASS");
        }

        for (Map.Entry<String, Object> entry : parameters.entrySet()) {
            String paramName = entry.getKey();
            Object paramValue = entry.getValue();

            if (paramValue instanceof Date) {
                qry.setParameter(paramName, (Date) paramValue, tt);
            } else {
                qry.setParameter(paramName, paramValue);
            }
        }

        List<?> resultList;
        try {
            resultList = qry.getResultList();
        } catch (Exception e) {
            logSwallowedQueryFailure("findDTOsByJpql", jpql, e);
            resultList = new ArrayList<>();
        }

        return resultList;
    }

    public List<Object[]> findRawResultsByJpql(String jpql, Map<String, Object> parameters, TemporalType tt) {
        Query qry = getEntityManager().createQuery(jpql);
        Set<Map.Entry<String, Object>> entries = parameters.entrySet();

        for (Map.Entry<String, Object> entry : entries) {
            String paramName = entry.getKey();
            Object paramValue = entry.getValue();

            if (paramValue instanceof Date) {
                qry.setParameter(paramName, (Date) paramValue, tt);
            } else {
                qry.setParameter(paramName, paramValue);
            }
        }

        List<Object[]> resultList;
        try {
            resultList = qry.getResultList();
        } catch (Exception e) {
            logSwallowedQueryFailure("findRawResultsByJpql", jpql, e);
            resultList = new ArrayList<>();
        }

        return resultList;
    }

    public List<?> findLightsByJpqlWithoutCache(String jpql, Map<String, Object> parameters, TemporalType tt) {
        Query qry = getEntityManager().createQuery(jpql);

        qry.setHint("javax.persistence.cache.storeMode", "REFRESH");
        qry.setHint("javax.persistence.cache.retrieveMode", "BYPASS");

        Set<Map.Entry<String, Object>> entries = parameters.entrySet();

        for (Map.Entry<String, Object> entry : entries) {
            String paramName = entry.getKey();
            Object paramValue = entry.getValue();

            if (paramValue instanceof Date) {
                qry.setParameter(paramName, (Date) paramValue, tt);
            } else {
                qry.setParameter(paramName, paramValue);
            }
        }

        List<?> resultList;
        try {
            resultList = qry.getResultList();
        } catch (Exception e) {
            logSwallowedQueryFailure("findLightsByJpqlWithoutCache", jpql, e);
            resultList = new ArrayList<>();
        }

        return resultList;
    }

    public List<?> findLightsByJpql(String jpql, Map<String, Object> parameters, TemporalType tt, int maxRecords) {
        Query qry = getEntityManager().createQuery(jpql);
        Set<Map.Entry<String, Object>> entries = parameters.entrySet();

        for (Map.Entry<String, Object> entry : entries) {
            String paramName = entry.getKey();
            Object paramValue = entry.getValue();

            if (paramValue instanceof Date) {
                qry.setParameter(paramName, (Date) paramValue, tt);
            } else {
                qry.setParameter(paramName, paramValue);
            }
        }

        List<?> resultList;
        qry.setMaxResults(maxRecords);
        try {
            resultList = qry.getResultList();
        } catch (Exception e) {
            logSwallowedQueryFailure("findLightsByJpql", jpql, e);
            resultList = new ArrayList<>();
        }

        return resultList;
    }

    // Overloaded method to support maxRecords with optional cache bypass
    public List<?> findLightsByJpql(String jpql, Map<String, Object> parameters, TemporalType tt, int maxRecords, boolean noCache) {
        Query qry = getEntityManager().createQuery(jpql);

        if (noCache) {
            qry.setHint("javax.persistence.cache.storeMode", "REFRESH");
            qry.setHint("javax.persistence.cache.retrieveMode", "BYPASS");
        }

        Set<Map.Entry<String, Object>> entries = parameters.entrySet();

        for (Map.Entry<String, Object> entry : entries) {
            String paramName = entry.getKey();
            Object paramValue = entry.getValue();

            if (paramValue instanceof Date) {
                qry.setParameter(paramName, (Date) paramValue, tt);
            } else {
                qry.setParameter(paramName, paramValue);
            }
        }

        List<?> resultList;
        qry.setMaxResults(maxRecords);
        try {
            resultList = qry.getResultList();
        } catch (Exception e) {
            logSwallowedQueryFailure("findLightsByJpql", jpql, e);
            resultList = new ArrayList<>();
        }

        return resultList;
    }

    public List<?> findLightsByJpql(String jpql, Map<String, Object> parameters, TemporalType tt, int maxRecords, int firstResult) {
        Query qry = getEntityManager().createQuery(jpql);
        Set<Map.Entry<String, Object>> entries = parameters.entrySet();

        for (Map.Entry<String, Object> entry : entries) {
            String paramName = entry.getKey();
            Object paramValue = entry.getValue();

            if (paramValue instanceof Date) {
                qry.setParameter(paramName, (Date) paramValue, tt);
            } else {
                qry.setParameter(paramName, paramValue);
            }
        }

        if (firstResult > 0) {
            qry.setFirstResult(firstResult);
        }
        qry.setMaxResults(maxRecords);

        List<?> resultList;
        try {
            resultList = qry.getResultList();
        } catch (Exception e) {
            logSwallowedQueryFailure("findLightsByJpql", jpql, e);
            resultList = new ArrayList<>();
        }

        return resultList;
    }

    public List<T> findByJpql(String jpql, int maxResults) {
        TypedQuery<T> qry = getEntityManager().createQuery(jpql, entityClass);
        qry.setMaxResults(maxResults);
        return qry.getResultList();
    }

    public List<T> findByJpql(String jpql, Map<String, Object> parameters) {
        TypedQuery<T> qry = getEntityManager().createQuery(jpql, entityClass);
        Set s = parameters.entrySet();
        Iterator it = s.iterator();
        while (it.hasNext()) {
            Map.Entry m = (Map.Entry) it.next();
            String pPara = (String) m.getKey();
            if (m.getValue() instanceof Date) {
                Date pVal = (Date) m.getValue();
                qry.setParameter(pPara, pVal, TemporalType.DATE);
            } else {
                Object pVal = (Object) m.getValue();
                qry.setParameter(pPara, pVal);
            }
        }

        List<T> ts;
        try {
            ts = qry.getResultList();
        } catch (Exception e) {
            logSwallowedQueryFailure("findByJpql", jpql, e);
            ts = new ArrayList<>();
        }

        return ts;
    }

    public List<T> findByJpql(String jpql, Map<String, Object> parameters, int fromRecord, int toRecord) {
        TypedQuery<T> qry = getEntityManager().createQuery(jpql, entityClass);
        Set s = parameters.entrySet();
        Iterator it = s.iterator();
        while (it.hasNext()) {
            Map.Entry m = (Map.Entry) it.next();
            String pPara = (String) m.getKey();
            if (m.getValue() instanceof Date) {
                Date pVal = (Date) m.getValue();
                qry.setParameter(pPara, pVal, TemporalType.DATE);
            } else {
                Object pVal = m.getValue();
                qry.setParameter(pPara, pVal);
            }
        }

        // Apply pagination if valid range is provided
        if (fromRecord >= 0) {
            qry.setFirstResult(fromRecord);
        }
        if (toRecord > 0) {
            qry.setMaxResults(toRecord - fromRecord + 1);
        }

        List<T> ts;
        try {
            ts = qry.getResultList();
        } catch (Exception e) {
            logSwallowedQueryFailure("findByJpql", jpql, e);
            ts = new ArrayList<>();
        }

        return ts;
    }

    public List<T> findByJpql(String jpql, Map<String, Object> parameters, TemporalType tt) {
        TypedQuery<T> qry = getEntityManager().createQuery(jpql, entityClass);
        Set s = parameters.entrySet();
        Iterator it = s.iterator();
        while (it.hasNext()) {
            Map.Entry m = (Map.Entry) it.next();
            Object pVal = m.getValue();
            String pPara = (String) m.getKey();
            if (pVal instanceof Date) {
                Date d = (Date) pVal;
                qry.setParameter(pPara, d, tt);
            } else {
                qry.setParameter(pPara, pVal);
            }

        }
        return qry.getResultList();
    }

    /**
     * Same as {@link #findByJpql(String, Map, TemporalType)}, and also loads
     * the given relationship paths in the same query with outer joins
     * (EclipseLink left-join-fetch). A row is never dropped when a link on a
     * path is null.
     *
     * <p>Use it for a list that a page shows, so the page does not lazy-load
     * these links later, after the transaction has ended, from an object that
     * came from the shared cache (#26395). Each path starts with the root
     * alias of the query, for example {@code "bf.bill.patient"}.</p>
     */
    public List<T> findByJpqlWithLeftJoinFetch(String jpql, Map<String, Object> parameters, TemporalType tt, String... leftJoinFetchPaths) {
        return findByJpqlWithLeftJoinFetch(jpql, parameters, tt, 0, leftJoinFetchPaths);
    }

    /**
     * Same as {@link #findByJpqlWithLeftJoinFetch(String, Map, TemporalType, String...)},
     * limited to {@code maxRecords} rows when it is greater than zero.
     */
    public List<T> findByJpqlWithLeftJoinFetch(String jpql, Map<String, Object> parameters, TemporalType tt, int maxRecords, String... leftJoinFetchPaths) {
        TypedQuery<T> qry = getEntityManager().createQuery(jpql, entityClass);
        for (Map.Entry<String, Object> m : parameters.entrySet()) {
            Object pVal = m.getValue();
            if (pVal instanceof Date) {
                qry.setParameter(m.getKey(), (Date) pVal, tt);
            } else {
                qry.setParameter(m.getKey(), pVal);
            }
        }
        if (leftJoinFetchPaths != null) {
            for (String path : leftJoinFetchPaths) {
                qry.setHint(QueryHints.LEFT_FETCH, path);
            }
        }
        if (maxRecords > 0) {
            qry.setMaxResults(maxRecords);
        }
        return qry.getResultList();
    }

    public List<Object[]> findObjectsArrayByNativeQuery(String sql, Map<String, Object> parameters, List<Long> ids) {
        // Construct the IN clause dynamically
        String inClause = ids.stream()
                .map(id -> "?")
                .collect(Collectors.joining(", "));
        sql = sql.replace(":ids", inClause);

        Query query = getEntityManager().createNativeQuery(sql);
        int index = 1;
        for (Map.Entry<String, Object> entry : parameters.entrySet()) {
            query.setParameter(index++, entry.getValue());
        }
        for (Long id : ids) {
            query.setParameter(index++, id);
        }
        return query.getResultList();
    }

    public List<Object[]> findObjectsArrayByJpql(String jpql, Map<String, Object> parameters, TemporalType tt) {
        TypedQuery<Object[]> qry = getEntityManager().createQuery(jpql, Object[].class);
        Set s = parameters.entrySet();
        Iterator it = s.iterator();
        while (it.hasNext()) {
            Map.Entry m = (Map.Entry) it.next();
            Object pVal = m.getValue();
            String pPara = (String) m.getKey();
            if (pVal instanceof Date) {
                Date d = (Date) pVal;
                qry.setParameter(pPara, d, tt);
            } else {
                qry.setParameter(pPara, pVal);
            }
        }
        return qry.getResultList();
    }

    public List<Object[]> findObjectsArrayByJpql(String jpql, Map<String, Object> parameters, TemporalType tt, int maxResults) {
        TypedQuery<Object[]> qry = getEntityManager().createQuery(jpql, Object[].class);
        Set s = parameters.entrySet();
        Iterator it = s.iterator();
        while (it.hasNext()) {
            Map.Entry m = (Map.Entry) it.next();
            Object pVal = m.getValue();
            String pPara = (String) m.getKey();
            if (pVal instanceof Date) {
                Date d = (Date) pVal;
                qry.setParameter(pPara, d, tt);
            } else {
                qry.setParameter(pPara, pVal);
            }
        }
        qry.setMaxResults(maxResults);
        return qry.getResultList();
    }

    public List<Object> findObjectByJpql(String jpql, Map<String, Object> parameters, TemporalType tt) {
        TypedQuery<Object> qry = getEntityManager().createQuery(jpql, Object.class);
        Set s = parameters.entrySet();
        Iterator it = s.iterator();
        while (it.hasNext()) {
            Map.Entry m = (Map.Entry) it.next();
            Object pVal = m.getValue();
            String pPara = (String) m.getKey();
            if (pVal instanceof Date) {
                Date d = (Date) pVal;
                qry.setParameter(pPara, d, tt);
            } else {
                qry.setParameter(pPara, pVal);
            }
        }
        return qry.getResultList();
    }

    public List<ItemQuantityAndValues> findItemQuantityAndValuesList(String jpql, Map<String, Object> parameters, TemporalType tt) {
        TypedQuery<ItemQuantityAndValues> qry = getEntityManager().createQuery(jpql, ItemQuantityAndValues.class);
        Set s = parameters.entrySet();
        Iterator it = s.iterator();
        while (it.hasNext()) {
            Map.Entry m = (Map.Entry) it.next();
            Object pVal = m.getValue();
            String pPara = (String) m.getKey();
            if (pVal instanceof Date) {
                Date d = (Date) pVal;
                qry.setParameter(pPara, d, tt);
            } else {
                qry.setParameter(pPara, pVal);
            }
        }
        return qry.getResultList();
    }

    public Object findFirstObjectByJpql(String jpql, Map<String, Object> parameters, TemporalType tt) {
        TypedQuery<Object> qry = getEntityManager().createQuery(jpql, Object.class);
        Set s = parameters.entrySet();
        Iterator it = s.iterator();
        while (it.hasNext()) {
            Map.Entry m = (Map.Entry) it.next();
            Object pVal = m.getValue();
            String pPara = (String) m.getKey();
            if (pVal instanceof Date) {
                Date d = (Date) pVal;
                qry.setParameter(pPara, d, tt);
            } else {
                qry.setParameter(pPara, pVal);
            }
        }
        try {
            return qry.getSingleResult();
        } catch (NoResultException e) {
            return null;
        }
    }

    public Object[] findObjectListByJpql(String jpql, Map<String, Object> parameters, TemporalType tt) {
        TypedQuery<Object[]> qry = getEntityManager().createQuery(jpql, Object[].class);
        Set s = parameters.entrySet();
        Iterator it = s.iterator();
        while (it.hasNext()) {
            Map.Entry m = (Map.Entry) it.next();
            Object pVal = m.getValue();
            String pPara = (String) m.getKey();
            if (pVal instanceof Date) {
                Date d = (Date) pVal;
                qry.setParameter(pPara, d, tt);
            } else {
                qry.setParameter(pPara, pVal);
            }
        }
        try {
            return qry.getSingleResult();
        } catch (NoResultException e) {
            return null;
        }
    }

    public List<Date> findDateListByJpql(String jpql, Map<String, Object> parameters) {
        return findDateListByJpql(jpql, parameters, TemporalType.DATE);
    }

    public List<Date> findDateListByJpql(String jpql, Map<String, Object> parameters, TemporalType tt) {
        TypedQuery<Date> qry = getEntityManager().createQuery(jpql, Date.class);
        Set s = parameters.entrySet();
        Iterator it = s.iterator();
        while (it.hasNext()) {
            Map.Entry m = (Map.Entry) it.next();
            Object pVal = m.getValue();
            String pPara = (String) m.getKey();
            if (pVal instanceof Date) {
                Date d = (Date) pVal;
                qry.setParameter(pPara, d, tt);
            } else {
                qry.setParameter(pPara, pVal);
            }
        }
        return qry.getResultList();
    }

    public List<Object> findObjectByJpql(String jpql) {
        TypedQuery<Object> qry = getEntityManager().createQuery(jpql, Object.class);
        return qry.getResultList();
    }

    public Object[] findAggregateModified(String jpql, Map<String, Object> parameters, TemporalType tt) {
        TypedQuery<Object[]> qry = getEntityManager().createQuery(jpql, Object[].class);
        setParameterObjectList(qry, parameters, tt);

        try {
            Object[] obj = qry.getSingleResult();

            for (Object o : obj) {
                if (o == null) {
                    return null;
                }
            }

            return obj;
        } catch (Exception e) {
            logSwallowedQueryFailure("findAggregateModified", jpql, e);
            return null;
        }
    }

    /** Single double result; any query failure propagates (findDoubleByJpql returns 0.0 instead). */
    public double findDoubleByJpqlStrict(String jpql, Map<String, Object> parameters) {
        return findDoubleByJpqlStrict(jpql, parameters, TemporalType.DATE);
    }

    /** Single double result; any query failure propagates (findDoubleByJpql returns 0.0 instead). */
    public double findDoubleByJpqlStrict(String jpql, Map<String, Object> parameters, TemporalType tt) {
        TypedQuery<Double> qry = getEntityManager().createQuery(jpql, Double.class);
        for (Map.Entry<String, Object> e : parameters.entrySet()) {
            if (e.getValue() instanceof Date) {
                qry.setParameter(e.getKey(), (Date) e.getValue(), tt);
            } else {
                qry.setParameter(e.getKey(), e.getValue());
            }
        }
        Double result = qry.getSingleResult();
        return result == null ? 0.0 : result;
    }

    public double findDoubleByJpql(String jpql, Map<String, Object> parameters) {
        return findDoubleByJpql(jpql, parameters, TemporalType.DATE, false);
    }

    public double findDoubleByJpql(String jpql, Map<String, Object> parameters, TemporalType tt) {
        return findDoubleByJpql(jpql, parameters, tt, false);
    }

    public double findDoubleByJpql(String jpql, Map<String, Object> parameters, boolean noCache) {
        return findDoubleByJpql(jpql, parameters, TemporalType.DATE, noCache);
    }

    public double findDoubleByJpql(String jpql, Map<String, Object> parameters, TemporalType tt, boolean noCache) {
        TypedQuery<Double> qry = getEntityManager().createQuery(jpql, Double.class);

        for (Map.Entry<String, Object> e : parameters.entrySet()) {
            if (e.getValue() instanceof Date) {
                qry.setParameter(e.getKey(), (Date) e.getValue(), tt);
            } else {
                qry.setParameter(e.getKey(), e.getValue());
            }
        }

        // If noCache is requested, set hints to bypass cache
        if (noCache) {
            qry.setHint("javax.persistence.cache.storeMode", "REFRESH");
            qry.setHint("javax.persistence.cache.retrieveMode", "BYPASS");
        }

        try {
            Double result = qry.getSingleResult();
            return result == null ? 0.0 : result;
        } catch (Exception e) {
            logSwallowedQueryFailure("findDoubleByJpql", jpql, e);
            return 0.0;
        }
    }

    public Date findDateByJpql(String jpql, Map<String, Object> parameters, TemporalType tt) {
        TypedQuery<Date> qry = (TypedQuery<Date>) getEntityManager().createQuery(jpql);
        Set s = parameters.entrySet();
        Iterator it = s.iterator();
        while (it.hasNext()) {
            Map.Entry m = (Map.Entry) it.next();
            Object pVal = m.getValue();
            String pPara = (String) m.getKey();
            if (pVal instanceof Date) {
                Date d = (Date) pVal;
                qry.setParameter(pPara, d, tt);
            } else {
                qry.setParameter(pPara, pVal);
            }
        }
        try {
            Object d = qry.getSingleResult();
            return (Date) d;
        } catch (Exception e) {
            logSwallowedQueryFailure("findDateByJpql", jpql, e);
            return null;
        }
    }

    public long findLongByJpql(String jpql, Map<String, Object> parameters) {
        return findLongByJpql(jpql, parameters, TemporalType.DATE);
    }

    public long findLongByJpql(String jpql, Map<String, Object> parameters, TemporalType tt) {
        TypedQuery<Long> qry = (TypedQuery<Long>) getEntityManager().createQuery(jpql);
        Set s = parameters.entrySet();
        Iterator it = s.iterator();
        while (it.hasNext()) {
            Map.Entry m = (Map.Entry) it.next();
            Object pVal = m.getValue();
            String pPara = (String) m.getKey();
            if (pVal instanceof Date) {
                Date d = (Date) pVal;
                qry.setParameter(pPara, d, tt);
            } else {
                qry.setParameter(pPara, pVal);
            }
        }
        try {
            Object d = qry.getSingleResult();
            return (Long) d;
        } catch (Exception e) {
            logSwallowedQueryFailure("findLongByJpql", jpql, e);
            return 0l;
        }
    }

    public Date findDateByJpql(String jpql, Map<String, Object> parameters) {
        return findDateByJpql(jpql, parameters, TemporalType.DATE);
    }

    public List<T> findByJpql(String jpql, Map<String, Object> parameters, TemporalType tt, int maxRecords) {
        TypedQuery<T> qry = getEntityManager().createQuery(jpql, entityClass);
        Set s = parameters.entrySet();
        Iterator it = s.iterator();
        while (it.hasNext()) {
            Map.Entry m = (Map.Entry) it.next();
            Object pVal = m.getValue();
            String pPara = (String) m.getKey();
            if (pVal instanceof Date) {
                Date d = (Date) pVal;
                qry.setParameter(pPara, d, tt);
            } else {
                qry.setParameter(pPara, pVal);
            }
        }
        qry.setMaxResults(maxRecords);
        return qry.getResultList();
    }

    public List<T> findByJpqlWithoutCache(String jpql, Map<String, Object> parameters, TemporalType tt, int maxRecords) {
        TypedQuery<T> qry = getEntityManager().createQuery(jpql, entityClass);
        Set s = parameters.entrySet();
        Iterator it = s.iterator();
        while (it.hasNext()) {
            Map.Entry m = (Map.Entry) it.next();
            Object pVal = m.getValue();
            String pPara = (String) m.getKey();
            if (pVal instanceof Date) {
                Date d = (Date) pVal;
                qry.setParameter(pPara, d, tt);
            } else {
                qry.setParameter(pPara, pVal);
            }
        }
        qry.setHint("javax.persistence.cache.storeMode", "REFRESH");
        qry.setHint("javax.persistence.cache.retrieveMode", "BYPASS");
        if (maxRecords >= 0) {
            qry.setMaxResults(maxRecords);
        }

        return qry.getResultList();
    }

    public List<T> findByJpqlWithoutCache(String jpql, Map<String, Object> parameters, TemporalType tt) {
        TypedQuery<T> qry = getEntityManager().createQuery(jpql, entityClass);
        Set s = parameters.entrySet();
        Iterator it = s.iterator();
        while (it.hasNext()) {
            Map.Entry m = (Map.Entry) it.next();
            Object pVal = m.getValue();
            String pPara = (String) m.getKey();
            if (pVal instanceof Date) {
                Date d = (Date) pVal;
                qry.setParameter(pPara, d, tt);
            } else {
                qry.setParameter(pPara, pVal);
            }
        }
        qry.setHint("javax.persistence.cache.storeMode", "REFRESH");
        qry.setHint("javax.persistence.cache.retrieveMode", "BYPASS");

        return qry.getResultList();
    }

    public List<T> findByJpqlWithoutCache(String jpql, Map<String, Object> parameters) {
        TypedQuery<T> qry = getEntityManager().createQuery(jpql, entityClass);
        Set s = parameters.entrySet();
        Iterator it = s.iterator();
        while (it.hasNext()) {
            Map.Entry m = (Map.Entry) it.next();
            Object pVal = m.getValue();
            String pPara = (String) m.getKey();
            if (pVal instanceof Date) {
                Date d = (Date) pVal;
                qry.setParameter(pPara, d, TemporalType.DATE);
            } else {
                qry.setParameter(pPara, pVal);
            }
        }
        qry.setHint("javax.persistence.cache.storeMode", "REFRESH");
        qry.setHint("javax.persistence.cache.retrieveMode", "BYPASS");
        return qry.getResultList();
    }

    public List<T> findByJpql(String jpql, Map<String, Object> parameters, int maxRecords) {
        return AbstractFacade.this.findByJpql(jpql, parameters, TemporalType.DATE, maxRecords);
    }

    public Long countByJpql(String jpql) {
        return countByJpql(jpql, null, TemporalType.DATE);
    }

    public Long countByJpql(String jpql, Map parameters) {
        return countByJpql(jpql, parameters, TemporalType.DATE);
    }

    public Long countByJpql(String jpql, Map parameters, TemporalType tt) {
        Query qry = getEntityManager().createQuery(jpql);
        if (parameters != null) {
            Set s = parameters.entrySet();
            Iterator it = s.iterator();
            while (it.hasNext()) {
                Map.Entry m = (Map.Entry) it.next();
                Object pVal = m.getValue();
                String pPara = (String) m.getKey();
                if (pVal instanceof Date) {
                    Date d = (Date) pVal;
                    qry.setParameter(pPara, d, tt);
                } else {
                    qry.setParameter(pPara, pVal);
                }
            }
        }
        try {
            Object d = qry.getSingleResult();
            return (long) d;
        } catch (NoResultException e) {
            return null;
        }
    }

    public double sumByJpql(String jpql, Map parameters, TemporalType tt) {
        Query qry = getEntityManager().createQuery(jpql);
        if (parameters != null) {
            Set s = parameters.entrySet();
            Iterator it = s.iterator();
            while (it.hasNext()) {
                Map.Entry m = (Map.Entry) it.next();
                Object pVal = m.getValue();
                String pPara = (String) m.getKey();
                if (pVal instanceof Date) {
                    Date d = (Date) pVal;
                    qry.setParameter(pPara, d, tt);
                } else {
                    qry.setParameter(pPara, pVal);
                }
            }
        }
        try {
            Object d = qry.getSingleResult();
            return (double) d;
        } catch (NoResultException e) {
            return 0.0;
        }
    }

    public Double sumByJpql(String jpql) {
        Query qry = getEntityManager().createQuery(jpql);
        try {
            Object d = qry.getSingleResult();
            return (Double) d;
        } catch (NoResultException e) {
            return null;
        }
    }

    public List<T> findAll(String fieldName, String fieldValue, boolean withoutRetired) {
        javax.persistence.criteria.CriteriaBuilder cb = getEntityManager().getCriteriaBuilder();
        javax.persistence.criteria.CriteriaQuery<T> cq = cb.createQuery(entityClass);
        javax.persistence.criteria.Root<T> rt = cq.from(entityClass);
        ParameterExpression<String> p = cb.parameter(String.class);
        Predicate predicateField = cb.like(rt.<String>get(fieldName), fieldValue);
        Predicate predicateRetired = cb.equal(rt.<Boolean>get("retired"), false);
        Predicate predicateFieldRetired = cb.and(predicateField, predicateRetired);

        if (withoutRetired && !fieldValue.equals("")) {
            cq.where(predicateFieldRetired);
        } else if (withoutRetired) {
            cq.where(predicateRetired);
        } else if (!fieldValue.equals("")) {
            cq.where(predicateField);
        }

        if (!fieldName.equals("")) {
            cq.orderBy(cb.asc(rt.get(fieldName)));
        }

        return getEntityManager().createQuery(cq).getResultList();
    }

    public T findFirstByJpql(String jpql, Map<String, Object> parameters, TemporalType tt) {
        TypedQuery<T> qry = getEntityManager().createQuery(jpql, entityClass);
        Set s = parameters.entrySet();
        Iterator it = s.iterator();
        qry.setMaxResults(1);
        while (it.hasNext()) {
            Map.Entry m = (Map.Entry) it.next();
            Object pVal = m.getValue();
            String pPara = (String) m.getKey();
            if (pVal instanceof Date) {
                Date d = (Date) pVal;
                qry.setParameter(pPara, d, tt);
            } else {
                qry.setParameter(pPara, pVal);
            }
        }
        List<T> results = qry.getResultList();
        if (results.isEmpty()) {
            return null;
        }
        return results.get(0);
    }

    public <U> List<T> testMethod(U[] a, Collection<U> all) {
        List<T> myList = new ArrayList<T>();
        return myList;
    }

    public <U> List<T> findAll(String fieldName, int searchID, boolean withoutRetired) {

//        final long userId,
//    final long contactNumber){
//
//    final CriteriaBuilder cb = entityManager.getCriteriaBuilder();
//    final CriteriaQuery<TaUser> query = cb.createQuery(TaUser.class);
//    final Root<TaUser> root = query.from(TaUser.class);
//    query
//        .where(cb.and(
//            cb.equal(root.get("userId"), userId),
//            cb.equal(root.get("taContact").get("contactNumber"), contactNumber)
//        ));
//    return entityManager.createQuery(query).getSingleResult();
        javax.persistence.criteria.CriteriaBuilder cb = getEntityManager().getCriteriaBuilder();
        javax.persistence.criteria.CriteriaQuery<T> cq = cb.createQuery(entityClass);
        javax.persistence.criteria.Root<T> rt = cq.from(entityClass);

        if (withoutRetired) {
            cq.where(cb.and(cb.equal(rt.get("retired"), false)),
                    (cb.equal(rt.get(fieldName).get("id"), searchID)));
        } else {
            cq.where(cb.equal(rt.get("retired"), false));
        }

        return getEntityManager().createQuery(cq).getResultList();
    }

    public int count() {
        javax.persistence.criteria.CriteriaQuery cq = getEntityManager().getCriteriaBuilder().createQuery();
        javax.persistence.criteria.Root<T> rt = cq.from(entityClass);
        cq.select(getEntityManager().getCriteriaBuilder().count(rt));
        javax.persistence.Query q = getEntityManager().createQuery(cq);
        return ((Long) q.getSingleResult()).intValue();
    }

    public Double findAggregateDbl(String strJQL) {
        Query q = getEntityManager().createQuery(strJQL);
        Double temd;
        try {
            temd = (Double) q.getSingleResult();
            if (temd == null) {
                temd = 0.0;
            }
        } catch (Exception e) {
            logSwallowedQueryFailure("findAggregateDbl", strJQL, e);
            temd = 0.0;
        }
        return temd;
    }

    public Long findAggregateLong(String strJQL) {
        Query q = getEntityManager().createQuery(strJQL);
        Long temd;
        try {
            temd = (Long) q.getSingleResult();
            if (temd == null) {
                temd = 0L;
            }
        } catch (Exception e) {
            logSwallowedQueryFailure("findAggregateLong", strJQL, e);
            temd = 0L;
        }
        return temd;
    }

    public Long findLongByJpql(String strJQL) {
        Query q = getEntityManager().createQuery(strJQL);
        try {
            return (Long) q.getSingleResult();
        } catch (Exception e) {
            logSwallowedQueryFailure("findLongByJpql", strJQL, e);
            return 0l;
        }
    }

    @Deprecated // please use findStringListByJpql
    public List<String> findString(String strJQL) {
        Query q = getEntityManager().createQuery(strJQL);
        try {
            return q.getResultList();
        } catch (Exception e) {
            logSwallowedQueryFailure("findString", strJQL, e);
//            
            return null;
        }
    }

    @Deprecated // please use findStringListByJpql
    public List<String> findString(String strJQL, Map map) {
        return findString(strJQL, map, TemporalType.DATE);
    }

    @Deprecated // please use findStringListByJpql
    public List<String> findString(String strJQL, Map map, TemporalType tt, int noOfRows) {
        Query q = getEntityManager().createQuery(strJQL);
        Set s = map.entrySet();
        Iterator it = s.iterator();
        while (it.hasNext()) {
            Map.Entry m = (Map.Entry) it.next();
            String pPara = (String) m.getKey();
            if (m.getValue() instanceof Date) {
                Date pVal = (Date) m.getValue();
                q.setParameter(pPara, pVal, tt);
            } else {
                q.setParameter(pPara, m.getValue());
            }
        }
        if (noOfRows != 0) {
            q.setMaxResults(noOfRows);
        }
        try {
            return q.getResultList();
        } catch (Exception e) {
            logSwallowedQueryFailure("findString", strJQL, e);
//            
            return null;
        }
    }

    @Deprecated // please use findStringListByJpql
    public List<String> findString(String strJQL, Map map, TemporalType tt) {
        return findString(strJQL, map, tt, 0);
    }

    public List<String> findStringListByJpql(String jpql) {
        try {
            return getEntityManager().createQuery(jpql, String.class).getResultList();
        } catch (Exception e) {
            logSwallowedQueryFailure("findStringListByJpql", jpql, e);
            return new ArrayList<>();
        }
    }

    public List<String> findStringListByJpql(String jpql, Map<String, Object> parameters) {
        try {
            javax.persistence.TypedQuery<String> qry = getEntityManager().createQuery(jpql, String.class);

            if (parameters != null) {
                for (Map.Entry<String, Object> entry : parameters.entrySet()) {
                    qry.setParameter(entry.getKey(), entry.getValue());
                }
            }

            return qry.getResultList();
        } catch (Exception e) {
            logSwallowedQueryFailure("findStringListByJpql", jpql, e);
            return new ArrayList<>();
        }
    }

    /** Aggregate rows; any query failure propagates (findAggregates returns null instead). */
    public List<Object[]> findAggregatesStrict(String jpql, Map<String, Object> parameters) {
        return findAggregatesStrict(jpql, parameters, TemporalType.DATE);
    }

    /** Aggregate rows; any query failure propagates (findAggregates returns null instead). */
    public List<Object[]> findAggregatesStrict(String jpql, Map<String, Object> parameters, TemporalType tt) {
        TypedQuery<Object[]> qry = getEntityManager().createQuery(jpql, Object[].class);
        for (Map.Entry<String, Object> entry : parameters.entrySet()) {
            Object pVal = entry.getValue();
            if (pVal instanceof Date) {
                qry.setParameter(entry.getKey(), (Date) pVal, tt);
            } else {
                qry.setParameter(entry.getKey(), pVal);
            }
        }
        return qry.getResultList();
    }

    public List<Object[]> findAggregates(String jpql, Map<String, Object> parameters) {
        return findAggregates(jpql, parameters, TemporalType.DATE);
    }

    public List<Object[]> findAggregates(String jpql) {
        TypedQuery<Object[]> qry = getEntityManager().createQuery(jpql, Object[].class);
        try {
            return qry.getResultList();
        } catch (Exception e) {
            logSwallowedQueryFailure("findAggregates", jpql, e);
            return null;
        }
    }

    public Double findSingleResultByJpql(String jpql, Map<String, Object> parameters, TemporalType tt) {
        TypedQuery<Double> qry = getEntityManager().createQuery(jpql, Double.class);
        Set<Map.Entry<String, Object>> entries = parameters.entrySet();

        for (Map.Entry<String, Object> entry : entries) {
            String paramName = entry.getKey();
            Object paramValue = entry.getValue();

            if (paramValue instanceof Date) {
                qry.setParameter(paramName, (Date) paramValue, tt);
            } else {
                qry.setParameter(paramName, paramValue);
            }
        }

        try {
            return qry.getSingleResult();
        } catch (NoResultException e) {
            return null;
        }
    }

    public List<Object[]> findAggregates(String jpql, Map<String, Object> parameters, TemporalType tt) {
        TypedQuery<Object[]> qry = getEntityManager().createQuery(jpql, Object[].class);
        Set s = parameters.entrySet();
        Iterator it = s.iterator();
        while (it.hasNext()) {
            Map.Entry m = (Map.Entry) it.next();
            Object pVal = m.getValue();
            String pPara = (String) m.getKey();
            if (pVal instanceof Date) {
                Date pDate = (Date) pVal;
                // qry.setParameter(pPara, pDate, TemporalType.DATE);
                qry.setParameter(pPara, pDate, tt);
            } else {
                qry.setParameter(pPara, pVal);
            }
        }
        try {
            return qry.getResultList();
        } catch (Exception e) {
            logSwallowedQueryFailure("findAggregates", jpql, e);
            return null;
        }
    }

    private void setParameterObjectList(TypedQuery<Object[]> qry, Map<String, Object> parameters, TemporalType temporalType) {
        if (parameters == null) {
            return;
        }

        Set s = parameters.entrySet();
        Iterator it = s.iterator();

        while (it.hasNext()) {
            Map.Entry m = (Map.Entry) it.next();
            String pPara = (String) m.getKey();
            if (m.getValue() instanceof Date) {
                Date pVal = (Date) m.getValue();
                qry.setParameter(pPara, pVal, temporalType);
            } else {
                Object pVal = (Object) m.getValue();
                qry.setParameter(pPara, pVal);
            }
        }
    }

    public Object[] findAggregat(String jpql, Map<String, Object> parameters, TemporalType tt) {
        TypedQuery<Object[]> qry = getEntityManager().createQuery(jpql, Object[].class);
        setParameterObjectList(qry, parameters, tt);

        try {
            Object[] obj = qry.getSingleResult();

            for (Object o : obj) {
                if (o == null) {
                    return null;
                }
            }

            return obj;
        } catch (Exception e) {
            logSwallowedQueryFailure("findAggregat", jpql, e);
            return null;
        }
    }

    public Object[] findAggregate(String jpql, Map<String, Object> parameters, TemporalType tt) {
        TypedQuery<Object[]> qry = getEntityManager().createQuery(jpql, Object[].class);
        Set s = parameters.entrySet();
        Iterator it = s.iterator();
        while (it.hasNext()) {
            Map.Entry m = (Map.Entry) it.next();
            Object pVal = m.getValue();
            String pPara = (String) m.getKey();
            if (pVal instanceof Date) {
                Date pDate = (Date) pVal;
                // qry.setParameter(pPara, pDate, TemporalType.DATE);
                qry.setParameter(pPara, pDate, tt);
            } else {
                qry.setParameter(pPara, pVal);
            }
        }
        try {
            return qry.getSingleResult();
        } catch (Exception e) {
            logSwallowedQueryFailure("findAggregate", jpql, e);
            return null;
        }
    }

    public Object[] findSingleAggregate(String jpql, Map<String, Object> parameters) {
        return findSingleAggregate(jpql, parameters, TemporalType.DATE);
    }

    public Double findSingleResultByJpql(String jpql, Map<String, Object> parameters) {
        TypedQuery<Double> qry = getEntityManager().createQuery(jpql, Double.class);
        Set<Map.Entry<String, Object>> entries = parameters.entrySet();

        for (Map.Entry<String, Object> entry : entries) {
            String paramName = entry.getKey();
            Object paramValue = entry.getValue();

            if (paramValue instanceof Date) {
                qry.setParameter(paramName, (Date) paramValue, TemporalType.DATE);
            } else {
                qry.setParameter(paramName, paramValue);
            }
        }

        try {
            return qry.getSingleResult();
        } catch (NoResultException e) {
            return null;
        }
    }

    public Object[] findSingleAggregate(String jpql, Map<String, Object> parameters, TemporalType tt) {
        TypedQuery<Object[]> qry = getEntityManager().createQuery(jpql, Object[].class);
        Set s = parameters.entrySet();
        Iterator it = s.iterator();
        while (it.hasNext()) {
            Map.Entry m = (Map.Entry) it.next();
            Object pVal = m.getValue();
            String pPara = (String) m.getKey();
            if (pVal instanceof Date) {
                Date pDate = (Date) pVal;
                qry.setParameter(pPara, pDate, TemporalType.DATE);
            } else {
                qry.setParameter(pPara, pVal);
            }
        }
        try {
            return qry.getSingleResult();
        } catch (Exception e) {
            logSwallowedQueryFailure("findSingleAggregate", jpql, e);
            return null;
        }
    }

    public Double findAggregateDbl(String jpql, Map<String, Date> parameters) {
        return findAggregateDbl(jpql, parameters, false);
    }

    public Double findAggregateDbl(String jpql, Map<String, Date> parameters, boolean withoutCache) {
        Query qry = getEntityManager().createQuery(jpql);
        Set s = parameters.entrySet();
        Iterator it = s.iterator();
        while (it.hasNext()) {
            Map.Entry m = (Map.Entry) it.next();
            String pPara = (String) m.getKey();
            if (m.getValue() instanceof Date) {
                Date pVal = (Date) m.getValue();
                Date pDate = (Date) pVal;

                // If noCache is requested, set hints to bypass cache
                if (withoutCache) {
                    qry.setHint("javax.persistence.cache.storeMode", "REFRESH");
                    qry.setHint("javax.persistence.cache.retrieveMode", "BYPASS");
                }

                qry.setParameter(pPara, pDate, TemporalType.DATE);
            } else {
                qry.setParameter(pPara, m.getValue());
            }
        }
        try {
            Double result = (Double) qry.getSingleResult();
            return result == null ? 0.0 : result;
        } catch (Exception e) {
            logSwallowedQueryFailure("findAggregateDbl", jpql, e);
            return 0.0;
        }
    }

    public Long findAggregateLong(String jpql, Map<String, Object> parameters, TemporalType tt) {
        TypedQuery<Long> qry = getEntityManager().createQuery(jpql, Long.class);
        Set s = parameters.entrySet();
        Iterator it = s.iterator();
        while (it.hasNext()) {
            Map.Entry m = (Map.Entry) it.next();
            Object pVal = m.getValue();
            String pPara = (String) m.getKey();
            if (pVal instanceof Date) {
                Date d = (Date) pVal;
                qry.setParameter(pPara, d, tt);
            } else {
                qry.setParameter(pPara, pVal);
            }
        }

        try {
            return (Long) qry.getSingleResult();
        } catch (Exception e) {
            logSwallowedQueryFailure("findAggregateLong", jpql, e);
            return 0L;
        }
    }

    // ChatGPT Contribution - 2025-08-09
    public Object findSingleScalar(String jpql, Map<String, Object> parameters) {
        Query query = getEntityManager().createQuery(jpql);

        if (parameters != null) {
            for (Map.Entry<String, Object> entry : parameters.entrySet()) {
                query.setParameter(entry.getKey(), entry.getValue());
            }
        }

        try {
            return query.getSingleResult();
        } catch (NoResultException e) {
            return null;
        } catch (Exception e) {
            logSwallowedQueryFailure("findSingleScalar", jpql, e);
            return null;
        }
    }

    /**
     * Executes a JPQL UPDATE query for selective attribute updates without loading entities.
     * Provides better performance for bulk updates by avoiding entity loading.
     * 
     * @param jpql The UPDATE JPQL query with parameter placeholders
     * @param parameters Map of parameter names and values
     * @return Number of entities updated
     */
    public int updateByJpql(String jpql, Map<String, Object> parameters) {
        Query query = getEntityManager().createQuery(jpql);

        if (parameters != null) {
            for (Map.Entry<String, Object> entry : parameters.entrySet()) {
                String paramName = entry.getKey();
                Object paramValue = entry.getValue();
                
                if (paramValue instanceof Date) {
                    query.setParameter(paramName, (Date) paramValue, TemporalType.TIMESTAMP);
                } else {
                    query.setParameter(paramName, paramValue);
                }
            }
        }

        try {
            return query.executeUpdate();
        } catch (Exception e) {
            throw new RuntimeException("Failed to execute JPQL update: " + jpql, e);
        }
    }

    /**
     * Executes a JPQL UPDATE query with explicit temporal type for Date parameters.
     * 
     * @param jpql The UPDATE JPQL query with parameter placeholders
     * @param parameters Map of parameter names and values
     * @param temporalType Temporal type for Date parameters
     * @return Number of entities updated
     */
    public int updateByJpql(String jpql, Map<String, Object> parameters, TemporalType temporalType) {
        Query query = getEntityManager().createQuery(jpql);

        if (parameters != null) {
            for (Map.Entry<String, Object> entry : parameters.entrySet()) {
                String paramName = entry.getKey();
                Object paramValue = entry.getValue();
                
                if (paramValue instanceof Date && temporalType != null) {
                    query.setParameter(paramName, (Date) paramValue, temporalType);
                } else {
                    query.setParameter(paramName, paramValue);
                }
            }
        }

        try {
            return query.executeUpdate();
        } catch (Exception e) {
            throw new RuntimeException("Failed to execute JPQL update: " + jpql, e);
        }
    }

    /**
     * Executes a native SQL SELECT and returns raw Object[] rows.
     * Each element in the returned list is an Object[] of column values
     * in the order they appear in the SELECT clause.
     *
     * Parameters are set positionally: the first element of the list maps
     * to ?1, the second to ?2, etc.
     *
     * @param sql    Native SQL SELECT statement with ? placeholders
     * @param params Positional parameter values (may be null or empty)
     * @return List of Object[] rows, never null
     */
    public List<Object[]> findByNativeQuery(String sql, List<Object> params) {
        Query q = getEntityManager().createNativeQuery(sql);
        if (params != null) {
            for (int i = 0; i < params.size(); i++) {
                q.setParameter(i + 1, params.get(i));
            }
        }
        @SuppressWarnings("unchecked")
        List<Object[]> rows = q.getResultList();
        return rows != null ? rows : new ArrayList<>();
    }

}
