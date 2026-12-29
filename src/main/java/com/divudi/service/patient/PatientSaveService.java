package com.divudi.service.patient;

import com.divudi.core.entity.Patient;
import com.divudi.core.entity.Person;
import com.divudi.core.facade.PatientFacade;
import com.divudi.core.facade.PersonFacade;
import javax.ejb.EJB;
import javax.ejb.Stateless;

/**
 * Shared patient save. For an existing patient it locks the patient row, checks the
 * retired flag on the locked row and writes, all in one transaction (#26631).
 */
@Stateless
public class PatientSaveService {

    @EJB
    private PatientFacade patientFacade;
    @EJB
    private PersonFacade personFacade;

    /**
     * Saves the patient and its person, in the same order as the controllers did.
     * A new patient (no id) is created without a lock. An existing patient is read
     * with a write lock first; a retired or missing row throws RetiredPatientException
     * and nothing is written.
     *
     * @param flush true to flush the patient write at once
     */
    public Patient saveChecked(Patient p, boolean flush) {
        if (p.getId() != null) {
            Patient locked = patientFacade.findWithLock(p.getId());
            if (locked == null) {
                throw new RetiredPatientException(PatientFacade.RETIRED_PATIENT_MESSAGE);
            }
            // Read the state from the database, not from a cached copy
            patientFacade.refresh(locked);
            if (locked.isRetired()) {
                throw new RetiredPatientException(PatientFacade.RETIRED_PATIENT_MESSAGE);
            }
        }
        Person person = p.getPerson();
        if (person != null) {
            if (person.getId() == null) {
                if (p.getId() != null) {
                    // Existing patient: the merge below cascades, so a new person is persisted here.
                    // For a new patient the cascade from Patient.person persists it (#23887).
                    personFacade.create(person);
                }
            } else {
                personFacade.edit(person);
            }
        }
        if (p.getId() == null) {
            if (flush) {
                patientFacade.createAndFlush(p);
            } else {
                patientFacade.create(p);
            }
        } else if (flush) {
            patientFacade.editAndFlush(p);
        } else {
            patientFacade.edit(p);
        }
        if (person != null) {
            person.endTypedAge();
        }
        return p;
    }
}
