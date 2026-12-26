package com.divudi.service.lab;

import com.divudi.bean.common.ConfigOptionApplicationController;
import com.divudi.core.data.lab.AnalyzerConsumptionUsageType;
import com.divudi.core.data.lab.AnalyzerEventCountRow;
import com.divudi.core.data.lab.AnalyzerStatus;
import com.divudi.core.entity.Department;
import com.divudi.core.entity.Institution;
import com.divudi.core.entity.WebUser;
import com.divudi.core.entity.lab.AnalyzerEvent;
import com.divudi.core.entity.lab.DepartmentMachine;
import com.divudi.core.entity.lab.Machine;
import com.divudi.core.facade.AnalyzerEventFacade;
import com.divudi.core.facade.DepartmentMachineFacade;
import com.divudi.core.facade.MachineFacade;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Date;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import javax.ejb.EJB;
import javax.ejb.Stateless;
import javax.inject.Inject;
import javax.persistence.TemporalType;

/**
 * Business rules of the analyzer event log: mark an event, delete it with a
 * reason, find the run status, and count events for each analyzer and type.
 *
 * @author H.K. Damith Deshan | hkddrajapaksha@gmail.com
 */
@Stateless
public class AnalyzerEventService {

    public static final String CONFIG_MAX_BACKDATE_HOURS = "Analyzer Event - Maximum Backdate Hours";
    public static final String CONFIG_COMMENTS_REQUIRED_FOR_MAINTENANCE = "Analyzer Event - Comments Required For Maintenance";

    private static final int MAX_TEXT_LENGTH = 255;

    @EJB
    private AnalyzerEventFacade analyzerEventFacade;
    @EJB
    private MachineFacade machineFacade;
    @EJB
    private DepartmentMachineFacade departmentMachineFacade;
    @Inject
    private ConfigOptionApplicationController configOptionApplicationController;

    // <editor-fold defaultstate="collapsed" desc="Config">
    /**
     * Hours back from now that an event time can be. Zero or less means no limit.
     */
    public long getMaxBackdateHours() {
        Long h = configOptionApplicationController.getLongValueByKey(CONFIG_MAX_BACKDATE_HOURS, 24L);
        return h == null ? 24L : h;
    }

    public boolean isCommentsRequiredForMaintenance() {
        return Boolean.TRUE.equals(configOptionApplicationController.getBooleanValueByKey(CONFIG_COMMENTS_REQUIRED_FOR_MAINTENANCE, true));
    }
    // </editor-fold>

    // <editor-fold defaultstate="collapsed" desc="Mark and delete">
    /**
     * Saves one event. The event is saved even if it does not match the run
     * status; use {@link #findStatusWarning} to show a warning first.
     *
     * @throws AnalyzerEventException if the input is not valid
     */
    public AnalyzerEvent markEvent(DepartmentMachine departmentAnalyzer, AnalyzerConsumptionUsageType type, Date eventAt,
            String comments, WebUser user, Department department, Institution institution) {
        if (departmentAnalyzer == null || departmentAnalyzer.getId() == null) {
            throw new AnalyzerEventException("Select an analyzer");
        }
        if (type == null) {
            throw new AnalyzerEventException("Select an event type");
        }
        if (user == null) {
            throw new AnalyzerEventException("Log in again to mark an event");
        }
        // Lock the department analyzer row: a second save for the same analyzer waits
        // until this one commits, so two Shutdowns cannot both pass the running check.
        DepartmentMachine da = departmentMachineFacade.findWithLock(departmentAnalyzer.getId());
        if (da == null || da.isRetired() || da.getMachine() == null || da.getMachine().isRetired()) {
            throw new AnalyzerEventException("This analyzer is not available");
        }
        if (department == null || department.getId() == null || da.getDepartment() == null
                || !department.getId().equals(da.getDepartment().getId())) {
            throw new AnalyzerEventException(displayName(da) + " is not an analyzer of this department");
        }
        Date now = new Date();
        Date at = eventAt == null ? now : eventAt;
        if (at.after(now)) {
            throw new AnalyzerEventException("The event time cannot be in the future");
        }
        long maxHours = getMaxBackdateHours();
        if (maxHours > 0 && at.getTime() < now.getTime() - maxHours * 60L * 60L * 1000L) {
            throw new AnalyzerEventException("The event time cannot be more than " + maxHours + " hours ago");
        }
        String note = comments == null ? null : comments.trim();
        if (note != null && note.isEmpty()) {
            note = null;
        }
        if (type == AnalyzerConsumptionUsageType.MAINTENANCE && note == null && isCommentsRequiredForMaintenance()) {
            throw new AnalyzerEventException("Enter a note about the maintenance work");
        }
        if (note != null && note.length() > MAX_TEXT_LENGTH) {
            throw new AnalyzerEventException("The note can have a maximum of " + MAX_TEXT_LENGTH + " characters");
        }

        String blocked = type == AnalyzerConsumptionUsageType.STARTUP ? findStartBlockedMessage(da) : null;
        if (blocked != null) {
            throw new AnalyzerEventException(blocked);
        }

        if (type != AnalyzerConsumptionUsageType.STARTUP && !isRunningAt(da, at)) {
            throw new AnalyzerEventException(displayName(da) + " is not running at this time. Mark Startup first, then "
                    + type.getLabel() + ".");
        }

        AnalyzerEvent e = new AnalyzerEvent();
        e.setDepartmentAnalyzer(da);
        e.setAnalyzer(da.getMachine());
        e.setEventType(type);
        e.setEventAt(at);
        e.setComments(note);
        e.setDepartment(department);
        e.setInstitution(institution);
        e.setCreater(user);
        e.setCreatedAt(now);
        analyzerEventFacade.create(e);
        return e;
    }

