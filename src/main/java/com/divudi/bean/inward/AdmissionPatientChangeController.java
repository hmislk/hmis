/*
 * Open Hospital Management Information System
 *
 * Dr M H B Ariyaratne
 * Acting Consultant (Health Informatics)
 * (94) 71 5812399
 */
package com.divudi.bean.inward;

import com.divudi.bean.common.ControllerWithPatient;
import com.divudi.bean.common.SessionController;
import com.divudi.core.entity.Institution;
import com.divudi.core.data.PaymentMethod;
import com.divudi.core.data.Sex;
import com.divudi.core.data.Title;
import com.divudi.core.entity.Patient;
import com.divudi.core.entity.Person;
import com.divudi.core.entity.inward.Admission;
import com.divudi.core.facade.AdmissionFacade;
import com.divudi.core.facade.PatientFacade;
import com.divudi.core.facade.PersonFacade;
import com.divudi.core.util.JsfUtil;
import com.divudi.core.data.clinical.ClinicalFindingValueType;
import com.divudi.core.entity.clinical.ClinicalFindingValue;
import com.divudi.core.facade.ClinicalFindingValueFacade;
import com.divudi.service.AuditService;
import java.io.Serializable;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.logging.Level;
import java.util.logging.Logger;
import com.divudi.core.entity.WebUser;
import javax.ejb.EJB;
import javax.enterprise.context.SessionScoped;
import javax.faces.context.FacesContext;
import javax.inject.Inject;
import javax.inject.Named;

/**
 * Controller for changing the patient associated with an admission
 *
 * @author Dr. M. H. B. Ariyaratne, MBBS, MSc, MD(Health Informatics)
 * Acting Consultant (Health Informatics)
 */
@Named
@SessionScoped
public class AdmissionPatientChangeController implements Serializable, ControllerWithPatient {

    private static final long serialVersionUID = 1L;
    private static final Logger logger = Logger.getLogger(AdmissionPatientChangeController.class.getName());

    // <editor-fold defaultstate="collapsed" desc="Controller">
    @Inject
    SessionController sessionController;
    @Inject
    com.divudi.bean.common.PatientController patientController;
    @Inject
    AdmissionController admissionController;
    // </editor-fold>

    // <editor-fold defaultstate="collapsed" desc="EJBs">
    @EJB
    private AdmissionFacade admissionFacade;
    @EJB
    private PersonFacade personFacade;
    @EJB
    private PatientFacade patientFacade;
    @EJB
    private AuditService auditService;
    // </editor-fold>

    // <editor-fold defaultstate="collapsed" desc="Variables">
    private Admission current;
    private Patient originalPatient;
    private Patient newPatient;
    private boolean patientDetailsEditable;
    private PaymentMethod paymentMethod;
    private String selectText = "";
    private boolean showConfirmation;
    private List<ClinicalFindingValue> patientAllergies;
    private ClinicalFindingValue currentPatientAllergy;
    // Saved allergies the user removed on the page. They are retired only at confirm.
    private List<ClinicalFindingValue> removedPatientAllergies = new ArrayList<>();
    private Institution institution;
    // </editor-fold>

    // <editor-fold defaultstate="collapsed" desc="Functions">

    /**
     * Navigate to the Change Patient for Admission page with no pre-selected
     * admission (user must search and pick one on the page).
     */
    public String navigateToChangeAdmissionPatient() {
        prepareForNew();
        return "/inward/inward_change_patient?faces-redirect=true";
    }

    /**
     * Navigate to the Change Patient page with the admission already loaded
     * from the Admission Profile context. Skips the admission-search step so
     * the user goes straight to selecting the new patient.
     */
    public String navigateToChangeAdmissionPatientFromProfile() {
        prepareForNew();
        current = admissionController.getCurrent();
        if (current != null) {
            // Keep loadAdmission()'s messages across the redirect below, or they never show.
            FacesContext.getCurrentInstance().getExternalContext().getFlash().setKeepMessages(true);
            loadAdmission();
        }
        return "/inward/inward_change_patient?faces-redirect=true";
    }

    /**
     * Auto-complete method for searching admissions
     */
    public List<Admission> completeAdmission(String query) {
        List<Admission> suggestions;
        String sql;
        HashMap h = new HashMap();

        if (query == null) {
            suggestions = new ArrayList<>();
        } else {
            sql = "select c from Admission c "
                    + " where c.retired=false "
                    + " and c.discharged=false "
                    + " and (upper(c.bhtNo) like :qLike "
                    + " or upper(c.patient.person.name) like :qLike "
                    + " or upper(c.patient.phn) = :qExact )"
                    + " order by c.bhtNo";

            h.put("qLike", "%" + query.toUpperCase() + "%");
            h.put("qExact", query.toUpperCase());
            suggestions = admissionFacade.findByJpql(sql, h, 20);
        }
        return suggestions;
    }

