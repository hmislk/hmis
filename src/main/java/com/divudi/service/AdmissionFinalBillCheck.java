package com.divudi.service;

import com.divudi.core.entity.PatientEncounter;
import com.divudi.core.facade.PatientEncounterFacade;
import com.divudi.core.util.JsfUtil;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.logging.Level;
import java.util.logging.Logger;
import javax.ejb.EJB;
import javax.ejb.Stateless;
import javax.ejb.TransactionAttribute;
import javax.ejb.TransactionAttributeType;

/**
 * Reads the latest database state of an admission to find out whether its
 * final bill is saved. A page's copy of the admission can predate the final
 * bill, so it is not used (issue #26407).
 */
@Stateless
public class AdmissionFinalBillCheck {

    private static final String TIME_FORMAT = "dd MMM yyyy HH:mm";

    @EJB
    private PatientEncounterFacade patientEncounterFacade;

    /**
     * Refuses a step that changes rooms when the final bill is saved, or when
     * the state of the admission cannot be read. It runs outside a transaction,
     * so a failed query does not mark one of this method for rollback.
     *
     * @param step what the user tried, for example "change the room"
     * @return true, after showing the error, when the step is refused
     */
    @TransactionAttribute(TransactionAttributeType.NOT_SUPPORTED)
    public boolean refuseAfterFinalBill(PatientEncounter encounter, String step) {
        if (encounter == null || encounter.getId() == null) {
            return false;
        }
        Map<String, Object> params = new HashMap<>();
        params.put("id", encounter.getId());
        Object[] r = null;
        try {
            List<?> rows = patientEncounterFacade.findLightsByJpqlStrict(
                    "select pe.paymentFinalized, fb.createdAt, p.name, u.name"
                    + " from PatientEncounter pe left join pe.finalBill fb"
                    + " left join fb.creater u left join u.webUserPerson p"
                    + " where pe.id = :id", params);
            if (!rows.isEmpty()) {
                r = (Object[]) rows.get(0);
            }
        } catch (RuntimeException e) {
            Logger.getLogger(AdmissionFinalBillCheck.class.getName()).log(Level.SEVERE, "Final bill lookup failed", e);
        }
        if (r == null) {
            JsfUtil.addErrorMessage(checkFailedMessage(step));
            return true;
        }
        if (!Boolean.TRUE.equals(r[0])) {
            return false;
        }
        String who = r[2] != null ? (String) r[2] : (String) r[3];
        JsfUtil.addErrorMessage(message(who, (Date) r[1], step));
        return true;
    }

    public static String checkFailedMessage(String step) {
        return "The system could not check the final bill for this patient, so you cannot " + step + " now. Try again.";
    }

    public static String message(String userName, Date savedAt, String step) {
        StringBuilder sb = new StringBuilder("The final bill for this patient was saved");
        if (userName != null && !userName.trim().isEmpty()) {
            sb.append(" by ").append(userName.trim());
        }
        if (savedAt != null) {
            sb.append(" at ").append(new SimpleDateFormat(TIME_FORMAT).format(savedAt));
        }
        return sb.append(". You cannot ").append(step).append(".").toString();
    }
}