    /**
     * A department analyzer with the status Maintenance or Out of Service (set in
     * Lab Administration, Department Analyzers) cannot be started.
     *
     * @return the message to show, or null when Startup is allowed
     */
    public String findStartBlockedMessage(DepartmentMachine da) {
        if (da == null || da.getStatus() == null) {
            return null;
        }
        String st = da.getStatus().trim();
        if (st.equalsIgnoreCase("Maintenance") || st.equalsIgnoreCase("Out of Service")) {
            return displayName(da) + " is in " + st + " status. Change the status in Lab Administration,"
                    + " Department Analyzers, before you mark Startup.";
        }
        return null;
    }

    /**
     * Deletes (retires) one event. The reason is required.
     *
     * @throws AnalyzerEventException if the event is not found, already deleted,
     * or the reason is empty
     */
    public AnalyzerEvent retireEvent(Long eventId, String reason, WebUser user) {
        if (eventId == null) {
            throw new AnalyzerEventException("Nothing to delete");
        }
        String r = reason == null ? "" : reason.trim();
        if (r.isEmpty()) {
            throw new AnalyzerEventException("Enter the reason to delete");
        }
        if (r.length() > MAX_TEXT_LENGTH) {
            throw new AnalyzerEventException("The reason can have a maximum of " + MAX_TEXT_LENGTH + " characters");
        }
        // Lock the event row, so a second delete waits and then sees it as already deleted.
        AnalyzerEvent e = analyzerEventFacade.findWithLock(eventId);
        if (e == null) {
            throw new AnalyzerEventException("This event is not available");
        }
        if (e.isRetired()) {
            throw new AnalyzerEventException("This event is already deleted");
        }
        e.setRetired(true);
        e.setRetirer(user);
        e.setRetiredAt(new Date());
        e.setRetireComments(r);
        analyzerEventFacade.edit(e);
        return e;
    }
    // </editor-fold>

    // <editor-fold defaultstate="collapsed" desc="Status">
    /**
     * RUNNING if the last Startup is after the last Shutdown, OFF if there is a
     * Shutdown and no later Startup, UNKNOWN if there is neither. The status is
     * for one department analyzer.
     */
    public AnalyzerStatus findStatus(DepartmentMachine departmentAnalyzer) {
        if (departmentAnalyzer == null || departmentAnalyzer.getId() == null) {
            return AnalyzerStatus.UNKNOWN;
        }
        Map<Long, AnalyzerStatus> m = findStatuses(Arrays.asList(departmentAnalyzer.getId()));
        AnalyzerStatus s = m.get(departmentAnalyzer.getId());
        return s == null ? AnalyzerStatus.UNKNOWN : s;
    }