    public List<Admission> completeAdmissionByInstitution(String query) {
        return admissionController.completePatientNotFinalizedByInstitution(query, institution);
    }

    public void onInstitutionChange() {
        current = null;
    }

    public Institution getInstitution() {
        return institution;
    }

    public void setInstitution(Institution institution) {
        this.institution = institution;
    }

    /**
     * Load the selected admission and display current patient details
     */
    public void loadAdmission() {
        if (current == null) {
            JsfUtil.addErrorMessage("Please select an admission");
            return;
        }

        // Store the original patient
        originalPatient = current.getPatient();
        if (originalPatient == null) {
            JsfUtil.addErrorMessage("The selected admission has no patient");
            return;
        }

        // Initialize new patient as null (will be selected by user)
        newPatient = null;
        clearAllergyState();
        patientDetailsEditable = true;
        showConfirmation = false;

        JsfUtil.addSuccessMessage("Admission loaded. Current patient: " + originalPatient.getPerson().getName());
    }

    /**
     * Always take the original patient from the selected admission. The user
     * can load one admission, then pick another without pressing Load, so a
     * value kept from an earlier load can be stale. Call this before the new
     * patient is assigned to the admission.
     *
     * @return true if an original patient is available
     */
    private boolean resolveOriginalPatient() {
        if (current != null) {
            originalPatient = current.getPatient();
        }
        return originalPatient != null;
    }

    /**
     * Prepare to confirm the patient change
     */
    public void prepareConfirmation() {
        if (current == null) {
            JsfUtil.addErrorMessage("No admission selected");
            return;
        }

        if (!resolveOriginalPatient()) {
            JsfUtil.addErrorMessage("The selected admission has no patient. Please select an admission first.");
            return;
        }

        if (newPatient == null || newPatient.getId() == null) {
            JsfUtil.addErrorMessage("Please select a new patient");
            return;
        }

        if (originalPatient.getId().equals(newPatient.getId())) {
            JsfUtil.addErrorMessage("The selected patient is the same as the current patient. Please select a different patient.");
            return;
        }

        showConfirmation = true;
        JsfUtil.addSuccessMessage("Please confirm the patient change");
    }
    
    @EJB
    private ClinicalFindingValueFacade clinicalFindingValueFacade;
    
    public void fillCurrentPatientAllergies(Patient pt) {
        if (pt == null) {
            return;
        }
        patientAllergies = new ArrayList<>();
        removedPatientAllergies = new ArrayList<>();
        Map params = new HashMap<>();
        String s = "SELECT c FROM ClinicalFindingValue c WHERE c.retired = false AND c.patient = :pt AND c.clinicalFindingValueType in :types";
        params.put("pt", pt);
        params.put("types", ClinicalFindingValueType.patientAllergyTypes());
        patientAllergies = clinicalFindingValueFacade.findByJpql(s, params);
    }

    /**
     * Confirm and save the patient change, then navigate to the admission
     * profile so the user can see the updated record immediately.
     */
    public String confirmPatientChange() {
        if (current == null || newPatient == null) {
            JsfUtil.addErrorMessage("Invalid operation");
            return "";
        }

        if (!resolveOriginalPatient()) {
            JsfUtil.addErrorMessage("The selected admission has no patient. Please select an admission first.");
            return "";
        }

        if (originalPatient.getId().equals(newPatient.getId())) {
            JsfUtil.addErrorMessage("Cannot change to the same patient");
            return "";
        }

        try {
            // Update the admission's patient reference
            current.setPatient(newPatient);
            admissionFacade.edit(current);

            // Record audit only after the change has successfully persisted
            auditService.logEncounterAudit(
                current,
                "Patient changed for BHT: " + current.getBhtNo() +
                " from " + originalPatient.getPerson().getName() +
                " (ID: " + originalPatient.getId() + ")" +
                " to " + newPatient.getPerson().getName() +
                " (ID: " + newPatient.getId() + ")",
                originalPatient,
                newPatient,
                sessionController.getLoggedUser(),
                "Admission Patient Change",
                current.getId()
            );

            JsfUtil.addSuccessMessage("Patient changed successfully. " +
                "BHT: " + current.getBhtNo() +
                " is now assigned to " + newPatient.getPerson().getName());

            // The admission change is saved. A failure in the allergy save must not undo it.
            saveAllergiesAfterPatientChange();

            // Explicitly sync admissionController before navigating — when this
            // flow is launched from the search page (not the profile), current may
            // differ from admissionController.current. (Issue #21275)
            admissionController.setCurrent(current);
            String destination = admissionController.navigateToAdmissionProfilePage();
            prepareForNew();
            return destination;

        } catch (Exception e) {
            current.setPatient(originalPatient);
            JsfUtil.addErrorMessage("Error changing patient: " + e.getMessage());
            return "";
        }
    }

