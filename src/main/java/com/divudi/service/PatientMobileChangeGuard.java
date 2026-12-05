package com.divudi.service;

import com.divudi.bean.common.SessionController;
import com.divudi.bean.common.WebUserController;
import com.divudi.core.data.Privileges;
import com.divudi.core.entity.AuditEvent;
import com.divudi.core.entity.Patient;
import com.divudi.core.entity.Person;
import com.divudi.core.entity.WebUser;
import com.divudi.core.facade.AuditEventFacade;
import com.divudi.core.util.CommonFunctions;
import java.util.Date;
import java.util.List;
import java.util.logging.Level;
import java.util.logging.Logger;
import javax.ejb.EJB;
import javax.ejb.Stateless;
import javax.faces.application.FacesMessage;
import javax.faces.context.FacesContext;
import javax.inject.Inject;
import javax.persistence.EntityManager;
import javax.persistence.FlushModeType;
import javax.persistence.PersistenceContext;

/**
 * Guards the mobile number of a patient who has loyalty points (issue #25848).
 * The number is the target of the SMS code, so changing it needs the privilege
 * {@code LoyaltyPatientMobileChange}.
 *
 * The check is active only when the loyalty feature is on and the patient has a
 * balance above zero. The facades of Patient and Person call {@link #beforeSave}
 * and {@link #afterSave} around each save, so every save path is covered.
 *
 * A refused change never throws. The saved number is put back on the entity, the
 * rest of the record is saved, a warning goes to the log and (when a screen is
 * active) an error message goes to the user. An allowed change writes an audit
 * event after the save, in the same transaction. A call with no user (for example
 * an API call) has no privilege; an API call can name its user with
 * {@link #setActingUser}.
 */
@Stateless
public class PatientMobileChangeGuard {

    private static final Logger LOGGER = Logger.getLogger(PatientMobileChangeGuard.class.getName());

    public static final String PRIVILEGE = "LoyaltyPatientMobileChange";
    public static final String REFUSAL = "This patient has loyalty points. You need the privilege "
            + "\"Change mobile number of a patient with loyalty points\" to change the mobile number. "
            + "The saved mobile number was kept.";

    private static final ThreadLocal<WebUser> ACTING_USER = new ThreadLocal<>();

    /**
     * An allowed change that waits for its audit row after the save.
     */
    public static class Pending {

        final Long patientId;
        final String oldMobile;
        final String newMobile;
        final WebUser user;

        Pending(Long patientId, String oldMobile, String newMobile, WebUser user) {
            this.patientId = patientId;
            this.oldMobile = oldMobile;
            this.newMobile = newMobile;
            this.user = user;
        }
    }

    @PersistenceContext(unitName = "hmisPU")
    private EntityManager em;
    @EJB
    private LoyaltyPointService loyaltyPointService;
    @EJB
    private AuditEventFacade auditEventFacade;
    @Inject
    private WebUserController webUserController;
    @Inject
    private SessionController sessionController;

    /**
     * Names the user of an API call for the current thread. Call {@link #clearActingUser} in a finally block.
     */
    public static void setActingUser(WebUser user) {
        ACTING_USER.set(user);
    }

    public static void clearActingUser() {
        ACTING_USER.remove();
    }

    /**
     * Before a Patient is saved. A refused change is undone on the entity. Returns the audit
     * request for an allowed change, else null.
     */
    public Pending beforeSave(Patient patient) {
        if (patient == null || patient.getId() == null || patient.getPerson() == null) {
            return null;
        }
        return decide(patient, patient.getPerson().getMobile(), patient.getPerson(), patient);
    }

    /**
     * Before a Person is saved. Looks up the patient of the person; a person with no patient is ignored.
     */
    public Pending beforeSave(Person person) {
        if (person == null || person.getId() == null || !isEnabled()) {
            return null;
        }
        if (sameNumber(savedMobileOfPerson(person.getId()), person.getMobile())) {
            return null;
        }
        Patient patient = patientOfPerson(person.getId());
        if (patient == null) {
            return null;
        }
        return decide(patient, person.getMobile(), person, null);
    }

    /**
     * After the save, in the same transaction: writes the audit row of an allowed change.
     */
    public void afterSave(Pending pending) {
        if (pending == null) {
            return;
        }
        AuditEvent audit = new AuditEvent();
        audit.setEventDataTime(new Date());
        audit.setWebUserId(pending.user == null ? null : pending.user.getId());
        audit.setEntityType("Patient");
        audit.setEventTrigger("Mobile number changed, patient has loyalty points");
        audit.setObjectId(pending.patientId);
        audit.setBeforeJson(maskMobile(pending.oldMobile));
        audit.setAfterJson(maskMobile(pending.newMobile));
        audit.setEventStatus("Completed");
        saveAudit(audit);
    }

    /**
     * The refusal text if saving the patient now would be refused, else null. Writes nothing.
     */
    public String refusalFor(Patient patient) {
        if (patient == null || patient.getId() == null || patient.getPerson() == null) {
            return null;
        }
        if (!needsPrivilege(patient, patient.getPerson().getMobile())) {
            return null;
        }
        return hasPrivilege() ? null : REFUSAL;
    }