    /**
     * Run status of each department analyzer, in one query. Key: department
     * analyzer ID.
     */
    public Map<Long, AnalyzerStatus> findStatuses(Collection<Long> departmentAnalyzerIds) {
        Map<Long, AnalyzerStatus> out = new HashMap<>();
        if (departmentAnalyzerIds == null || departmentAnalyzerIds.isEmpty()) {
            return out;
        }
        String jpql = "select e.departmentAnalyzer.id, e.eventType, max(e.eventAt) "
                + " from AnalyzerEvent e "
                + " where e.retired = :ret "
                + " and e.departmentAnalyzer.id in :ids "
                + " and e.eventType in :types "
                + " group by e.departmentAnalyzer.id, e.eventType";
        Map<String, Object> params = new HashMap<>();
        params.put("ret", false);
        params.put("ids", new ArrayList<>(departmentAnalyzerIds));
        params.put("types", Arrays.asList(AnalyzerConsumptionUsageType.STARTUP, AnalyzerConsumptionUsageType.SHUTDOWN));
        List<Object[]> rows = analyzerEventFacade.findAggregates(jpql, params, TemporalType.TIMESTAMP);
        if (rows == null) {
            // findAggregates returns null when the query fails. Never show that as "No events".
            throw new AnalyzerEventException("The analyzer status could not be loaded. Try again.");
        }
        Map<Long, Date> lastStartup = new HashMap<>();
        Map<Long, Date> lastShutdown = new HashMap<>();
        for (Object[] r : rows) {
            Long id = (Long) r[0];
            AnalyzerConsumptionUsageType t = (AnalyzerConsumptionUsageType) r[1];
            Date d = (Date) r[2];
            if (t == AnalyzerConsumptionUsageType.STARTUP) {
                lastStartup.put(id, d);
            } else {
                lastShutdown.put(id, d);
            }
        }
        for (Long id : departmentAnalyzerIds) {
            Date s = lastStartup.get(id);
            Date d = lastShutdown.get(id);
            if (s == null && d == null) {
                out.put(id, AnalyzerStatus.UNKNOWN);
            } else if (s != null && d != null && s.equals(d)) {
                // Same time: the later saved event wins, the same order as isRunningAt.
                out.put(id, isRunningAt(id, s) ? AnalyzerStatus.RUNNING : AnalyzerStatus.OFF);
            } else if (d == null || (s != null && s.after(d))) {
                out.put(id, AnalyzerStatus.RUNNING);
            } else {
                out.put(id, AnalyzerStatus.OFF);
            }
        }
        return out;
    }

    /**
     * True if the department analyzer was running at the given time: the last
     * Startup or Shutdown at or before that time is a Startup. Maintenance,
     * Blank, Wash and Shutdown can be marked only then.
     */
    public boolean isRunningAt(DepartmentMachine departmentAnalyzer, Date at) {
        if (departmentAnalyzer == null) {
            return false;
        }
        return isRunningAt(departmentAnalyzer.getId(), at);
    }

    private boolean isRunningAt(Long departmentAnalyzerId, Date at) {
        if (departmentAnalyzerId == null || at == null) {
            return false;
        }
        String jpql = "select e from AnalyzerEvent e "
                + " where e.retired = :ret "
                + " and e.departmentAnalyzer.id = :daId "
                + " and e.eventType in :types "
                + " and e.eventAt <= :at "
                + " order by e.eventAt desc, e.id desc";
        Map<String, Object> params = new HashMap<>();
        params.put("ret", false);
        params.put("daId", departmentAnalyzerId);
        params.put("types", Arrays.asList(AnalyzerConsumptionUsageType.STARTUP, AnalyzerConsumptionUsageType.SHUTDOWN));
        params.put("at", at);
        AnalyzerEvent last = analyzerEventFacade.findFirstByJpql(jpql, params, TemporalType.TIMESTAMP);
        return last != null && last.getEventType() == AnalyzerConsumptionUsageType.STARTUP;
    }

