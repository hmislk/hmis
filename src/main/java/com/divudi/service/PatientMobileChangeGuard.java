package com.divudi.service;

import com.divudi.bean.common.SessionController;
import com.divudi.bean.common.WebUserController;
import com.divudi.core.entity.Patient;
import com.divudi.core.entity.Person;
import com.divudi.core.entity.WebUser;
import java.util.List;
import javax.ejb.EJB;
import javax.ejb.Stateless;
import javax.inject.Inject;
import javax.persistence.EntityManager;
import javax.persistence.PersistenceContext;

/**
 * Guards the mobile number of a patient who has loyalty points (issue #25848).
 * The number is the target of the SMS code, so changing it needs the privilege
 * {@code LoyaltyPatientMobileChange}. Every allowed change is written to the audit log
 * with both numbers masked except the last 3 digits.
 *
 * The check is active only when the loyalty feature is on and the patient has a
 * balance above zero. The facades of Patient and Person call it before each save,
 * so every save path is covered. A call with no logged user (for example an API
 * call) has no privilege and is refused.
 */
@Stateless
public class PatientMobileChangeGuard {

    public static final String PRIVILEGE = "LoyaltyPatientMobileChange";
    public static final String REFUSAL = "This patient has loyalty points. You need the privilege "
            + "\"Change mobile number of a patient with loyalty points\" to change the mobile number.";

    @PersistenceContext(unitName = "hmisPU")
    private EntityManager em;
    @EJB
    private LoyaltyPointService loyaltyPointService;
    @EJB
    private AuditService auditService;
    @Inject
    private WebUserController webUserController;
    @Inject
    private SessionController sessionController;

    /**
     * Before a Patient is saved. Throws when the change is refused; writes the audit row when allowed.
     */
    public void checkAndAudit(Patient patient) {
        if (patient == null || patient.getId() == null || patient.getPerson() == null) {
            return;
        }
        checkAndAudit(patient, patient.getId(), patient.getPerson().getMobile());
    }

    /**
     * Before a Person is saved. Looks up the patient of the person; a person with no patient is ignored.
     */
    public void checkAndAudit(Person person) {
        if (person == null || person.getId() == null || !isEnabled()) {
            return;
        }
        if (sameNumber(savedMobileOfPerson(person.getId()), person.getMobile())) {
            return;
        }
        Patient patient = patientOfPerson(person.getId());
        if (patient == null) {
            return;
        }
        checkAndAudit(patient, patient.getId(), person.getMobile());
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
        patient.setMobileNumberStringTransient(savedMobileOfPatient(patient.getId()));
    }

    private void checkAndAudit(Patient patient, Long patientId, String newMobile) {
        if (!needsPrivilege(patient, newMobile)) {
            return;
        }
        if (!hasPrivilege()) {
            throw new PatientMobileChangeException(REFUSAL);
        }
        String oldMobile = savedMobileOfPatient(patientId);
        auditChange(patientId, oldMobile, newMobile);
    }

    private boolean needsPrivilege(Patient patient, String newMobile) {
        if (!isEnabled()) {
            return false;
        }
        String saved = savedMobileOfPatient(patient.getId());
        if (sameNumber(saved, newMobile)) {
            return false;
        }
        return balanceOf(patient) > 0;
    }

    void auditChange(Long patientId, String oldMobile, String newMobile) {
        WebUser user = currentUser();
        auditService.logAudit(maskMobile(oldMobile), maskMobile(newMobile), user,
                "Patient", "Mobile number changed, patient has loyalty points", patientId);
    }

    // The members below read the database, the session and the config. Tests replace them.
    boolean isEnabled() {
        return loyaltyPointService.isEnabled();
    }

    long balanceOf(Patient patient) {
        return loyaltyPointService.balanceOf(patient);
    }

    boolean hasPrivilege() {
        try {
            return webUserController.hasPrivilege(PRIVILEGE);
        } catch (RuntimeException e) {
            // No web session (for example an API call): no user, no privilege.
            return false;
        }
    }

    WebUser currentUser() {
        try {
            return sessionController.getLoggedUser();
        } catch (RuntimeException e) {
            return null;
        }
    }

    String savedMobileOfPatient(Long patientId) {
        List<String> r = em.createQuery("select p.person.mobile from Patient p where p.id=:id", String.class)
                .setParameter("id", patientId)
                .setMaxResults(1)
                .getResultList();
        return r.isEmpty() ? null : r.get(0);
    }

    String savedMobileOfPerson(Long personId) {
        List<String> r = em.createQuery("select p.mobile from Person p where p.id=:id", String.class)
                .setParameter("id", personId)
                .setMaxResults(1)
                .getResultList();
        return r.isEmpty() ? null : r.get(0);
    }

    Patient patientOfPerson(Long personId) {
        List<Patient> r = em.createQuery("select p from Patient p where p.person.id=:pid", Patient.class)
                .setParameter("pid", personId)
                .setMaxResults(1)
                .getResultList();
        return r.isEmpty() ? null : r.get(0);
    }

    /**
     * Two numbers are the same when their digits are the same. Blank and null are the same.
     */
    static boolean sameNumber(String a, String b) {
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
