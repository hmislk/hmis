package com.divudi.service.channel;

import com.divudi.core.entity.Bill;
import com.divudi.core.entity.Institution;
import com.divudi.core.entity.Patient;
import com.divudi.core.entity.Person;
import com.divudi.core.entity.WebUser;
import com.divudi.core.facade.BillFacade;
import com.divudi.core.facade.PatientFacade;
import com.divudi.core.facade.PersonFacade;
import java.util.Date;
import javax.ejb.EJB;
import javax.ejb.Stateless;

/**
 * Change Patient on a channel booking (#27120). Saves a new patient and sets it
 * on the booking in one transaction. The booking is read again from the
 * database and only its patient is changed, so other fields of the booking
 * that the page holds in memory are never written back.
 */
@Stateless
public class ChannelPatientChangeService {

    @EJB
    private BillFacade billFacade;
    @EJB
    private PatientFacade patientFacade;
    @EJB
    private PersonFacade personFacade;

    /**
     * @param bookingBillId id of the saved booking bill
     * @param patient the new patient (no id) or a saved patient
     * @return the saved patient that is now on the booking
     * @throws ChannelPatientChangeException when the booking or patient is missing
     */
    public Patient changePatient(Long bookingBillId, Patient patient, WebUser user, Institution institution) {
        if (bookingBillId == null) {
            throw new ChannelPatientChangeException("No booking selected");
        }
        if (patient == null || patient.getPerson() == null) {
            throw new ChannelPatientChangeException("No patient selected");
        }
        Bill booking = billFacade.findWithoutCache(bookingBillId);
        if (booking == null) {
            throw new ChannelPatientChangeException("The booking is not found. Please open the booking again.");
        }
        Patient target = patient;
        if (target.getId() == null) {
            saveNewPatient(target, user, institution);
        } else {
            // A saved patient is attached as it is, never rewritten from page data.
            target = patientFacade.find(patient.getId());
            if (target == null) {
                throw new ChannelPatientChangeException("The patient is not found.");
            }
        }
        booking.setPatient(target);
        billFacade.edit(booking);
        return target;
    }

    /** Same writes as the booking pages' saveSelected for a new patient. */
    private void saveNewPatient(Patient target, WebUser user, Institution institution) {
        Person person = target.getPerson();
        person.fillDobFromAgeComponentsIfMissing();
        if (person.getId() == null) {
            // Persisted by the cascade from Patient.person in patientFacade.create (#23900).
            person.setCreatedAt(new Date());
            person.setCreater(user);
        } else {
            personFacade.edit(person);
        }
        target.setCreatedAt(new Date());
        target.setCreatedInstitution(institution);
        target.setCreater(user);
        patientFacade.create(target);
        person.endTypedAge();
    }
}
