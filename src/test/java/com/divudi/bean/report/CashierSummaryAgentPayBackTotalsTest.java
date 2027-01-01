package com.divudi.bean.report;

import com.divudi.bean.RecordingFacesContext;
import com.divudi.bean.common.AuditEventApplicationController;
import com.divudi.bean.common.EnumController;
import com.divudi.bean.common.ReportTimerController;
import com.divudi.bean.common.SessionController;
import com.divudi.core.data.BillType;
import com.divudi.core.data.PaymentMethod;
import com.divudi.core.data.PaymentMethodValue;
import com.divudi.core.data.dataStructure.BillsTotals;
import com.divudi.core.data.dataStructure.WebUserBillsTotal;
import com.divudi.core.data.reports.IReportType;
import com.divudi.core.data.table.String1Value1;
import com.divudi.core.entity.AuditEvent;
import com.divudi.core.entity.Bill;
import com.divudi.core.entity.BilledBill;
import com.divudi.core.entity.CancelledBill;
import com.divudi.core.entity.Department;
import com.divudi.core.entity.Institution;
import com.divudi.core.entity.Payment;
import com.divudi.core.entity.RefundBill;
import com.divudi.core.entity.WebUser;
import com.divudi.core.facade.BillFacade;
import com.divudi.core.facade.PaymentFacade;
import com.divudi.core.facade.WebUserFacade;
import java.lang.reflect.Field;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Date;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.function.Consumer;
import javax.faces.context.ExternalContext;
import javax.faces.context.ExternalContextWrapper;
import javax.persistence.TemporalType;
import javax.servlet.http.HttpServletRequest;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The totals of the older cashier summary reports for a doctor payment and for
 * Agent bookings that the cashier cancelled or refunded (#27367). The facades
 * answer from a list of bills, by the parameters of each query. All amounts are
 * invented.
 */
public class CashierSummaryAgentPayBackTotalsTest {

    private static final List<Consumer<CommonReport>> BY_USER = Arrays.asList(
            CommonReport::createCashierTableByUser,
            CommonReport::createCashierTableByUserOnlyChannel);

    /** The actions of All Cashier Summary (detail and totals only) that count channel bills. */
    private static final List<Consumer<CashierReportController>> ALL_CASHIERS = Arrays.asList(
            CashierReportController::calCashierData,
            CashierReportController::calCashierDataChannel,
            CashierReportController::calculateCashierSummeryTotals,
            CashierReportController::calCashierDataTotalOnly,
            CashierReportController::calCashierDataTotalOnlyChannel);

    private final List<Bill> bills = new ArrayList<>();
    private final List<Payment> payments = new ArrayList<>();
    private final WebUser cashier = new WebUser();
    private final Institution institution = new Institution();
    private final Department department = new Department();
    private long nextId = 1;
    private RecordingFacesContext faces;

    @BeforeEach
    public void openRequest() {
        cashier.setId(500L);
        institution.setId(501L);
        department.setId(502L);
        HttpServletRequest request = (HttpServletRequest) Proxy.newProxyInstance(getClass().getClassLoader(),
                new Class<?>[]{HttpServletRequest.class}, (proxy, method, args) -> {
                    switch (method.getName()) {
                        case "getRequestURL":
                            return new StringBuffer("http://localhost/app");
                        case "getRemoteAddr":
                            return "local";
                        default:
                            throw new UnsupportedOperationException(method.getName());
                    }
                });
        ExternalContext external = new ExternalContextWrapper() {
            @Override
            public ExternalContext getWrapped() {
                return null;
            }

            @Override
            public Object getRequest() {
                return request;
            }

            @Override
            public Object getContext() {
                return null;
            }
        };
        faces = new RecordingFacesContext() {
            @Override
            public ExternalContext getExternalContext() {
                return external;
            }
        };
        faces.install();
    }

    @AfterEach
    public void closeRequest() {
        faces.uninstall();
    }

    // <editor-fold defaultstate="collapsed" desc="Bills and beans">
    private Bill bill(Bill b, BillType type, PaymentMethod method, double netTotal) {
        b.setId(nextId++);
        b.setBillType(type);
        b.setPaymentMethod(method);
        b.setNetTotal(netTotal);
        b.setCreater(cashier);
        b.setInstitution(institution);
        b.setDepartment(department);
        bills.add(b);
        return b;
    }

    private void pay(Bill b, PaymentMethod method, double value) {
        Payment p = new Payment();
        p.setBill(b);
        p.setPaymentMethod(method);
        p.setPaidValue(value);
        payments.add(p);
    }

    private void agentBill(Bill b, PaymentMethod method, double value) {
        pay(bill(b, BillType.ChannelAgent, method, value), method, value);
    }

    private static boolean matches(Object wanted, Object actual) {
        return wanted instanceof Collection ? ((Collection<?>) wanted).contains(actual) : wanted.equals(actual);
    }

    private List<Bill> matchingBills(Map<String, Object> m) {
        List<Bill> found = new ArrayList<>();
        for (Bill b : bills) {
            boolean ok = true;
            for (Map.Entry<String, Object> e : m.entrySet()) {
                switch (e.getKey()) {
                    case "bill":
                        ok &= b.getClass().equals(e.getValue());
                        break;
                    case "btp":
                    case "btps":
                    case "billTp":
                        ok &= matches(e.getValue(), b.getBillType());
                        break;
                    case "pm":
                    case "payMethod":
                        ok &= e.getValue().equals(b.getPaymentMethod());
                        break;
                    case "web":
                    case "w":
                    case "cret":
                        ok &= e.getValue().equals(b.getCreater());
                        break;
                    case "dep":
                        ok &= e.getValue().equals(b.getDepartment());
                        break;
                    case "ins":
                        ok &= e.getValue().equals(b.getInstitution());
                        break;
                    case "fromDate":
                    case "toDate":
                        break;
                    default:
                        throw new IllegalArgumentException("Unknown parameter " + e.getKey());
                }
            }
            if (ok) {
                found.add(b);
            }
        }
        return found;
    }

    private final BillFacade billFacade = new BillFacade() {
        @Override
        public List<Bill> findByJpql(String jpql, Map<String, Object> m, TemporalType tt) {
            assertEquals(TemporalType.TIMESTAMP, tt);
            return matchingBills(m);
        }

        @Override
        public double findDoubleByJpql(String jpql, Map<String, Object> m, TemporalType tt) {
            assertEquals(TemporalType.TIMESTAMP, tt);
            if (jpql.contains("cashTransaction")) {
                return 0;
            }
            return matchingBills(m).stream().mapToDouble(Bill::getNetTotal).sum();
        }

        @Override
        public List<Object> findObjectByJpql(String jpql, Map<String, Object> m, TemporalType tt) {
            assertEquals(TemporalType.TIMESTAMP, tt);
            Map<String, Double> sums = new TreeMap<>();
            for (Bill b : matchingBills(m)) {
                sums.merge(String.valueOf(b.getPaymentMethod()), b.getNetTotal(), Double::sum);
            }
            List<Object> rows = new ArrayList<>();
            // As JPA does for "select new": the constructor is looked up at run time
            sums.forEach((method, sum) -> rows.add(assertDoesNotThrow(() -> PaymentMethodValue.class
                    .getConstructor(PaymentMethod.class, double.class)
                    .newInstance("null".equals(method) ? null : PaymentMethod.valueOf(method), sum))));
            return rows;
        }
    };

    private final PaymentFacade paymentFacade = new PaymentFacade() {
        @Override
        public List<Payment> findByJpql(String jpql, Map<String, Object> m) {
            List<Payment> found = new ArrayList<>();
            for (Payment p : payments) {
                if (((Collection<?>) m.get("ids")).contains(p.getBill().getId())) {
                    found.add(p);
                }
            }
            return found;
        }
    };

    private final WebUserFacade webUserFacade = new WebUserFacade() {
        @Override
        public List<WebUser> findByJpql(String jpql, Map<String, Object> m, TemporalType tt) {
            for (Bill b : bills) {
                boolean cashFlow = matches(m.get("btp"), b.getBillType());
                boolean payBack = m.containsKey("agentBtp")
                        && m.get("agentBtp") == b.getBillType()
                        && matches(m.get("payBackClasses"), b.getClass())
                        && b.getPaymentMethod() != null && b.getPaymentMethod() != m.get("agentPm");
                if (cashFlow || payBack) {
                    return new ArrayList<>(Arrays.asList(cashier));
                }
            }
            return new ArrayList<>();
        }
    };

    private final SessionController session = new SessionController() {
        @Override
        public Institution getInstitution() {
            return institution;
        }

        @Override
        public Department getDepartment() {
            return department;
        }

        @Override
        public WebUser getLoggedUser() {
            return cashier;
        }
    };

    private static void set(Object target, String field, Object value) throws Exception {
        Field f = target.getClass().getDeclaredField(field);
        f.setAccessible(true);
        f.set(target, value);
    }

    private void wire(Object bean) throws Exception {
        set(bean, "billFacade", billFacade);
        set(bean, "paymentFacade", paymentFacade);
        set(bean, "sessionController", session);
        set(bean, "auditEventApplicationController", new AuditEventApplicationController() {
            @Override
            public void logAuditEvent(AuditEvent auditEvent) {
            }
        });
        set(bean, "reportTimerController", new ReportTimerController() {
            @Override
            public void trackReportExecution(Runnable report, IReportType type, WebUser user) {
                report.run();
            }
        });
    }

    private CommonReport byUser(Consumer<CommonReport> action) throws Exception {
        CommonReport report = new CommonReport();
        wire(report);
        report.setFromDate(new Date());
        report.setToDate(new Date());
        report.setWebUser(cashier);
        report.setDepartment(department);
        action.accept(report);
        return report;
    }

    private CashierReportController allCashiers(Consumer<CashierReportController> action) throws Exception {
        CashierReportController report = new CashierReportController();
        wire(report);
        set(report, "webUserFacade", webUserFacade);
        set(report, "enumController", new EnumController());
        report.setFromDate(new Date());
        report.setToDate(new Date());
        action.accept(report);
        return report;
    }

    private static double value(List<String1Value1> rows, String name) {
        return rows.stream().filter(r -> name.equals(r.getString())).findFirst().get().getValue();
    }

    private static void assertColumns(String report, double[] expected, double cash, double card, double cheque, double slip) {
        assertEquals(expected[0], cash, 0.001, report + " cash");
        assertEquals(expected[1], card, 0.001, report + " card");
        assertEquals(expected[2], cheque, 0.001, report + " cheque");
        assertEquals(expected[3], slip, 0.001, report + " slip");
    }

    /** Expected: cash, card, cheque, slip. */
    private void assertByUser(double... expected) throws Exception {
        for (int i = 0; i < BY_USER.size(); i++) {
            CommonReport r = byUser(BY_USER.get(i));
            assertColumns("by user " + i, expected,
                    value(r.getCashChequeSum(), "Final Cash Total"), value(r.getCashChequeSum(), "Final Credit Card Total"),
                    value(r.getCashChequeSum(), "Final Cheque Total"), value(r.getCreditSlipSum(), "Final Slip Total"));
            assertColumns("by user, after cash " + i, expected,
                    value(r.getCashChequeSumAfter(), "Final Cash Total"), value(r.getCashChequeSumAfter(), "Final Credit Card Total"),
                    value(r.getCashChequeSumAfter(), "Final Cheque Total"), value(r.getCreditSlipSumAfter(), "Final Slip Total"));
        }
    }

    private void assertAllCashiers(double... expected) {
        assertAll(ALL_CASHIERS.stream().map(action -> () -> {
            CashierReportController r = allCashiers(action);
            String name = "all cashiers " + ALL_CASHIERS.indexOf(action);
            assertEquals(1, r.getWebUserBillsTotals().size(), name + " cashiers");
            WebUserBillsTotal user = r.getWebUserBillsTotals().get(0);
            assertFalse(user.getBillsTotals().isEmpty(), name + " has no total row");
            BillsTotals total = user.getBillsTotals().get(user.getBillsTotals().size() - 1);
            assertColumns(name + " user total", expected, total.getCash(), total.getCard(), total.getCheque(), total.getSlip());
            assertColumns(name + " final", expected, r.getFinalCashTot(), r.getFinalCardTot(), r.getFinalChequeTot(), r.getFinalSlipTot());
        }));
    }
    // </editor-fold>

    @Test
    public void doctorPayment_changesTheFinalTotalsOnce() throws Exception {
        bill(new BilledBill(), BillType.ChannelProPayment, PaymentMethod.Cash, -1000);
        bill(new BilledBill(), BillType.ChannelProPayment, PaymentMethod.Card, -200);
        bill(new BilledBill(), BillType.ChannelProPayment, PaymentMethod.Cheque, -300);
        bill(new BilledBill(), BillType.ChannelProPayment, PaymentMethod.Slip, -400);

        assertByUser(-1000, -200, -300, -400);
    }

    @Test
    public void agentCancelWithMultipleMethods_isInSummaryByUser() throws Exception {
        agentCancelWithMultipleMethods();
        assertByUser(-600, -400, 0, 0);
    }

    @Test
    public void agentCancelWithMultipleMethods_isInAllCashierSummary() throws Exception {
        agentCancelWithMultipleMethods();
        assertAllCashiers(-600, -400, 0, 0);
    }

    private void agentCancelWithMultipleMethods() {
        Bill cancel = bill(new CancelledBill(), BillType.ChannelAgent, PaymentMethod.MultiplePaymentMethods, -1000);
        pay(cancel, PaymentMethod.Cash, -600);
        pay(cancel, PaymentMethod.Card, -400);
    }

    @Test
    public void agentRefundWithMultipleMethods_isInSummaryByUser() throws Exception {
        agentRefundWithMultipleMethods();
        assertByUser(0, 0, -700, -300);
    }

    @Test
    public void agentRefundWithMultipleMethods_isInAllCashierSummary() throws Exception {
        agentRefundWithMultipleMethods();
        assertAllCashiers(0, 0, -700, -300);
    }

    private void agentRefundWithMultipleMethods() {
        Bill refund = bill(new RefundBill(), BillType.ChannelAgent, PaymentMethod.MultiplePaymentMethods, -1000);
        pay(refund, PaymentMethod.Cheque, -700);
        pay(refund, PaymentMethod.Slip, -300);
    }

    private void oneBillForEachMethod(Class<? extends Bill> type) throws Exception {
        agentBill(type.getDeclaredConstructor().newInstance(), PaymentMethod.Cash, -100);
        agentBill(type.getDeclaredConstructor().newInstance(), PaymentMethod.Card, -200);
        agentBill(type.getDeclaredConstructor().newInstance(), PaymentMethod.Cheque, -300);
        agentBill(type.getDeclaredConstructor().newInstance(), PaymentMethod.Slip, -400);
    }

    @Test
    public void agentCancelWithOneMethod_isInSummaryByUser() throws Exception {
        oneBillForEachMethod(CancelledBill.class);
        assertByUser(-100, -200, -300, -400);
    }

    @Test
    public void agentCancelWithOneMethod_isInAllCashierSummary() throws Exception {
        oneBillForEachMethod(CancelledBill.class);
        assertAllCashiers(-100, -200, -300, -400);
    }

    @Test
    public void agentRefundWithOneMethod_isInSummaryByUser() throws Exception {
        oneBillForEachMethod(RefundBill.class);
        assertByUser(-100, -200, -300, -400);
    }

    @Test
    public void agentRefundWithOneMethod_isInAllCashierSummary() throws Exception {
        oneBillForEachMethod(RefundBill.class);
        assertAllCashiers(-100, -200, -300, -400);
    }

    /** The amounts given back to the agent balance, and a bill with no method, add nothing. */
    @Test
    public void amountGivenBackToTheAgentBalance_isNotADrawerAmount() throws Exception {
        agentBill(new BilledBill(), PaymentMethod.Agent, 900);
        agentBill(new CancelledBill(), PaymentMethod.Agent, -900);
        agentBill(new RefundBill(), null, -50);
        agentBill(new CancelledBill(), PaymentMethod.Cash, -100);

        assertByUser(-100, 0, 0, 0);
        assertAllCashiers(-100, 0, 0, 0);
    }

    @Test
    public void agentPayBacks_areAddedToTheOtherBillsOfTheCashier() throws Exception {
        bill(new BilledBill(), BillType.ChannelCash, PaymentMethod.Cash, 5000);
        agentCancelWithMultipleMethods();
        agentRefundWithMultipleMethods();

        assertByUser(4400, -400, -700, -300);
        assertAllCashiers(4400, -400, -700, -300);
    }

    @Test
    public void eachPayBackBill_isListedOnce() throws Exception {
        for (Class<? extends Bill> type : Arrays.asList(CancelledBill.class, RefundBill.class)) {
            for (PaymentMethod pm : Arrays.asList(PaymentMethod.Cash, PaymentMethod.Card, PaymentMethod.Cheque,
                    PaymentMethod.Slip, PaymentMethod.MultiplePaymentMethods, PaymentMethod.Agent)) {
                bill(type.getDeclaredConstructor().newInstance(), BillType.ChannelAgent, pm, -10);
            }
        }
        for (Consumer<CommonReport> action : BY_USER) {
            CommonReport r = byUser(action);
            for (BillsTotals list : Arrays.asList(r.getChannelCancells(), r.getChannelRefunds())) {
                assertEquals(5, list.getBills().size());
                assertEquals(5, new HashSet<>(list.getBills()).size());
            }
            assertEquals(1, r.getChannelCancellsAgent().getBills().size());
            assertEquals(1, r.getChannelRefundsAgent().getBills().size());
        }
    }

    @Test
    public void cashierList_leavesOutUsersWithOnlyAgentBalanceBills() throws Exception {
        agentBill(new BilledBill(), PaymentMethod.Agent, 900);
        agentBill(new CancelledBill(), PaymentMethod.Agent, -900);

        assertTrue(allCashiers(CashierReportController::calculateCashierSummeryTotals).getWebUserBillsTotals().isEmpty());
    }
}
