package com.divudi.bean.common;

import com.divudi.core.data.ApplicationErrorStatus;
import com.divudi.core.entity.ApplicationError;
import com.divudi.core.entity.Department;
import com.divudi.core.entity.WebUser;
import com.divudi.core.facade.ApplicationErrorFacade;
import com.divudi.core.util.JsfUtil;
import java.io.Serializable;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import javax.annotation.PostConstruct;
import javax.ejb.EJB;
import javax.faces.view.ViewScoped;
import javax.inject.Inject;
import javax.inject.Named;
import javax.persistence.TemporalType;

/**
 * Admin page to list and review saved application errors (issue #26396).
 * Every action checks the ErrorLog privilege on the server.
 */
@Named
@ViewScoped
public class ApplicationErrorController implements Serializable {

    private static final long serialVersionUID = 1L;
    static final String PRIVILEGE = "ErrorLog";
    static final int MAX_ROWS = 300;

    @EJB
    private ApplicationErrorFacade applicationErrorFacade;
    @Inject
    private WebUserController webUserController;

    private Date fromDate;
    private Date toDate;
    private WebUser user;
    private Department department;
    private String requestUri;
    private String exceptionType;
    /** ALL, YES or NO. */
    private String reported = "ALL";
    private ApplicationErrorStatus status;

    private List<ApplicationError> errors;
    private ApplicationError selected;
    private ApplicationErrorStatus selectedStatus;

    public ApplicationErrorController() {
        Calendar c = Calendar.getInstance();
        c.set(Calendar.HOUR_OF_DAY, 0);
        c.set(Calendar.MINUTE, 0);
        c.set(Calendar.SECOND, 0);
        c.set(Calendar.MILLISECOND, 0);
        c.add(Calendar.DAY_OF_MONTH, -7);
        fromDate = c.getTime();
        c.add(Calendar.DAY_OF_MONTH, 8);
        toDate = new Date(c.getTimeInMillis() - 1);
    }

    @PostConstruct
    public void init() {
        if (isAllowed()) {
            search();
        }
    }

    public String navigateToErrorLog() {
        if (!isAllowed()) {
            JsfUtil.addErrorMessage("You are not authorized to view the error log.");
            return null;
        }
        return "/admin/error_log?faces-redirect=true";
    }

    public boolean isAllowed() {
        return webUserController.hasPrivilege(PRIVILEGE);
    }

    public void search() {
        if (!isAllowed()) {
            JsfUtil.addErrorMessage("You are not authorized to view the error log.");
            return;
        }
        selected = null;
        Map<String, Object> m = new HashMap<>();
        StringBuilder j = new StringBuilder("select e from ApplicationError e where e.errorTime between :fd and :td");
        m.put("fd", fromDate);
        m.put("td", toDate);
        if (user != null) {
            j.append(" and e.webUser = :wu");
            m.put("wu", user);
        }
        if (department != null) {
            j.append(" and e.department = :dep");
            m.put("dep", department);
        }
        if (requestUri != null && !requestUri.trim().isEmpty()) {
            j.append(" and lower(e.requestUri) like :uri");
            m.put("uri", "%" + requestUri.trim().toLowerCase() + "%");
        }
        if (exceptionType != null && !exceptionType.trim().isEmpty()) {
            j.append(" and lower(e.exceptionType) like :et");
            m.put("et", "%" + exceptionType.trim().toLowerCase() + "%");
        }
        if ("YES".equals(reported)) {
            j.append(" and e.reportedByUser = true");
        } else if ("NO".equals(reported)) {
            j.append(" and e.reportedByUser = false");
        }
        if (status != null) {
            j.append(" and e.status = :st");
            m.put("st", status);
        }
        j.append(" order by e.errorTime desc");
        errors = applicationErrorFacade.findByJpql(j.toString(), m, TemporalType.TIMESTAMP, MAX_ROWS);
        if (errors == null) {
            errors = new ArrayList<>();
        }
    }

    public void select(ApplicationError e) {
        if (!isAllowed()) {
            JsfUtil.addErrorMessage("You are not authorized to view the error log.");
            return;
        }
        if (e == null || e.getId() == null) {
            return;
        }
        selected = applicationErrorFacade.find(e.getId());
        selectedStatus = selected != null ? selected.getStatus() : null;
    }

    public void saveStatus() {
        if (!isAllowed()) {
            JsfUtil.addErrorMessage("You are not authorized to change the error log.");
            return;
        }
        if (selected == null || selectedStatus == null) {
            JsfUtil.addErrorMessage("Select an error and a status first.");
            return;
        }
        if (selected.getId() == null) {
            return;
        }
        // Bulk update writes only the status column; the record is then re-read for the panel and the row
        applicationErrorFacade.updateStatus(selected.getId(), selectedStatus);
        ApplicationError fresh = applicationErrorFacade.findFresh(selected.getId());
        if (fresh == null) {
            JsfUtil.addErrorMessage("This error record no longer exists.");
            return;
        }
        selected = fresh;
        refreshErrorRow(fresh);
        JsfUtil.addSuccessMessage("Status saved.");
    }

    private void refreshErrorRow(ApplicationError updated) {
        if (errors == null || updated == null || updated.getId() == null) {
            return;
        }
        for (int i = 0; i < errors.size(); i++) {
            if (updated.getId().equals(errors.get(i).getId())) {
                errors.set(i, updated);
                return;
            }
        }
    }

    public ApplicationErrorStatus[] getStatuses() {
        return ApplicationErrorStatus.values();
    }

    public List<ApplicationError> getErrors() {
        return isAllowed() ? errors : null;
    }

    public ApplicationError getSelected() {
        return isAllowed() ? selected : null;
    }

    public Date getFromDate() {
        return fromDate;
    }

    public void setFromDate(Date fromDate) {
        this.fromDate = fromDate;
    }

    public Date getToDate() {
        return toDate;
    }

    public void setToDate(Date toDate) {
        this.toDate = toDate;
    }

    public WebUser getUser() {
        return user;
    }

    public void setUser(WebUser user) {
        this.user = user;
    }

    public Department getDepartment() {
        return department;
    }

    public void setDepartment(Department department) {
        this.department = department;
    }

    public String getRequestUri() {
        return requestUri;
    }

    public void setRequestUri(String requestUri) {
        this.requestUri = requestUri;
    }

    public String getExceptionType() {
        return exceptionType;
    }

    public void setExceptionType(String exceptionType) {
        this.exceptionType = exceptionType;
    }

    public String getReported() {
        return reported;
    }

    public void setReported(String reported) {
        this.reported = reported;
    }

    public ApplicationErrorStatus getStatus() {
        return status;
    }

    public void setStatus(ApplicationErrorStatus status) {
        this.status = status;
    }

    public ApplicationErrorStatus getSelectedStatus() {
        return selectedStatus;
    }

    public void setSelectedStatus(ApplicationErrorStatus selectedStatus) {
        this.selectedStatus = selectedStatus;
    }
}
