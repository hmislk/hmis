package com.divudi.service;

import com.divudi.core.entity.PatientEncounter;
import com.divudi.core.facade.PatientEncounterFacade;
import com.divudi.core.util.JsfUtil;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import javax.ejb.EJB;
import javax.ejb.Stateless;
import javax.persistence.TemporalType;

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
     * Refuses a step that changes rooms when the final bill is saved.
     *
     * @param step what the user tried, for example "change the room"
     * @return true, after showing the error, when the step is refused
     */
    public boolean refuseAfterFinalBill(PatientEncounter encounter, String step) {
        if (encounter == null || encounter.getId() == null) {
            return false;
        }
        Map<String, Object> params = new HashMap<>();
        params.put("id", encounter.getId());
        List<Object[]> rows = patientEncounterFacade.findRawResultsByJpql(
                "select pe.paymentFinalized, fb.createdAt, p.name, u.name"
                + " from PatientEncounter pe left join pe.finalBill fb"
                + " left join fb.creater u left join u.webUserPerson p"
                + " where pe.id = :id", params, TemporalType.TIMESTAMP);
        if (rows == null || rows.isEmpty() || !Boolean.TRUE.equals(rows.get(0)[0])) {
            return false;
        }
        Object[] r = rows.get(0);
        String who = r[2] != null ? (String) r[2] : (String) r[3];
        JsfUtil.addErrorMessage(message(who, (Date) r[1], step));
        return true;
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