    /**
     * Save the allergy changes after the admission was changed. Each facade
     * call commits by itself, so a failure here must not undo the admission
     * change in memory. The message is kept across the redirect.
     */
    private void saveAllergiesAfterPatientChange() {
        try {
            saveAllergyChanges(newPatient);
        } catch (Exception e) {
            logger.log(Level.SEVERE, "Failed to save allergies after the patient change", e);
            FacesContext fc = FacesContext.getCurrentInstance();
            if (fc != null) {
                fc.getExternalContext().getFlash().setKeepMessages(true);
            }
            JsfUtil.addErrorMessage("The patient was changed, but the allergies were not saved. "
                    + "Please enter them again on the patient page.");
        }
    }

    /**
     * Write the allergy changes: create the new entries for the patient and
     * retire the removed saved ones. Entries that already have an id are not
     * saved again, so a second call writes nothing twice.
     */
    void saveAllergyChanges(Patient pt) {
        WebUser user = sessionController != null ? sessionController.getLoggedUser() : null;
        if (patientAllergies != null) {
            for (ClinicalFindingValue al : new ArrayList<>(patientAllergies)) {
                if (al.getId() != null) {
                    continue;
                }
                al.setPatient(pt);
                clinicalFindingValueFacade.create(al);
                Map<String, Object> after = new LinkedHashMap<>();
                after.put("allergyType", al.getAllergyTypeLabel());
                after.put("allergy", al.getAllergyName());
                after.put("retired", al.isRetired());
                auditService.logEncounterAudit(current, "Patient Allergy Added",
                        new LinkedHashMap<String, Object>(), after, user,
                        "ClinicalFindingValue", al.getId());
            }
        }
        for (ClinicalFindingValue pa : new ArrayList<>(removedPatientAllergies)) {
            Map<String, Object> before = new LinkedHashMap<>();
            before.put("allergyType", pa.getAllergyTypeLabel());
            before.put("allergy", pa.getAllergyName());
            before.put("retired", pa.isRetired());
            pa.setRetired(true);
            clinicalFindingValueFacade.edit(pa);
            Map<String, Object> after = new LinkedHashMap<>();
            after.put("allergyType", pa.getAllergyTypeLabel());
            after.put("allergy", pa.getAllergyName());
            after.put("retired", pa.isRetired());
            auditService.logEncounterAudit(current, "Patient Allergy Removed",
                    before, after, user, "ClinicalFindingValue", pa.getId());
            removedPatientAllergies.remove(pa);
        }
    }

    private void clearAllergyState() {
        patientAllergies = new ArrayList<>();
        currentPatientAllergy = null;
        removedPatientAllergies = new ArrayList<>();
    }

    /**
     * Cancel the patient change operation
     */
    public void cancelChange() {
        showConfirmation = false;
        newPatient = null;
        clearAllergyState();
        patientDetailsEditable = true;
        JsfUtil.addSuccessMessage("Operation cancelled");
    }

    /**
     * Prepare for a new patient change operation
     */
    public void prepareForNew() {
        current = null;
        originalPatient = null;
        newPatient = null;
        clearAllergyState();
        patientDetailsEditable = false;
        selectText = "";
        showConfirmation = false;
        institution = sessionController.getInstitution();
    }

    /**
     * Add a patient allergy to the list
     */
    public void addPatientAllergy() {
        if (currentPatientAllergy == null) {
            return;
        }
        String allergyError = currentPatientAllergy.validateAllergyInputs();
        if (allergyError != null) {
            JsfUtil.addErrorMessage(allergyError);
            return;
        }
        currentPatientAllergy.applyAllergyInputs();
        if (patientAllergies == null) {
            patientAllergies = new ArrayList<>();
        }
        patientAllergies.add(currentPatientAllergy);
        currentPatientAllergy = null;
    }

