package com.divudi.service.channel;

import com.divudi.bean.channel.ChannelRescheduleRules;
import com.divudi.core.entity.Bill;
import com.divudi.core.entity.BillSession;
import com.divudi.core.facade.BillFacade;
import com.divudi.service.ChannelService;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import javax.ejb.EJB;
import javax.ejb.Stateless;

/**
 * Reads and saves the cancel state of a channel booking for the channel pages (#27163).
 *
 * <p>The reads take single columns and load no bill. The saves change only the cancel columns
 * of the saved bill.</p>
 */
@Stateless
public class ChannelCancelStateService {

    public static final String CHANGED_MESSAGE = "The booking was changed. Open the booking again.";
    static final String CANCELLED_MESSAGE = "Already Cancelled";
    static final String REFUNDED_MESSAGE = "Already Refunded";
    static final String DOCTOR_PAID_MESSAGE = "Doctor Payment has paid";

    @EJB
    BillFacade billFacade;
    @EJB
    ChannelService channelService;

    /**
     * Call it under the lock of the booking, before the first write of the cancel. A failed read
     * throws, so a cancel never goes on without an answer.
     *
     * @param withPaidSession also check the bill of the paid session (a cancel that also reverses it)
     * @return the message to show, or null when the cancel may go on
     */
    public String refusal(BillSession onPage, boolean withPaidSession) {
        String closed = closedRefusal(onPage, withPaidSession);
        if (closed != null) {
            return closed;
        }
        return channelService.isDoctorPaidForCancel(onPage) ? DOCTOR_PAID_MESSAGE : null;
    }

    /**
     * Call it under the lock of the booking, before the first write of a refund. The same checks as for
     * a cancel, without the doctor payment: a refund has no such rule.
     *
     * @return the message to show, or null when the refund may go on
     */
    public String refundRefusal(BillSession onPage, boolean withPaidSession) {
        return closedRefusal(onPage, withPaidSession);
    }

    /** The saved booking is cancelled, refunded, moved or changed since the page was opened. */
    private String closedRefusal(BillSession onPage, boolean withPaidSession) {
        Bill pageBill = onPage.getBill();
        Object[] booking = row("select b.cancelled, b.refunded, pb.id, pb.cancelled, pb.refunded"
                + " from Bill b left join b.paidBill pb where b.id = :id", pageBill.getId());
        if (booking == null) {
            return CHANGED_MESSAGE;
        }
        String closed = closedMessage(booking[0], booking[1]);
        if (closed == null) {
            closed = closedMessage(booking[3], booking[4]);
        }
        if (closed != null) {
            return closed;
        }
        Long pagePaidId = pageBill.getPaidBill() == null ? null : pageBill.getPaidBill().getId();
        if (!Objects.equals(otherBillId(pagePaidId, pageBill), otherBillId((Long) booking[2], pageBill))) {
            return CHANGED_MESSAGE;
        }
        if (withPaidSession && onPage.getPaidBillSession() != null && onPage.getPaidBillSession().getBill() != null) {
            Object[] paid = row("select b.cancelled, b.refunded from Bill b where b.id = :id",
                    onPage.getPaidBillSession().getBill().getId());
            closed = paid == null ? CHANGED_MESSAGE : closedMessage(paid[0], paid[1]);
            if (closed != null) {
                return closed;
            }
        }
        Object[] session = row("select s.retired, b.id, moved.id from BillSession s"
                + " left join s.bill b left join s.rescheduledToBillSession moved where s.id = :id", onPage.getId());
        if (session == null || Boolean.TRUE.equals(session[0]) || !Objects.equals(session[1], pageBill.getId())) {
            return CHANGED_MESSAGE;
        }
        if (session[2] != null) {
            return ChannelRescheduleRules.RESCHEDULED_AWAY_MESSAGE;
        }
        return null;
    }

    /**
     * Saves the bill as cancelled.
     *
     * @param cancelBill the saved cancel bill, or null to leave that link as it is
     * @param paysItself true to also record the bill as its own paid bill
     */
    public void saveCancelled(Long billId, Bill cancelBill, boolean paysItself) {
        Bill saved = billFacade.find(billId);
        if (saved == null) {
            throw new IllegalStateException("The bill to cancel is not found.");
        }
        if (cancelBill != null) {
            saved.setCancelledBill(billFacade.find(cancelBill.getId()));
        }
        if (paysItself) {
            saved.setPaidBill(saved);
        }
        saved.setCancelled(true);
    }

    private static String closedMessage(Object cancelled, Object refunded) {
        if (Boolean.TRUE.equals(cancelled)) {
            return CANCELLED_MESSAGE;
        }
        return Boolean.TRUE.equals(refunded) ? REFUNDED_MESSAGE : null;
    }

    /** A bill that pays itself is the same as a bill with no paid bill yet. */
    private static Long otherBillId(Long paidBillId, Bill booking) {
        return Objects.equals(paidBillId, booking.getId()) ? null : paidBillId;
    }

    private Object[] row(String jpql, Long id) {
        Map<String, Object> params = new HashMap<>();
        params.put("id", id);
        List<?> rows = billFacade.findLightsByJpqlStrict(jpql, params);
        return rows.isEmpty() ? null : (Object[]) rows.get(0);
    }
}