    /**
     * Puts the saved number back into the in-memory patient, after a refusal.
     */
    public void restoreSavedMobile(Patient patient) {
        if (patient == null || patient.getId() == null || patient.getPerson() == null) {
            return;
        }
        restore(patient, patient.getPerson(), savedMobileOfPatient(patient.getId()));
    }

    private Pending decide(Patient patient, String newMobile, Person person, Patient entityPatient) {
        if (!isEnabled()) {
            return null;
        }
        String saved = savedMobileOfPatient(patient.getId());
        if (sameNumber(saved, newMobile)) {
            return null;
        }
        if (balanceOf(patient) <= 0) {
            return null;
        }
        if (!hasPrivilege()) {
            restore(entityPatient, person, saved);
            LOGGER.log(Level.WARNING, "Mobile number change refused for patient id {0}: the user has no privilege.", patient.getId());
            tellUser(REFUSAL);
            return null;
        }
        return new Pending(patient.getId(), saved, newMobile, currentUser());
    }

    private void restore(Patient patient, Person person, String savedMobile) {
        if (person != null) {
            person.setMobile(savedMobile);
        }
        if (patient != null) {
            patient.setPatientMobileNumber(CommonFunctions.removeSpecialCharsInPhonenumber(savedMobile));
        }
    }

    private boolean needsPrivilege(Patient patient, String newMobile) {
        if (!isEnabled()) {
            return false;
        }
        if (sameNumber(savedMobileOfPatient(patient.getId()), newMobile)) {
            return false;
        }
        return balanceOf(patient) > 0;
    }

    // The members below read the database, the session and the config. Tests replace them.
    void tellUser(String message) {
        try {
            FacesContext context = FacesContext.getCurrentInstance();
            if (context != null) {
                context.addMessage(null, new FacesMessage(FacesMessage.SEVERITY_ERROR, message, null));
            }
        } catch (RuntimeException e) {
            LOGGER.log(Level.FINE, "No screen message for the refused mobile change.", e);
        }
    }

    void saveAudit(AuditEvent audit) {
        auditEventFacade.create(audit);
    }

    boolean isEnabled() {
        return loyaltyPointService.isEnabled();
    }

    long balanceOf(Patient patient) {
        return loyaltyPointService.balanceOf(patient);
    }

    boolean hasPrivilege() {
        WebUser acting = ACTING_USER.get();
        if (acting != null) {
            return userHasPrivilege(acting);
        }
        try {
            return webUserController.hasPrivilege(PRIVILEGE);
        } catch (RuntimeException e) {
            // No web session (for example an API call): no user, no privilege.
            return false;
        }
    }

    WebUser currentUser() {
        WebUser acting = ACTING_USER.get();
        if (acting != null) {
            return acting;
        }
        try {
            return sessionController.getLoggedUser();
        } catch (RuntimeException e) {
            return null;
        }
    }

    boolean userHasPrivilege(WebUser user) {
        if (user == null || user.getId() == null) {
            return false;
        }
        List<Long> r = em.createQuery("select count(w) from WebUserPrivilege w where w.webUser.id=:uid "
                + "and w.privilege=:pr and w.retired=false", Long.class)
                .setFlushMode(FlushModeType.COMMIT)
                .setParameter("uid", user.getId())
                .setParameter("pr", Privileges.LoyaltyPatientMobileChange)
                .getResultList();
        return !r.isEmpty() && r.get(0) != null && r.get(0) > 0;
    }

    String savedMobileOfPatient(Long patientId) {
        List<String> r = em.createQuery("select p.person.mobile from Patient p where p.id=:id", String.class)
                .setFlushMode(FlushModeType.COMMIT)
                .setParameter("id", patientId)
                .setMaxResults(1)
                .getResultList();
        return r.isEmpty() ? null : r.get(0);
    }

    String savedMobileOfPerson(Long personId) {
        List<String> r = em.createQuery("select p.mobile from Person p where p.id=:id", String.class)
                .setFlushMode(FlushModeType.COMMIT)
                .setParameter("id", personId)
                .setMaxResults(1)
                .getResultList();
        return r.isEmpty() ? null : r.get(0);
    }

    Patient patientOfPerson(Long personId) {
        List<Patient> r = em.createQuery("select p from Patient p where p.person.id=:pid", Patient.class)
                .setFlushMode(FlushModeType.COMMIT)
                .setParameter("pid", personId)
                .setMaxResults(1)
                .getResultList();
        return r.isEmpty() ? null : r.get(0);
    }

    /**
     * Two numbers are the same when their last 9 digits are the same, so 07X, 7X, 947X and +947X
     * are one number. Blank and null are the same.
     */
    static boolean sameNumber(String a, String b) {
        return lastNineDigits(a).equals(lastNineDigits(b));
    }

    private static String digitsOf(String s) {
        return s == null ? "" : s.replaceAll("[^0-9]", "");
    }

    private static String lastNineDigits(String s) {
        String d = digitsOf(s);
        return d.length() > 9 ? d.substring(d.length() - 9) : d;
    }

    /**
     * Masks every digit except the last 3. A number with 3 digits or fewer shows only stars.
     */
    static String maskMobile(String s) {
        String d = digitsOf(s);
        if (d.isEmpty()) {
            return "";
        }
        int keep = d.length() > 3 ? 3 : 0;
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < d.length() - keep; i++) {
            sb.append('*');
        }
        sb.append(d.substring(d.length() - keep));
        return sb.toString();
    }
}