    /**
     * Remove a patient allergy from the list
     */
    public void removePatientAllergy(ClinicalFindingValue pa) {
        if (pa == null || patientAllergies == null) {
            return;
        }
        // equals() is true for two entries with a null id, so match the clicked object itself.
        patientAllergies.removeIf(a -> a == pa || (pa.getId() != null && pa.getId().equals(a.getId())));
        // A saved allergy is retired only at confirm. An unsaved one is just dropped.
        if (pa.getId() != null && !removedPatientAllergies.contains(pa)) {
            removedPatientAllergies.add(pa);
        }
    }

    public Title[] getTitle() {
        return Title.values();
    }

    public Sex[] getSex() {
        return Sex.values();
    }

    // </editor-fold>

    // <editor-fold defaultstate="collapsed" desc="Getter & Setters">

    public Admission getCurrent() {
        return current;
    }

    public void setCurrent(Admission current) {
        this.current = current;
    }

    public Patient getOriginalPatient() {
        return originalPatient;
    }

    public void setOriginalPatient(Patient originalPatient) {
        this.originalPatient = originalPatient;
    }

    @Override
    public Patient getPatient() {
        if (newPatient == null) {
            Person p = new Person();
            newPatient = new Patient();
            newPatient.setPerson(p);
        }
        return newPatient;
    }

    @Override
    public void setPatient(Patient patient) {
        Patient previous = this.newPatient;
        boolean samePatient = patient == previous
                || (patient != null && previous != null
                && patient.getId() != null && patient.getId().equals(previous.getId()));
        this.newPatient = patient;
        if (samePatient) {
            return;
        }
        // The allergy list always belongs to the selected patient.
        clearAllergyState();
        if (patient != null && patient.getId() != null) {
            fillCurrentPatientAllergies(patient);
        }
    }

    public ClinicalFindingValueFacade getClinicalFindingValueFacade() {
        return clinicalFindingValueFacade;
    }

    public void setClinicalFindingValueFacade(ClinicalFindingValueFacade clinicalFindingValueFacade) {
        this.clinicalFindingValueFacade = clinicalFindingValueFacade;
    }

    @Override
    public boolean isPatientDetailsEditable() {
        return patientDetailsEditable;
    }

    @Override
    public void setPatientDetailsEditable(boolean patientDetailsEditable) {
        this.patientDetailsEditable = patientDetailsEditable;
    }

    @Override
    public void toggalePatientEditable() {
        patientDetailsEditable = !patientDetailsEditable;
    }

    @Override
    public PaymentMethod getPaymentMethod() {
        return paymentMethod;
    }

    @Override
    public void setPaymentMethod(PaymentMethod paymentMethod) {
        this.paymentMethod = paymentMethod;
    }

    @Override
    public void listnerForPaymentMethodChange() {
        // Not used in this context
    }

    public String getSelectText() {
        return selectText;
    }

    public void setSelectText(String selectText) {
        this.selectText = selectText;
    }

    public boolean isShowConfirmation() {
        return showConfirmation;
    }

    public void setShowConfirmation(boolean showConfirmation) {
        this.showConfirmation = showConfirmation;
    }

    public SessionController getSessionController() {
        return sessionController;
    }

    public void setSessionController(SessionController sessionController) {
        this.sessionController = sessionController;
    }

    public AdmissionFacade getAdmissionFacade() {
        return admissionFacade;
    }

    public void setAdmissionFacade(AdmissionFacade admissionFacade) {
        this.admissionFacade = admissionFacade;
    }

    public PersonFacade getPersonFacade() {
        return personFacade;
    }

    public void setPersonFacade(PersonFacade personFacade) {
        this.personFacade = personFacade;
    }

    public PatientFacade getPatientFacade() {
        return patientFacade;
    }

    public void setPatientFacade(PatientFacade patientFacade) {
        this.patientFacade = patientFacade;
    }

    public AuditService getAuditService() {
        return auditService;
    }

    public void setAuditService(AuditService auditService) {
        this.auditService = auditService;
    }

    public List<ClinicalFindingValue> getPatientAllergies() {
        if (patientAllergies == null) {
            patientAllergies = new ArrayList<>();
        }
        return patientAllergies;
    }

    public void setPatientAllergies(List<ClinicalFindingValue> patientAllergies) {
        this.patientAllergies = patientAllergies;
    }

    public ClinicalFindingValue getCurrentPatientAllergy() {
        if (currentPatientAllergy == null) {
            currentPatientAllergy = new ClinicalFindingValue();
            currentPatientAllergy.setClinicalFindingValueType(ClinicalFindingValueType.PatientAllergy);
        }
        return currentPatientAllergy;
    }

    public void setCurrentPatientAllergy(ClinicalFindingValue currentPatientAllergy) {
        this.currentPatientAllergy = currentPatientAllergy;
    }

    // </editor-fold>
}
