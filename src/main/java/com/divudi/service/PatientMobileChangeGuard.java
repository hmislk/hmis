package com.divudi.service;

import com.divudi.bean.common.SessionController;
import com.divudi.bean.common.WebUserController;
import com.divudi.core.data.Privileges;
import com.divudi.core.entity.AuditEvent;
import com.divudi.core.entity.Patient;
import com.divudi.core.entity.Person;
import com.divudi.core.entity.WebUser;
import com.divudi.core.util.CommonFunctions;
import com.divudi.service.otp.OtpCodeUtil;
import java.util.Arrays;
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
 * The guard is off when "Loyalty Points - Enabled" is off. It is active when the
 * patient has a balance above zero and the number differs from the saved number.
 * Numbers are compared in E.164 with default country +94, so 0 / 94 / 0094 / +94
 * forms of a Sri Lankan number are one number; any other number is compared by
 * its digits. Only the mobile field is guarded; {@code Person.phone} is not,
 * because the loyalty code goes to the mobile field.
 *
 * The facades of Patient and Person call {@link #beforeSave} and {@link #afterSave}
 * around each save, so every save path is covered. A refused change never throws
 * from a facade: the saved number is put back (on the person and on the derived
 * {@code patientMobileNumber}), the rest of the record is saved, a warning goes to
 * the log, an error message goes to the user when a screen is active, and the
 * refused attempt is audited. An allowed change is audited after the save. Each
 * audit row is written in its own transaction, and a failed audit write is logged
 * and never aborts the save.
 *
 * Privilege of the user: a session user needs the grant in the logged department
 * (like other privilege checks). An API user named with {@link #setActingUser}
 * counts with a grant in any department. A call with no user has no privilege.
 * An API call that must refuse the whole call uses {@link #restoreIfRefused} and
 * throws {@link PatientMobileChangeException}.
 */
@Stateless
public class PatientMobileChangeGuard {

    private static final Logger LOGGER = Logger.getLogger(PatientMobileChangeGuard.class.getName());

    public static final String PRIVILEGE = "LoyaltyPatientMobileChange";
    private static final List<String> DEFAULT_COUNTRY = Arrays.asList("+94");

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

    private static final String TX_KEY = PatientMobileChangeGuard.class.getName() + ".audited";

    @javax.annotation.Resource
    private javax.transaction.TransactionSynchronizationRegistry txRegistry;
    @PersistenceContext(unitName = "hmisPU")
    private EntityManager em;
    @EJB
    private LoyaltyPointService loyaltyPointService;
    @EJB
    private PatientMobileAuditWriter auditWriter;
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
     * After the save: writes the audit row of an allowed change.
     */
    public void afterSave(Pending pending) {
        if (pending == null) {
            return;
        }
        writeAudit("Mobile number changed, patient has loyalty points",
                pending.patientId, pending.oldMobile, pending.newMobile, pending.user);
    }

    /**
     * Before an API call saves the patient: if the change is refused, puts the saved number back,
     * audits the attempt and returns the refusal text. Returns null when the change is allowed.
     * The caller must then refuse the whole call.
     */
    public String restoreIfRefused(Patient patient) {
        if (patient == null || patient.getId() == null || patient.getPerson() == null) {
            return null;
        }
        return refusalAfterRestore(patient);
    }

    private String refusalAfterRestore(Patient patient) {
        boolean[] refused = new boolean[1];
        decide(patient, patient.getPerson().getMobile(), patient.getPerson(), patient, refused, false);
        return refused[0] ? REFUSAL : null;
    }

    private void writeAudit(String trigger, Long patientId, String oldMobile, String newMobile, WebUser user) {
        try {
            AuditEvent audit = new AuditEvent();
            audit.setEventDataTime(new Date());
            audit.setWebUserId(user == null ? null : user.getId());
            audit.setEntityType("Patient");
            audit.setEventTrigger(trigger);
            audit.setObjectId(patientId);
            audit.setBeforeJson(maskMobile(oldMobile));
            audit.setAfterJson(maskMobile(newMobile));
            audit.setEventStatus("Completed");
            saveAudit(audit);
        } catch (RuntimeException e) {
            LOGGER.log(Level.WARNING, "The audit row of a mobile number change of patient id " + patientId + " was not written.", e);
        }
    }

    private Pending decide(Patient patient, String newMobile, Person person, Patient entityPatient) {
        return decide(patient, newMobile, person, entityPatient, new boolean[1], true);
    }

    private Pending decide(Patient patient, String newMobile, Person person, Patient entityPatient, boolean[] refused, boolean forAudit) {
        if (!isEnabled()) {
            return null;
        }
        String saved = savedMobileOfPatient(patient.getId());
        if (sameNumber(saved, newMobile)) {
            repairDerivedNumber(patient, entityPatient, person);
            return null;
        }
        if (balanceOf(patient) <= 0) {
            return null;
        }
        if (!hasPrivilege()) {
            restore(entityPatient, person, saved);
            refused[0] = true;
            LOGGER.log(Level.WARNING, "Mobile number change refused for patient id {0}: the user has no privilege.", patient.getId());
            writeAudit("Patient mobile change refused", patient.getId(), saved, newMobile, currentUser());
            tellUser(REFUSAL);
            return null;
        }
        if (forAudit && !firstInTransaction(patient.getId() + "|" + keyOf(saved) + "|" + keyOf(newMobile))) {
            // The same change was already audited in this transaction (Person save, then Patient save).
            return null;
        }
        return new Pending(patient.getId(), saved, newMobile, currentUser());
    }

    private static String keyOf(String mobile) {
        String e164 = OtpCodeUtil.normalizeMobile(mobile, DEFAULT_COUNTRY);
        return e164 != null ? e164 : digitsOf(mobile);
    }

    /**
     * True the first time a key is seen in the current transaction. With no transaction it is always true.
     */
    boolean firstInTransaction(String key) {
        try {
            if (txRegistry == null || txRegistry.getTransactionStatus() != javax.transaction.Status.STATUS_ACTIVE) {
                return true;
            }
            @SuppressWarnings("unchecked")
            java.util.Set<String> seen = (java.util.Set<String>) txRegistry.getResource(TX_KEY);
            if (seen == null) {
                seen = new java.util.HashSet<>();
                txRegistry.putResource(TX_KEY, seen);
            }
            return seen.add(key);
        } catch (RuntimeException e) {
            return true;
        }
    }

    /**
     * After a refused Person save, the Patient still holds the new derived number. Resets it from the mobile.
     */
    private void repairDerivedNumber(Patient patient, Patient entityPatient, Person person) {
        if (entityPatient == null || person == null || entityPatient.getPatientMobileNumber() == null) {
            return;
        }
        Long derived = CommonFunctions.removeSpecialCharsInPhonenumber(person.getMobile());
        if (derived != null && !derived.equals(entityPatient.getPatientMobileNumber()) && balanceOf(patient) > 0) {
            entityPatient.setPatientMobileNumber(derived);
        }
    }

    private void restore(Patient patient, Person person, String savedMobile) {
        if (person != null) {
            person.setMobile(savedMobile);
        }
        if (patient != null) {
            patient.setPatientMobileNumber(CommonFunctions.removeSpecialCharsInPhonenumber(savedMobile));
        }
    }

    /**
     * For a screen: puts the saved number back when the change is refused, shows the message and
     * lets the rest of the save go on. An allowed change is left for the facade to audit.
     */
    public void applyRule(Patient patient) {
        restoreIfRefused(patient);
    }

    // The members below read the database, the session and the config. Tests replace them.
    void tellUser(String message) {
        try {
            FacesContext context = FacesContext.getCurrentInstance();
            if (context != null) {
                context.addMessage(null, new FacesMessage(FacesMessage.SEVERITY_ERROR, message, null));
                // The message must survive the redirect to the patient profile.
                context.getExternalContext().getFlash().setKeepMessages(true);
            }
        } catch (RuntimeException e) {
            LOGGER.log(Level.FINE, "No screen message for the refused mobile change.", e);
        }
    }

    void saveAudit(AuditEvent audit) {
        auditWriter.write(audit);
    }

    boolean isEnabled() {
        return loyaltyPointService.isEnabled();
    }

    /**
     * The balance, read with flush mode COMMIT. The standard balance query flushes the pending
     * (dirty) person to the database first, and then the saved mobile number would read as the new one.
     */
    long balanceOf(Patient patient) {
        List<Long> r = em.createQuery("select sum(e.points) from LoyaltyPointEntry e where e.patient.id=:pid", Long.class)
                .setFlushMode(FlushModeType.COMMIT)
                .setParameter("pid", patient.getId())
                .getResultList();
        return r.isEmpty() || r.get(0) == null ? 0L : r.get(0);
    }

    boolean hasPrivilege() {
        WebUser acting = ACTING_USER.get();
        if (acting != null) {
            return userHasPrivilege(acting);
        }
        return sessionHasPrivilege();
    }

    boolean sessionHasPrivilege() {
        try {
            return webUserController.hasPrivilege(PRIVILEGE);
        } catch (RuntimeException e) {
            // No web session (for example an API call): no user, no privilege.
            return false;
        }
    }

    WebUser currentUser() {
        WebUser acting = ACTING_USER.get();
        return acting != null ? acting : sessionUser();
    }

    WebUser sessionUser() {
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
     * Two numbers are the same when their E.164 forms (default country +94) are the same, so 0 / 94 /
     * 0094 / +94 forms of a Sri Lankan number are one number. A number that does not normalise is
     * compared by all its digits. Blank and null are the same.
     */
    static boolean sameNumber(String a, String b) {
        String na = OtpCodeUtil.normalizeMobile(a, DEFAULT_COUNTRY);
        String nb = OtpCodeUtil.normalizeMobile(b, DEFAULT_COUNTRY);
        if (na != null && nb != null) {
            return na.equals(nb);
        }
        return digitsOf(a).equals(digitsOf(b));
    }

    private static String digitsOf(String s) {
        return s == null ? "" : s.replaceAll("[^0-9]", "");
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
