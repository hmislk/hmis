package com.divudi.bean.channel;

import com.divudi.bean.RecordingFacesContext;
import com.divudi.core.data.BillType;
import com.divudi.core.data.PaymentMethod;
import com.divudi.core.entity.Bill;
import com.divudi.core.entity.BillFee;
import com.divudi.core.entity.BillItem;
import com.divudi.core.entity.BillSession;
import com.divudi.core.entity.BilledBill;
import com.divudi.core.facade.BillFacade;
import com.divudi.service.channel.ChannelCancelStateService;
import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/**
 * A refund on the channel pages checks the saved booking under the lock of the booking. The saved
 * records and the page objects are different objects here, as in the application.
 */
public class ChannelRefundStateTest {

    private static final long BOOKING = 11;
    private static final long PAID = 12;
    private static final long SESSION = 21;
    private static final long PAID_SESSION = 22;

    private final Map<Long, Bill> savedBills = new ConcurrentHashMap<>();
    private final Map<Long, BillSession> savedSessions = new ConcurrentHashMap<>();
    private final AtomicInteger refunds = new AtomicInteger();

    private final BillFacade billFacade = new BillFacade() {
        @Override
        public List<?> findLightsByJpqlStrict(String jpql, Map<String, Object> parameters) {
            Object id = parameters.get("id");
            if (jpql.contains("from BillSession s")) {
                BillSession s = savedSessions.get(id);
                return s == null ? Collections.emptyList() : Collections.singletonList(new Object[]{s.isRetired(), s.getBill().getId(),
                    s.getRescheduledToBillSession() == null ? null : s.getRescheduledToBillSession().getId()});
            }
            Bill b = savedBills.get(id);
            if (b == null) {
                return Collections.emptyList();
            }
            Bill paid = b.getPaidBill();
            return Collections.singletonList(jpql.contains("pb.id")
                    ? new Object[]{b.isCancelled(), b.isRefunded(), paid == null ? null : paid.getId(),
                        paid == null ? null : paid.isCancelled(), paid == null ? null : paid.isRefunded()}
                    : new Object[]{b.isCancelled(), b.isRefunded()});
        }
    };

    /** The writes of a refund, in short: the saved bill is refunded. */
    private void write(Bill bill) {
        refunds.incrementAndGet();
        try {
            Thread.sleep(20);
        } catch (InterruptedException e) {
            throw new IllegalStateException(e);
        }
        savedBills.get(bill.getId()).setRefunded(true);
    }

    private interface Page {

        List<String> refund(BillSession copy);
    }

