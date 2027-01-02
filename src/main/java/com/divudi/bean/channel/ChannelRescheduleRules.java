package com.divudi.bean.channel;

import com.divudi.core.data.PaymentMethod;
import com.divudi.core.entity.Bill;
import com.divudi.core.entity.BillFee;
import com.divudi.core.entity.BillItem;
import com.divudi.core.entity.ServiceSession;
import java.util.ArrayList;
import java.util.Date;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import com.divudi.core.entity.BillSession;
import com.divudi.core.entity.Institution;
import com.divudi.core.entity.OnlineBooking;
import com.divudi.core.entity.PaymentScheme;
import com.divudi.core.entity.channel.SessionInstance;

/**
 * Pure rules for a staff reschedule of a channel booking. An eChannelling (agent API)
 * booking has no Patient record: its patient details are on the OnlineBooking of the
 * reference bill. The reschedule bill takes its agent, payment method and foreign status
 * from the booking being moved, not from what the page last selected.
 */
public final class ChannelRescheduleRules {

    private ChannelRescheduleRules() {
    }

    public static final String RESCHEDULED_AWAY_MESSAGE = "This booking was rescheduled. Cancel the active session.";

    /**
     * True when the booking in this bill session was moved to another session. The old
     * session must not be cancelled or refunded: the money now sits on the new session.
     */
    public static boolean isRescheduledAway(BillSession bs) {
        return bs != null && (bs.isRecheduledSession() || bs.getRescheduledToBillSession() != null);
    }

    public static final String REFUND_MOVED_MESSAGE = "This booking is moved to another session. Open it there and refund it.";

    /**
     * The message that stops a refund, or null. A page that was opened before the move still has
     * the old session. A save from that page removes the move, so the stored session decides. (#27542)
     */
    public static String refundError(BillSession storedSession) {
        return isRescheduledAway(storedSession) ? REFUND_MOVED_MESSAGE : null;
    }

    /**
     * True when the fresh database copies show that the booking can no longer be moved:
     * its bill was cancelled, or its bill session was already rescheduled.
     */
    public static boolean changedSinceLoaded(BillSession loaded, Bill freshBill, BillSession freshSession) {
        if (loaded == null || freshBill == null || freshSession == null) {
            return true;
        }
        return freshBill.isCancelled() || isRescheduledAway(freshSession);
    }

    /**
     * The OnlineBooking that holds the patient details of a booking: the one of its own
     * bill, or of the first (online) bill of a reschedule chain. Null for a staff booking.
     */
    public static OnlineBooking onlineBookingOf(BillSession bs) {
        if (bs == null) {
            return null;
        }
        OnlineBooking own = onlineBookingOf(bs.getBill());
        if (own != null) {
            return own;
        }
        return onlineBookingOf(BillSession.onlineOriginBill(bs));
    }

    /**
     * The OnlineBooking behind a bill, or null for a booking that staff made.
     */
    public static OnlineBooking onlineBookingOf(Bill bill) {
        if (bill == null) {
            return null;
        }
        if (bill.getOnlineBooking() != null) {
            return bill.getOnlineBooking();
        }
        if (bill.getReferenceBill() != null) {
            return bill.getReferenceBill().getOnlineBooking();
        }
        return null;
    }

    /**
     * The bill that holds the patient contact details of a booking. A staff-made booking
     * has them on its own bill (the patient). A rescheduled eChannelling booking has a new
     * bill with no patient; its details stay on the first (online) bill of the chain.
     */
    public static Bill contactBill(BillSession bs) {
        if (bs == null) {
            return null;
        }
        Bill own = bs.getBill();
        if (own != null && own.getPatient() != null && own.getPatient().getPerson() != null) {
            return own;
        }
        Bill online = BillSession.onlineOriginBill(bs);
        return online != null ? online : own;
    }

    /**
     * The number to send the reschedule SMS to: the patient's SMS number, or the
     * phone number of the online booking when the bill has no patient.
     */
    public static String smsNumber(Bill bill) {
        if (bill == null) {
            return null;
        }
        if (bill.getPatient() != null && bill.getPatient().getPerson() != null) {
            String number = bill.getPatient().getPerson().getSmsNumber();
            return number == null || number.trim().isEmpty() ? null : number;
        }
        OnlineBooking ob = onlineBookingOf(bill);
        if (ob == null || ob.getPhoneNo() == null || ob.getPhoneNo().trim().isEmpty()) {
            return null;
        }
        return ob.getPhoneNo().trim();
    }

    /**
     * The patient name for the reschedule SMS, from the patient or the online booking.
     */
    public static String patientName(Bill bill) {
        if (bill == null) {
            return "";
        }
        if (bill.getPatient() != null && bill.getPatient().getPerson() != null) {
            String n = bill.getPatient().getPerson().getNameWithTitle();
            return n == null ? "" : n;
        }
        OnlineBooking ob = onlineBookingOf(bill);
        if (ob == null || ob.getPatientName() == null) {
            return "";
        }
        return ob.getPatientName();
    }

