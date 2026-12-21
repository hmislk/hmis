package com.divudi.bean.clientportal;

import com.divudi.core.entity.Institution;
import com.divudi.core.entity.Patient;
import com.divudi.core.facade.PatientFacade;
import com.divudi.core.facade.InstitutionFacade;
import java.io.Serializable;
import java.util.HashMap;
import java.util.Map;
import javax.ejb.EJB;
import javax.faces.view.ViewScoped;
import javax.inject.Inject;
import javax.inject.Named;

@Named
@ViewScoped
public class ClientPortalHomeController implements Serializable {

    @Inject
    private ClientPortalSessionController clientPortalSessionController;
    @EJB
    private InstitutionFacade institutionFacade;
    @EJB
    private PatientFacade patientFacade;

    private Institution institution;
    private String phn;
    private boolean phnLoaded;

    public Institution getInstitution() {
        if (institution == null) {
            institution = institutionFacade.findDefaultInstitution();
        }
        return institution;
    }

    /** PHN of the patient of the logged-in account; shown while the registration waits for approval. */
    public String getPhn() {
        if (!phnLoaded) {
            phnLoaded = true;
            if (clientPortalSessionController.isLoggedIn()
                    && clientPortalSessionController.getLoggedInAccount().getPerson() != null) {
                Map<String, Object> params = new HashMap<>();
                params.put("pid", clientPortalSessionController.getLoggedInAccount().getPerson().getId());
                Patient patient = patientFacade.findFirstByJpql(
                        "select p from Patient p where p.retired=false and p.person.id=:pid order by p.id", params);
                phn = patient == null ? null : patient.getPhn();
            }
        }
        return phn;
    }

    public String logout() {
        clientPortalSessionController.logout();
        return "/client_portal/login?faces-redirect=true";
    }
}
