package com.divudi.bean.common;

import java.io.Serializable;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import javax.enterprise.context.RequestScoped;
import javax.faces.context.FacesContext;
import javax.inject.Inject;
import javax.inject.Named;
import javax.ejb.EJB;
import javax.servlet.http.HttpServletRequest;
import java.util.Date;
import java.util.logging.Level;
import java.util.logging.Logger;
import com.divudi.core.entity.AppEmail;
import com.divudi.core.entity.ApplicationError;
import com.divudi.ejb.EmailManagerEjb;
import com.divudi.core.entity.WebUser;
import com.divudi.core.util.CommonFunctions;
import com.divudi.service.ApplicationErrorService;

/**
 * Error Handler Bean
 * Created with assistance from ChatGPT by Dr M H B Ariyaratne
 */
@Named
@RequestScoped
public class ErrorHandler implements Serializable {
    
    private static final Logger LOGGER = Logger.getLogger(ErrorHandler.class.getName());

    @EJB
    private ApplicationErrorService applicationErrorService;
    @EJB
    private EmailManagerEjb emailManagerEjb;
    @Inject
    private SessionController sessionController;

    private final LocalDateTime errorTime;
    private boolean saveAttempted = false;
    private String referenceNo;
    private String userNote;
    private String reportMessage;
    private boolean reported;

    private static final java.util.regex.Pattern REFERENCE_PATTERN
            = java.util.regex.Pattern.compile("ERR-\\d{4}-\\d{1,12}");
    private static final String REFERENCE_PARAM = "errRef";
    
    public ErrorHandler() {
        this.errorTime = LocalDateTime.now();
    }

    public String getStatusCode() {
        Object code = FacesContext.getCurrentInstance().getExternalContext()
                .getRequestMap().get("javax.servlet.error.status_code");
        return code != null ? code.toString() : "N/A";
    }

    public String getExceptionType() {
        Object type = FacesContext.getCurrentInstance().getExternalContext()
                .getRequestMap().get("javax.servlet.error.exception_type");
        return type != null ? type.toString() : "N/A";
    }

    public String getMessage() {
        Object msg = FacesContext.getCurrentInstance().getExternalContext()
                .getRequestMap().get("javax.servlet.error.message");
        return msg != null ? msg.toString() : "N/A";
    }

    public String getRequestURI() {
        Object uri = FacesContext.getCurrentInstance().getExternalContext()
                .getRequestMap().get("javax.servlet.error.request_uri");
        return uri != null ? uri.toString() : "N/A";
    }

    public String getException() {
        Throwable t = (Throwable) FacesContext.getCurrentInstance().getExternalContext()
                .getRequestMap().get("javax.servlet.error.exception");
        return t != null ? t.toString() : "N/A";
    }

    /**
     * True when the error page is shown because the server could not restore
     * the view (the session ended). The container may pass a wrapper exception
     * to the error page, so the cause chain is checked too.
     */
    public boolean isViewExpired() {
        FacesContext fc = FacesContext.getCurrentInstance();
        if (fc == null) {
            return false;
        }
        Object o = fc.getExternalContext().getRequestMap().get("javax.servlet.error.exception");
        int depth = 0;
        Throwable t = o instanceof Throwable ? (Throwable) o : null;
        while (t != null && depth++ < 20) {
            if (t instanceof javax.faces.application.ViewExpiredException) {
                return true;
            }
            t = t.getCause() == t ? null : t.getCause();
        }
        return false;
    }

    public String getStackTrace() {
        Throwable t = (Throwable) FacesContext.getCurrentInstance().getExternalContext()
                .getRequestMap().get("javax.servlet.error.exception");
        if (t == null) {
            return "N/A";
        }
        StringBuilder sb = new StringBuilder();
        appendStackTrace(t, sb);
        return sb.toString();
    }

    /**
     * Saves the error once per request and returns its reference number, or
     * null when the save failed. Never throws.
     */
    public String getReferenceNo() {
        if (saveAttempted) {
            return referenceNo;
        }
        saveAttempted = true;
        try {
            FacesContext fc = FacesContext.getCurrentInstance();
            if (fc == null) {
                return null;
            }
            java.util.Map<String, Object> req = fc.getExternalContext().getRequestMap();
            Throwable t = (Throwable) req.get("javax.servlet.error.exception");
            Object code = req.get("javax.servlet.error.status_code");
            if (t == null && code == null) {
                // Report Error postback: no error attributes, so reuse the posted reference; never save a row here
                String posted = fc.getExternalContext().getRequestParameterMap().get(REFERENCE_PARAM);
                if (posted != null && REFERENCE_PATTERN.matcher(posted.trim()).matches()) {
                    referenceNo = posted.trim();
                    return referenceNo;
                }
                return null; // no error in this request: nothing to save
            }
            Object uri = req.get("javax.servlet.error.request_uri");
            Object msg = req.get("javax.servlet.error.message");

            ApplicationError e = new ApplicationError();
            e.setErrorTime(new Date());
            e.setRequestUri(uri != null ? uri.toString() : null);
            e.setStatusCode(code != null ? code.toString() : null);
            e.setExceptionType(t != null ? t.getClass().getName() : exceptionTypeFromRequest(req));
            e.setMessage(t != null && t.getMessage() != null ? t.getMessage() : (msg != null ? msg.toString() : null));
            if (t != null) {
                StringBuilder sb = new StringBuilder();
                appendRawStackTrace(t, sb);
                e.setStackTrace(sb.toString());
            }
            Object request = fc.getExternalContext().getRequest();
            if (request instanceof HttpServletRequest) {
                e.setUserAgent(((HttpServletRequest) request).getHeader("User-Agent"));
            }
            if (fc.getExternalContext().getSession(false) != null && sessionController != null) {
                e.setWebUser(sessionController.getLoggedUser());
                if (e.getWebUser() != null) {
                    e.setDepartment(sessionController.getDepartment());
                    e.setInstitution(sessionController.getInstitution());
                }
            }
            LOGGER.log(Level.SEVERE, "Application error at " + e.getRequestUri(), t);
            referenceNo = applicationErrorService.saveError(e);
            rememberReference(fc, referenceNo);
        } catch (Throwable ex) {
            try {
                LOGGER.log(Level.WARNING, "Could not prepare application error for saving", ex);
            } catch (Throwable ignored) {
                // the error page must still show
            }
            referenceNo = null;
        }
        return referenceNo;
    }