    /**
     * A warning for Startup on a department analyzer that is already running
     * (there is no Shutdown after the last Startup), else null. The Startup is
     * still saved.
     */
    public String findStatusWarning(DepartmentMachine departmentAnalyzer, AnalyzerConsumptionUsageType type) {
        if (departmentAnalyzer == null || type != AnalyzerConsumptionUsageType.STARTUP) {
            return null;
        }
        if (findStatus(departmentAnalyzer) == AnalyzerStatus.RUNNING) {
            return displayName(departmentAnalyzer) + " is already running. There is no Shutdown after the last Startup.";
        }
        return null;
    }

    /**
     * The newest not-deleted event of each department analyzer. Key: department
     * analyzer ID.
     */
    public Map<Long, AnalyzerEvent> findLastEvents(Collection<Long> departmentAnalyzerIds) {
        Map<Long, AnalyzerEvent> out = new HashMap<>();
        if (departmentAnalyzerIds == null || departmentAnalyzerIds.isEmpty()) {
            return out;
        }
        String jpql = "select e from AnalyzerEvent e "
                + " where e.retired = :ret "
                + " and e.departmentAnalyzer.id in :ids "
                + " and e.eventAt = (select max(e2.eventAt) from AnalyzerEvent e2 "
                + "   where e2.retired = :ret and e2.departmentAnalyzer = e.departmentAnalyzer) "
                + " order by e.id";
        Map<String, Object> params = new HashMap<>();
        params.put("ret", false);
        params.put("ids", new ArrayList<>(departmentAnalyzerIds));
        List<AnalyzerEvent> list = analyzerEventFacade.findByJpql(jpql, params, TemporalType.TIMESTAMP);
        if (list == null) {
            return out;
        }
        for (AnalyzerEvent e : list) {
            out.put(e.getDepartmentAnalyzer().getId(), e);
        }
        return out;
    }

    /**
     * The department analyzer name, else its analyzer name.
     */
    public String displayName(DepartmentMachine departmentAnalyzer) {
        if (departmentAnalyzer == null) {
            return "-";
        }
        if (departmentAnalyzer.getName() != null && !departmentAnalyzer.getName().trim().isEmpty()) {
            return departmentAnalyzer.getName();
        }
        return departmentAnalyzer.getMachine() == null ? "-" : departmentAnalyzer.getMachine().getName();
    }
    // </editor-fold>

    // <editor-fold defaultstate="collapsed" desc="Search and counts">
    /**
     * Events in the time range, newest first. Department, analyzer and type are
     * optional filters.
     */
    public List<AnalyzerEvent> findEvents(Date from, Date to, Department department, Machine analyzer,
            AnalyzerConsumptionUsageType type, boolean includeDeleted) {
        StringBuilder jpql = new StringBuilder("select e from AnalyzerEvent e where e.eventAt between :fd and :td ");
        Map<String, Object> params = new HashMap<>();
        params.put("fd", from);
        params.put("td", to);
        if (!includeDeleted) {
            jpql.append(" and e.retired = :ret ");
            params.put("ret", false);
        }
        if (department != null && department.getId() != null) {
            jpql.append(" and e.department.id = :depId ");
            params.put("depId", department.getId());
        }
        if (analyzer != null && analyzer.getId() != null) {
            jpql.append(" and e.analyzer.id = :anId ");
            params.put("anId", analyzer.getId());
        }
        if (type != null) {
            jpql.append(" and e.eventType = :type ");
            params.put("type", type);
        }
        jpql.append(" order by e.eventAt desc, e.id desc");
        List<AnalyzerEvent> list = analyzerEventFacade.findByJpql(jpql.toString(), params, TemporalType.TIMESTAMP);
        return list == null ? new ArrayList<>() : list;
    }

    /**
     * Every event of one department analyzer in the time range, newest first.
     */
    public List<AnalyzerEvent> findEvents(Date from, Date to, DepartmentMachine departmentAnalyzer, boolean includeDeleted) {
        if (departmentAnalyzer == null || departmentAnalyzer.getId() == null) {
            return new ArrayList<>();
        }
        StringBuilder jpql = new StringBuilder("select e from AnalyzerEvent e "
                + " where e.eventAt between :fd and :td "
                + " and e.departmentAnalyzer.id = :daId ");
        Map<String, Object> params = new HashMap<>();
        params.put("fd", from);
        params.put("td", to);
        params.put("daId", departmentAnalyzer.getId());
        if (!includeDeleted) {
            jpql.append(" and e.retired = :ret ");
            params.put("ret", false);
        }
        jpql.append(" order by e.eventAt desc, e.id desc");
        List<AnalyzerEvent> list = analyzerEventFacade.findByJpql(jpql.toString(), params, TemporalType.TIMESTAMP);
        return list == null ? new ArrayList<>() : list;
    }

