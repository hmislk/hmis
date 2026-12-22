package com.divudi.bean.common;

import com.divudi.core.entity.Bill;
import com.divudi.core.entity.Person;
import com.divudi.core.entity.Sms;
import com.divudi.core.entity.channel.SessionInstance;

/**
 * Finds the present phone number of the person an SMS was meant for, and tells
 * whether it differs from the number saved with the SMS (#27099).
 */
public final class SmsResendNumbers {

    private SmsResendNumbers() {
    }

    /**
     * The present number of the SMS owner: the doctor of the session for a doctor
     * SMS, else the patient of the bill, the report or the investigation.
     * Returns null when no linked person has a number.
     */
    public static String presentNumber(Sms sms) {
        if (sms == null) {
            return null;
        }
        Person person = null;
        SessionInstance session = sms.getSessionInstance();
        if (session != null) {
            if (session.getStaff() != null) {
                person = session.getStaff().getPerson();
            }
        } else {
            Bill bill = sms.getBill();
            if (bill == null && sms.getPatientReport() != null && sms.getPatientReport().getPatientInvestigation() != null
                    && sms.getPatientReport().getPatientInvestigation().getBillItem() != null) {
                bill = sms.getPatientReport().getPatientInvestigation().getBillItem().getBill();
            }
            if (bill == null && sms.getPatientInvestigation() != null && sms.getPatientInvestigation().getBillItem() != null) {
                bill = sms.getPatientInvestigation().getBillItem().getBill();
            }
            if (bill != null && bill.getPatient() != null) {
                person = bill.getPatient().getPerson();
            }
        }
        if (person == null) {
            return null;
        }
        String number = clean(person.getMobile());
        return number != null ? number : clean(person.getPhone());
    }

    /** True when a present number exists and is not the saved number (spaces ignored). */
    public static boolean numbersDiffer(String savedNumber, String presentNumber) {
        String present = clean(presentNumber);
        if (present == null) {
            return false;
        }
        String saved = clean(savedNumber);
        if (saved == null) {
            return true;
        }
        return !saved.replace(" ", "").equals(present.replace(" ", ""));
    }

    private static String clean(String s) {
        return s == null || s.trim().isEmpty() ? null : s.trim();
    }
}