    private static void set(Object target, Class<?> type, String name, Object value) {
        try {
            Field f = type.getDeclaredField(name);
            f.setAccessible(true);
            f.set(target, value);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
    }

    private ChannelCancelStateService service() {
        ChannelCancelStateService service = new ChannelCancelStateService();
        set(service, ChannelCancelStateService.class, "billFacade", billFacade);
        return service;
    }

    private static List<String> click(BillSession copy, Runnable agent, Runnable cash, Runnable credit) {
        RecordingFacesContext faces = new RecordingFacesContext();
        faces.install();
        try {
            BillType type = copy.getBill().getBillType();
            (type == BillType.ChannelAgent ? agent : type == BillType.ChannelCash ? cash : credit).run();
        } finally {
            faces.uninstall();
        }
        return faces.messages;
    }

    private Map<String, Page> pages() {
        Map<String, Page> pages = new LinkedHashMap<>();
        pages.put("Manage Booking", copy -> {
            ChannelBillController page = new ChannelBillController() {
                @Override
                public void refund(Bill bill, BillItem item, List<BillFee> fees, BillSession bs) {
                    write(bill);
                }

                @Override
                public void refund1(Bill bill, BillItem item, List<BillFee> fees, BillSession bs) {
                    savedBills.get(bill.getId()).setRefunded(true);
                }
            };
            set(page, ChannelBillController.class, "channelCancelStateService", service());
            page.setBillSession(copy);
            page.setCommentR("test");
            page.setRefundPaymentMethod(PaymentMethod.Cash);
            List<String> messages = click(copy, page::refundAgentBill, page::refundCashFlowBill, page::refundCreditPaidBill);
            assertEquals(messages.isEmpty(), page.isPrintPreviewR(), "receipt only after a refund");
            assertEquals(messages.isEmpty(), page.getCommentR() == null, "comment stays when refused");
            return messages;
        });
        pages.put("By Dates", copy -> {
            BookingControllerViewScope page = new BookingControllerViewScope() {
                @Override
                public void refund(Bill bill, BillItem item, List<BillFee> fees, BillSession bs) {
                    write(bill);
                }
            };
            set(page, BookingControllerViewScope.class, "channelCancelStateService", service());
            page.setBillSession(copy);
            page.setCommentR("test");
            page.setRefundPaymentMethod(PaymentMethod.Cash);
            return click(copy, page::refundAgentBill, page::refundCashFlowBill, page::refundCreditPaidBill);
        });
        pages.put("By Month", copy -> {
            BookingControllerViewScopeMonth page = new BookingControllerViewScopeMonth() {
                @Override
                public void refund(Bill bill, BillItem item, List<BillFee> fees, BillSession bs) {
                    write(bill);
                }

                @Override
                public void refund1(Bill bill, BillItem item, List<BillFee> fees, BillSession bs) {
                    savedBills.get(bill.getId()).setRefunded(true);
                }
            };
            set(page, BookingControllerViewScopeMonth.class, "channelCancelStateService", service());
            page.setBillSession(copy);
            page.setCommentR("test");
            page.setRefundPaymentMethod(PaymentMethod.Cash);
            return click(copy, page::refundAgentBill, page::refundCashFlowBill, page::refundCreditPaidBill);
        });
        return pages;
    }

    /** A new copy of the booking, as a page reads it. */
    private static BillSession booking(BillType type) {
        Bill bill = new BilledBill();
        bill.setId(BOOKING);
        bill.setBillType(type);
        BillSession bs = new BillSession();
        bs.setId(SESSION);
        bs.setBill(bill);
        if (type == BillType.ChannelOnCall) {
            Bill paid = new BilledBill();
            paid.setId(PAID);
            BillSession paidSession = new BillSession();
            paidSession.setId(PAID_SESSION);
            paidSession.setBill(paid);
            bill.setPaidBill(paid);
            bs.setPaidBillSession(paidSession);
        }
        return bs;
    }

    private BillSession save(BillType type) {
        savedBills.clear();
        savedSessions.clear();
        refunds.set(0);
        BillSession bs = booking(type);
        savedBills.put(BOOKING, bs.getBill());
        savedSessions.put(SESSION, bs);
        if (bs.getPaidBillSession() != null) {
            savedBills.put(PAID, bs.getBill().getPaidBill());
        }
        return bs;
    }

    private static final BillType[] KINDS = {BillType.ChannelCash, BillType.ChannelAgent, BillType.ChannelOnCall};

    private void refused(String message, java.util.function.Consumer<BillSession> change) {
        for (BillType type : KINDS) {
            for (Map.Entry<String, Page> page : pages().entrySet()) {
                change.accept(save(type));
                List<String> messages = page.getValue().refund(booking(type));
                assertEquals(Collections.singletonList(message), messages, page.getKey() + " " + type);
                assertEquals(0, refunds.get(), page.getKey() + " " + type);
            }
        }
    }

    @Test
    public void anOpenBookingIsRefundedOneTime() {
        for (BillType type : KINDS) {
            for (Map.Entry<String, Page> page : pages().entrySet()) {
                save(type);
                BillSession first = booking(type);
                BillSession second = booking(type);
                assertEquals(Collections.emptyList(), page.getValue().refund(first), page.getKey() + " " + type);
                assertEquals(Collections.singletonList("Already Refunded"), page.getValue().refund(second), page.getKey() + " " + type);
                assertEquals(1, refunds.get(), page.getKey() + " " + type);
            }
        }
    }

    @Test
    public void aBookingCancelledOnAnotherPageIsNotRefunded() {
        refused("Already Cancelled", saved -> saved.getBill().setCancelled(true));
    }

    @Test
    public void aBookingMovedOnAnotherPageIsNotRefunded() {
        refused(ChannelRescheduleRules.RESCHEDULED_AWAY_MESSAGE, saved -> {
            BillSession next = new BillSession();
            next.setId(99L);
            saved.setRescheduledToBillSession(next);
        });
    }

    @Test
    public void aRefundAtTheSameTimeOnTwoPagesIsSavedOneTime() throws Exception {
        List<Page> pages = new ArrayList<>(pages().values());
        for (Page one : pages) {
            for (Page other : pages) {
                save(BillType.ChannelCash);
                CountDownLatch go = new CountDownLatch(1);
                List<String> messages = Collections.synchronizedList(new ArrayList<>());
                List<Throwable> errors = Collections.synchronizedList(new ArrayList<>());
                List<Thread> threads = new ArrayList<>();
                for (Page page : new Page[]{one, other}) {
                    Thread t = new Thread(() -> {
                        try {
                            go.await();
                            messages.addAll(page.refund(booking(BillType.ChannelCash)));
                        } catch (Throwable e) {
                            errors.add(e);
                        }
                    });
                    threads.add(t);
                    t.start();
                }
                go.countDown();
                for (Thread t : threads) {
                    t.join();
                }
                assertEquals(Collections.emptyList(), errors);
                assertEquals(1, refunds.get());
                assertEquals(Collections.singletonList("Already Refunded"), messages);
            }
        }
    }
}