    /**
     * Not-deleted event counts of each department analyzer and event type, in
     * one query. Key: department analyzer ID, then event type.
     */
    public Map<Long, Map<AnalyzerConsumptionUsageType, Long>> countDepartmentAnalyzerEvents(Date from, Date to,
            Collection<Long> departmentAnalyzerIds) {
        Map<Long, Map<AnalyzerConsumptionUsageType, Long>> out = new HashMap<>();
        if (departmentAnalyzerIds == null || departmentAnalyzerIds.isEmpty()) {
            return out;
        }
        String jpql = "select e.departmentAnalyzer.id, e.eventType, count(e) "
                + " from AnalyzerEvent e "
                + " where e.retired = :ret "
                + " and e.eventAt between :fd and :td "
                + " and e.departmentAnalyzer.id in :ids "
                + " group by e.departmentAnalyzer.id, e.eventType";
        Map<String, Object> params = new HashMap<>();
        params.put("ret", false);
        params.put("fd", from);
        params.put("td", to);
        params.put("ids", new ArrayList<>(departmentAnalyzerIds));
        List<Object[]> rows = analyzerEventFacade.findAggregates(jpql, params, TemporalType.TIMESTAMP);
        if (rows == null) {
            // findAggregates returns null when the query fails. Never show that as zero events.
            throw new AnalyzerEventException("The analyzer event counts could not be loaded. Try again.");
        }
        for (Object[] r : rows) {
            if (r[0] == null) {
                continue;
            }
            out.computeIfAbsent((Long) r[0], k -> new HashMap<>())
                    .put((AnalyzerConsumptionUsageType) r[1], ((Number) r[2]).longValue());
        }
        return out;
    }

    /**
     * Not-deleted event counts of each department analyzer, analyzer and event
     * type, in one query. The analyzer is the one kept on the event, so an event
     * recorded before the department analyzer moved to another analyzer stays
     * with its own analyzer. Key: department analyzer ID, then analyzer ID (null
     * when the event has no analyzer), then event type.
     */
    public Map<Long, Map<Long, Map<AnalyzerConsumptionUsageType, Long>>> countDepartmentAnalyzerEventsByAnalyzer(
            Date from, Date to, Collection<Long> departmentAnalyzerIds) {
        Map<Long, Map<Long, Map<AnalyzerConsumptionUsageType, Long>>> out = new HashMap<>();
        if (departmentAnalyzerIds == null || departmentAnalyzerIds.isEmpty()) {
            return out;
        }
        String jpql = "select d.id, a.id, e.eventType, count(e) "
                + " from AnalyzerEvent e join e.departmentAnalyzer d left join e.analyzer a "
                + " where e.retired = :ret "
                + " and e.eventAt between :fd and :td "
                + " and d.id in :ids "
                + " group by d.id, a.id, e.eventType";
        Map<String, Object> params = new HashMap<>();
        params.put("ret", false);
        params.put("fd", from);
        params.put("td", to);
        params.put("ids", new ArrayList<>(departmentAnalyzerIds));
        List<Object[]> rows = analyzerEventFacade.findAggregates(jpql, params, TemporalType.TIMESTAMP);
        if (rows == null) {
            // findAggregates returns null when the query fails. Never show that as zero events.
            throw new AnalyzerEventException("The analyzer event counts could not be loaded. Try again.");
        }
        for (Object[] r : rows) {
            if (r[0] == null) {
                continue;
            }
            out.computeIfAbsent((Long) r[0], k -> new HashMap<>())
                    .computeIfAbsent((Long) r[1], k -> new HashMap<>())
                    .merge((AnalyzerConsumptionUsageType) r[2], ((Number) r[3]).longValue(), Long::sum);
        }
        return out;
    }

