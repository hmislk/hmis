package com.divudi.service;

import com.divudi.bean.inward.AdmissionStateMessages;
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
                    "select pe.paymentFinalized, fb.createdAt, p.name, u.name,"
                    + " parent.paymentFinalized, pfb.createdAt, pp.name, pu.name, parent.bhtNo"
                    + " from PatientEncounter pe left join pe.finalBill fb"
                    + " left join fb.creater u left join u.webUserPerson p"
                    + " left join pe.parentEncounter parent"
                    + " left join parent.finalBill pfb left join pfb.creater pu left join pu.webUserPerson pp"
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
            if (Boolean.TRUE.equals(r[4])) {
                String motherUser = AdmissionStateMessages.preferName((String) r[6], (String) r[7]);
                JsfUtil.addErrorMessage(AdmissionStateMessages.motherFinalBillSaved(
                        (String) r[8], motherUser, (Date) r[5], step));
                return true;
            }
            return false;
        }
        String who = AdmissionStateMessages.preferName((String) r[2], (String) r[3]);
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