    /** Binds the reference number to the HTTP session so only this session can report it. Never throws. */
    private void rememberReference(FacesContext fc, String ref) {
        try {
            if (ref != null) {
                ApplicationErrorService.addSessionRef(fc.getExternalContext().getSessionMap(), ref);
            }
        } catch (Throwable ex) {
            // the error page must still show
        }
    }

    private boolean sessionOwnsReference(String ref) {
        try {
            FacesContext fc = FacesContext.getCurrentInstance();
            return fc != null && fc.getExternalContext().getSession(false) != null
                    && ApplicationErrorService.sessionHasRef(fc.getExternalContext().getSessionMap(), ref);
        } catch (Throwable ex) {
            return false;
        }
    }

    /** Report Error button: marks the saved error as reported, with the optional note. Never throws. */
    public void report() {
        try {
            String ref = getReferenceNo();
            WebUser user = null;
            FacesContext fc = FacesContext.getCurrentInstance();
            if (fc != null && fc.getExternalContext().getSession(false) != null && sessionController != null) {
                user = sessionController.getLoggedUser();
            }
            if (ref == null || !sessionOwnsReference(ref)) {
                reportMessage = "Could not send the report. Please give the reference number to support.";
                return;
            }
            ApplicationErrorService.ReportResult result = applicationErrorService.reportError(ref, userNote, user);
            if (result == ApplicationErrorService.ReportResult.REPORTED) {
                reported = true;
                reportMessage = "Thank you. Your report for " + ref + " was sent to support.";
                try {
                    AppEmail email = applicationErrorService.queueSupportEmail(ref);
                    if (email != null) {
                        emailManagerEjb.sendAppEmailAsync(email);
                    }
                } catch (Throwable emailFailure) {
                    // the report is already saved; an email failure must not change its result
                    LOGGER.log(Level.WARNING, "Support email for an error report failed", emailFailure);
                }
            } else if (result == ApplicationErrorService.ReportResult.ALREADY_REPORTED) {
                reportMessage = "This error was already reported.";
            } else {
                reportMessage = "Could not send the report. Please give the reference number to support.";
            }
        } catch (Throwable t) {
            reportMessage = "Could not send the report. Please give the reference number to support.";
        }
    }

    public String getUserNote() {
        return userNote;
    }

    public void setUserNote(String userNote) {
        this.userNote = userNote;
    }

    public String getReportMessage() {
        return reportMessage;
    }

    public boolean isReported() {
        return reported;
    }

    private String exceptionTypeFromRequest(java.util.Map<String, Object> req) {
        Object type = req.get("javax.servlet.error.exception_type");
        return type != null ? type.toString() : null;
    }

    /** Raw (not HTML-escaped) text for the database; escape only when shown. */
    private void appendRawStackTrace(Throwable t, StringBuilder sb) {
        sb.append(t.getClass().getName()).append(": ").append(t.getMessage()).append("\n");
        for (StackTraceElement element : t.getStackTrace()) {
            sb.append("    at ").append(element.toString()).append("\n");
        }
        Throwable cause = t.getCause();
        if (cause != null && cause != t) {
            sb.append("Caused by: ");
            appendRawStackTrace(cause, sb);
        }
    }

    private void appendStackTrace(Throwable t, StringBuilder sb) {
        // Append the main exception class and message
        sb.append(t.getClass().getName())
          .append(": ")
          .append(CommonFunctions.escapeHtml(t.getMessage()))
          .append("\n");

        // Append stack trace elements
        for (StackTraceElement element : t.getStackTrace()) {
            sb.append("    at ")
              .append(CommonFunctions.escapeHtml(element.toString()))
              .append("\n");
        }

        // Append cause if present
        Throwable cause = t.getCause();
        if (cause != null && cause != t) {
            sb.append("Caused by: ");
            appendStackTrace(cause, sb);
        }
    }
    
    public String getErrorTime() {
        DateTimeFormatter formatter = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");
        return errorTime.format(formatter);
    }
    
    public String getErrorTimeWithTimezone() {
        DateTimeFormatter formatter = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");
        return errorTime.format(formatter) + " (Server Time)";
    }

}