    /**
     * IDs of the department analyzers (retired ones too) that have not-deleted
     * events in the date range, for the given analyzers. An event matches when
     * its own analyzer or the current analyzer of its department analyzer is one
     * of them. A report uses them so that a retired department analyzer keeps its
     * past tasks.
     */
    public Set<Long> findDepartmentAnalyzerIdsWithEvents(Date from, Date to, Collection<Long> machineIds) {
        Set<Long> out = new HashSet<>();
        if (machineIds == null || machineIds.isEmpty()) {
            return out;
        }
        String jpql = "select d.id, count(e) "
                + " from AnalyzerEvent e join e.departmentAnalyzer d left join d.machine dm left join e.analyzer a "
                + " where e.retired = :ret "
                + " and e.eventAt between :fd and :td "
                + " and (dm.id in :mids or a.id in :mids) "
                + " group by d.id";
        Map<String, Object> params = new HashMap<>();
        params.put("ret", false);
        params.put("fd", from);
        params.put("td", to);
        params.put("mids", new ArrayList<>(machineIds));
        List<Object[]> rows = analyzerEventFacade.findAggregates(jpql, params, TemporalType.TIMESTAMP);
        if (rows == null) {
            throw new AnalyzerEventException("The analyzer events could not be loaded. Try again.");
        }
        for (Object[] r : rows) {
            if (r[0] != null) {
                out.add((Long) r[0]);
            }
        }
        return out;
    }

    /**
     * Not-deleted event counts for each analyzer and event type, in one query.
     * Key: analyzer ID. Department and analyzer are optional filters.
     */
    public Map<Long, AnalyzerEventCountRow> countEvents(Date from, Date to, Department department, Machine analyzer) {
        StringBuilder jpql = new StringBuilder("select e.analyzer.id, e.eventType, count(e) "
                + " from AnalyzerEvent e "
                + " where e.retired = :ret "
                + " and e.eventAt between :fd and :td ");
        Map<String, Object> params = new HashMap<>();
        params.put("ret", false);
        params.put("fd", from);
        params.put("td", to);
        if (department != null && department.getId() != null) {
            jpql.append(" and e.department.id = :depId ");
            params.put("depId", department.getId());
        }
        if (analyzer != null && analyzer.getId() != null) {
            jpql.append(" and e.analyzer.id = :anId ");
            params.put("anId", analyzer.getId());
        }
        jpql.append(" group by e.analyzer.id, e.eventType");
        Map<Long, AnalyzerEventCountRow> out = new LinkedHashMap<>();
        List<Object[]> rows = analyzerEventFacade.findAggregates(jpql.toString(), params, TemporalType.TIMESTAMP);
        if (rows == null) {
            // findAggregates returns null when the query fails. Never show that as zero events.
            throw new AnalyzerEventException("The analyzer event counts could not be loaded. Try again.");
        }
        if (rows.isEmpty()) {
            return out;
        }
        Map<Long, Map<AnalyzerConsumptionUsageType, Long>> byId = new HashMap<>();
        for (Object[] r : rows) {
            if (r[0] == null) {
                continue;
            }
            byId.computeIfAbsent((Long) r[0], k -> new HashMap<>())
                    .put((AnalyzerConsumptionUsageType) r[1], ((Number) r[2]).longValue());
        }
        if (byId.isEmpty()) {
            return out;
        }
        Map<String, Object> mp = new HashMap<>();
        mp.put("ids", new ArrayList<>(byId.keySet()));
        List<Machine> machines = machineFacade.findByJpql("select m from Machine m where m.id in :ids order by m.name", mp);
        // findByJpql returns an empty list when the query fails. There are events, so
        // an empty or short machine list is a failed lookup, not "no events".
        if (machines == null || machines.size() < byId.size()) {
            throw new AnalyzerEventException("The analyzer event counts could not be loaded. Try again.");
        }
        for (Machine m : machines) {
            AnalyzerEventCountRow row = new AnalyzerEventCountRow(m);
            for (Map.Entry<AnalyzerConsumptionUsageType, Long> c : byId.get(m.getId()).entrySet()) {
                row.setCount(c.getKey(), c.getValue());
            }
            out.put(m.getId(), row);
        }
        return out;
    }
    // </editor-fold>
}