    /**
     * The payment method that decides which session fees the reschedule bill gets:
     * the one of the booking being moved. The page value is only a fallback.
     */
    public static PaymentMethod feePaymentMethod(Bill original, PaymentMethod pageValue) {
        if (original != null && original.getPaymentMethod() != null) {
            return original.getPaymentMethod();
        }
        return pageValue;
    }

    /**
     * The discount scheme for the reschedule fees: the one stored on the moved booking.
     * A booking bill often does not store it; then a staff booking keeps the page value
     * (as before) and an online (eChannelling) booking gets none, because its paid amount
     * had no discount and the refund later comes from the paid bill.
     */
    public static PaymentScheme feePaymentScheme(BillSession bs, PaymentScheme pageValue) {
        Bill original = bs == null ? null : bs.getBill();
        if (original != null && original.getPaymentScheme() != null) {
            return original.getPaymentScheme();
        }
        if (BillSession.onlineOriginBill(bs) != null) {
            return null;
        }
        return pageValue;
    }

    /**
     * Foreign fees apply when the booking being moved was a foreign booking.
     * Only an online booking records this on the bill side; others use the page value.
     */
    public static boolean foreignFees(Bill original, boolean pageValue) {
        OnlineBooking ob = onlineBookingOf(original);
        if (ob != null) {
            return ob.isForeignStatus();
        }
        return pageValue;
    }

    /**
     * An agent booking keeps its agency and agent reference number after a reschedule.
     */
    public static Institution agency(Bill original, Institution pageValue) {
        if (original != null && original.getCreditCompany() != null) {
            return original.getCreditCompany();
        }
        return pageValue;
    }

    public static String agentRefNo(Bill original, String pageValue) {
        if (original != null && original.getAgentRefNo() != null && !original.getAgentRefNo().trim().isEmpty()) {
            return original.getAgentRefNo();
        }
        return pageValue;
    }

    /**
     * Copies the additional items (every bill item that is not the session item) and their
     * fees from the moved bill to the reschedule bill, as the By Date page does. The copies
     * carry the old fee values and make no payment. The new fees are returned; the new items
     * are added to the new bill.
     */
    public static List<BillFee> copyAdditionalItems(Bill from, Bill to, BillSession newBillSession, Date sessionAt,
            Consumer<BillItem> createItem, Consumer<BillFee> createFee, Consumer<BillItem> editItem) {
        List<BillFee> newFees = new ArrayList<>();
        if (from == null || to == null) {
            return newFees;
        }
        Map<BillItem, BillItem> copies = new LinkedHashMap<>();
        if (from.getBillFees() != null) {
            for (BillFee originalFee : from.getBillFees()) {
                BillItem originalItem = originalFee.getBillItem();
                if (originalItem == null || originalItem.getItem() instanceof ServiceSession) {
                    continue;
                }
                BillItem newItem = copyItem(originalItem, to, newBillSession, sessionAt, createItem, copies);
                BillFee newFee = new BillFee();
                newFee.copy(originalFee);
                newFee.setBillItem(newItem);
                newFee.setBill(to);
                createFee.accept(newFee);
                newFees.add(newFee);
                newItem.getBillFees().add(newFee);
                editItem.accept(newItem);
            }
        }
        // An additional item saved without any fee row has no fee to visit above; copy it too.
        if (from.getBillItems() != null) {
            for (BillItem originalItem : from.getBillItems()) {
                if (originalItem == null || originalItem.getItem() instanceof ServiceSession) {
                    continue;
                }
                copyItem(originalItem, to, newBillSession, sessionAt, createItem, copies);
            }
        }
        to.getBillItems().addAll(copies.values());
        return newFees;
    }

    private static BillItem copyItem(BillItem originalItem, Bill to, BillSession newBillSession, Date sessionAt,
            Consumer<BillItem> createItem, Map<BillItem, BillItem> copies) {
        BillItem newItem = copies.get(originalItem);
        if (newItem == null) {
            newItem = new BillItem();
            newItem.copy(originalItem);
            newItem.setBill(to);
            newItem.setSessionDate(sessionAt);
            newItem.setBillSession(newBillSession);
            newItem.setBillFees(new ArrayList<>());
            createItem.accept(newItem);
            copies.put(originalItem, newItem);
        }
        return newItem;
    }

    /**
     * The old booking page keeps the bill and its session item when it moves a booking, so two
     * sessions then refer to one item. The bill says which session is the present one. (#27095)
     */
    public static void linkMovedSession(Bill bill, BillSession newSession) {
        if (bill == null || newSession == null) {
            return;
        }
        bill.setSingleBillSession(newSession);
    }

    /**
     * A moved booking belongs to the service session of its new session instance. An instance
     * without one does not remove the value that the booking has. (#27095)
     */
    public static void useServiceSessionOf(BillSession movedSession, SessionInstance target) {
        if (movedSession == null || target == null || target.getOriginatingSession() == null) {
            return;
        }
        movedSession.setServiceSession(target.getOriginatingSession());
    }
}
