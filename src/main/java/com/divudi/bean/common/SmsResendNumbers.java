package com.divudi.bean.common;

import com.divudi.core.data.MessageType;
import com.divudi.core.entity.Bill;
import com.divudi.core.entity.BillSession;
import com.divudi.core.entity.Person;
import com.divudi.core.entity.Sms;
import com.divudi.core.entity.channel.SessionInstance;
import java.util.EnumSet;

/**
 * Finds the present phone number of the person an SMS was meant for, and tells
 * whether it differs from the number saved with the SMS (#27099).
 */
public final class SmsResendNumbers {

    private SmsResendNumbers() {
    }

    /** Who an SMS type is meant for. Only these types can be compared with a present number. */
    private static final EnumSet<MessageType> PATIENT_TYPES = EnumSet.of(
            MessageType.LabReport,
            MessageType.OpdBillSettle,
            MessageType.ChannelBooking,
            MessageType.ChannelDoctorArrival,
            MessageType.ChannelCancellation,
            MessageType.ChannelCompletion,
            MessageType.ChannelNoShow,
            MessageType.ChannelCustom,
            MessageType.ChannelPatientFeedback,
            MessageType.ChannelPatientReschedule,
            MessageType.ChannelReminder,
            MessageType.ChannelBookingCancellation,
            MessageType.ChannelTimeDateChange,
            MessageType.ChannelStatusUpdate);

    private static final EnumSet<MessageType> DOCTOR_TYPES = EnumSet.of(MessageType.ChannelDoctorReminder);

    /**
     * The present number of the person the SMS was meant for: the doctor of the
     * session for a doctor reminder, the patient of the bill for a patient SMS.
     * Returns null (no comparison, plain resend) for any other type, for an SMS
     * saved with the collecting centre phone, or when no number is found.
     */
    public static String presentNumber(Sms sms) {
        if (sms == null || sms.getSmsType() == null) {
            return null;
        }
        Person person = null;
        if (DOCTOR_TYPES.contains(sms.getSmsType())) {
            SessionInstance session = sms.getSessionInstance();
            if (session != null && session.getStaff() != null) {
                person = session.getStaff().getPerson();
            }
        } else if (PATIENT_TYPES.contains(sms.getSmsType())) {
            Bill bill = sms.getBill();
            if (bill == null && sms.getPatientReport() != null && sms.getPatientReport().getPatientInvestigation() != null
                    && sms.getPatientReport().getPatientInvestigation().getBillItem() != null) {
                bill = sms.getPatientReport().getPatientInvestigation().getBillItem().getBill();
            }
            if (bill == null && sms.getPatientInvestigation() != null && sms.getPatientInvestigation().getBillItem() != null) {
                bill = sms.getPatientInvestigation().getBillItem().getBill();
            }
            if (bill != null && sms.getSmsType() == MessageType.LabReport && bill.getCollectingCentre() != null) {
                return null;
            }
            if (bill != null && (bill.getOnlineBooking() != null || BillSession.onlineBookingForPrint(bill) != null)) {
                return null;
            }
            if (bill != null && bill.getPatient() != null) {
                person = bill.getPatient().getPerson();
            }
        }
        if (person == null) {
            return null;
        }
        return pick(sms.getSmsType(), sms.getReceipientNumber(), person.getMobile(), person.getPhone());
    }

    /**
     * Channel SMS creators save the person's phone first, the others save the mobile
     * first. When the saved number equals either of the two, it is the same person
     * and that number is the present number.
     */
    static String pick(MessageType type, String saved, String mobile, String phone) {
        String m = clean(mobile);
        String p = clean(phone);
        String first = type != null && type.name().startsWith("Channel") ? p : m;
        String second = first == p ? m : p;
        if (first != null && sameNumber(saved, first)) {
            return first;
        }
        if (second != null && sameNumber(saved, second)) {
            return second;
        }
        return first != null ? first : second;
    }

    /** Digits only, last 9 digits (all digits when fewer than 9). Null when no digit. */
    static String digits(String s) {
        if (s == null) {
            return null;
        }
        String d = s.replaceAll("\\D", "");
        if (d.isEmpty()) {
            return null;
        }
        return d.length() > 9 ? d.substring(d.length() - 9) : d;
    }

    static boolean sameNumber(String a, String b) {
        String x = digits(a);
        String y = digits(b);
        return x != null && y != null && x.equals(y);
    }

    /** The posted id of the SMS the dialog showed; null when missing or not a number. */
    public static Long parseId(String s) {
        try {
            return s == null || s.trim().isEmpty() ? null : Long.valueOf(s.trim());
        } catch (NumberFormatException e) {
            return null;
        }
    }

    /** True only when a pending SMS exists and the posted id is the same SMS. */
    public static boolean samePending(Long pendingId, Long postedId) {
        return pendingId != null && pendingId.equals(postedId);
    }

    /** True when a present number exists and is not the saved number (digits only, last 9). */
    public static boolean numbersDiffer(String savedNumber, String presentNumber) {
        String present = digits(presentNumber);
        if (present == null) {
            return false;
        }
        String saved = digits(savedNumber);
        if (saved == null) {
            return true;
        }
        return !saved.equals(present);
    }

    private static String clean(String s) {
        return s == null || s.trim().isEmpty() ? null : s.trim();
    }
}
