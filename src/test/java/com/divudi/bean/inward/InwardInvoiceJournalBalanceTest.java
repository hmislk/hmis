package com.divudi.bean.inward;

import com.divudi.bean.common.ConfigOptionApplicationController;
import com.divudi.core.data.BillTypeAtomic;
import com.divudi.core.data.dto.InwardInvoiceJournalRowDto;
import com.divudi.core.data.inward.InwardChargeType;
import com.divudi.core.entity.Bill;
import com.divudi.core.entity.Institution;
import com.divudi.core.entity.PatientEncounter;
import com.divudi.core.facade.EncounterCreditCompanyFacade;
import com.divudi.core.facade.PatientEncounterFacade;
import com.divudi.core.facade.PaymentFacade;
import com.divudi.ejb.CreditBean;
import com.divudi.core.facade.BillFacade;
import com.divudi.service.inward.InwardBhtChargeAggregationService;
import com.divudi.service.inward.InwardProfessionalFeeClassificationService;
import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import javax.persistence.TemporalType;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Row and footer arithmetic of the Inpatient Invoice Journal: Patient Balance,
 * Refund and Post Final Payment (issue #27364). All amounts are invented.
 */
class InwardInvoiceJournalBalanceTest {

    private static final class Entry {

        private final long encounterId;
        private final BillTypeAtomic billType;
        private final double amount;

        private Entry(long encounterId, BillTypeAtomic billType, double amount) {
            this.encounterId = encounterId;
            this.billType = billType;
            this.amount = amount;
        }
    }

    private final Map<Long, PatientEncounter> encounters = new LinkedHashMap<>();
    private final Map<Long, Double> charges = new HashMap<>();
    private final List<Entry> payments = new ArrayList<>();
    private final List<Bill> companyBills = new ArrayList<>();
    private InwardInvoiceJournalController controller;

    @BeforeEach
    void setUp() throws Exception {
        controller = new InwardInvoiceJournalController();
        inject("chargeAggregationService", new InwardBhtChargeAggregationService() {
            @Override
            public List<PatientEncounter> fetchEncounters(EncounterFilter filter) {
                return new ArrayList<>(encounters.values());
            }

            @Override
            public Map<Long, Map<InwardChargeType, Double>> fetchChargesByEncounter(List<PatientEncounter> list) {
                Map<Long, Map<InwardChargeType, Double>> result = new HashMap<>();
                charges.forEach((id, amount) -> {
                    Map<InwardChargeType, Double> byType = new EnumMap<>(InwardChargeType.class);
                    byType.put(InwardChargeType.values()[0], amount);
                    result.put(id, byType);
                });
                return result;
            }

            @Override
            public Map<Long, double[]> fetchDiscountAndMarginByEncounter(List<PatientEncounter> list) {
                return new HashMap<>();
            }
        });
        inject("patientEncounterFacade", new PatientEncounterFacade() {
            @Override
            public List<Object[]> findObjectArrayByJpql(String jpql, Map<String, Object> params, TemporalType tt) {
                return sumLedger(params);
            }
        });
        inject("paymentFacade", new PaymentFacade() {
            @Override
            public List<Object[]> findObjectArrayByJpql(String jpql, Map<String, Object> params, TemporalType tt) {
                return sumLedger(params);
            }
        });
        inject("billFacade", new BillFacade() {
            @Override
            public List<Bill> findByJpql(String jpql, Map<String, Object> params, TemporalType tt) {
                return companyBills;
            }
        });
        inject("creditBean", new CreditBean() {
            @Override
            public double getSettledAmountByCompany(Bill b) {
                return 0;
            }
        });
        inject("encounterCreditCompanyFacade", new EncounterCreditCompanyFacade() {
            @Override
            public List<Object[]> findObjectArrayByJpql(String jpql, Map<String, Object> params, TemporalType tt) {
                return new ArrayList<>();
            }
        });
        inject("professionalFeeClassificationService", new InwardProfessionalFeeClassificationService() {
            @Override
            public List<InwardChargeType> visible(Collection<InwardChargeType> types) {
                return new ArrayList<>(types);
            }
        });
        inject("configOptionApplicationController", new ConfigOptionApplicationController() {
            @Override
            public int getInwardChargeTypeReportOrder(InwardChargeType type) {
                return type.ordinal();
            }
        });
    }

    @Test
    void unpaidAmountIsAPositiveBalance() {
        admission(1, 1000);
        pay(1, BillTypeAtomic.INWARD_DEPOSIT, 250);
        pay(1, BillTypeAtomic.INWARD_PAYMENT, 600);

        InwardInvoiceJournalRowDto row = onlyRow();

        assertEquals(150.0, row.getPatientBalance());
        assertEquals(0.0, row.getRefundTotal());
    }

    @Test
    void overpaidAndNotRefundedIsANegativeBalance() {
        admission(1, 1000);
        pay(1, BillTypeAtomic.INWARD_DEPOSIT, 1200);

        InwardInvoiceJournalRowDto row = onlyRow();

        assertEquals(-200.0, row.getPatientBalance());
        assertEquals(0.0, row.getRefundTotal());
    }

    @Test
    void refundsOfADepositAndAPaymentAreShownAndDeductedOnce() {
        admission(1, 1000);
        pay(1, BillTypeAtomic.INWARD_DEPOSIT, 500);
        pay(1, BillTypeAtomic.INWARD_DEPOSIT_REFUND, -100);
        pay(1, BillTypeAtomic.INWARD_PAYMENT, 650);
        pay(1, BillTypeAtomic.INWARD_PAYMENT_REFUND, -50);

        InwardInvoiceJournalRowDto row = onlyRow();

        assertEquals(400.0, row.getTotalDeposit());
        assertEquals(600.0, row.getTotalFinalPayment());
        assertEquals(150.0, row.getRefundTotal());
        assertEquals(0.0, row.getPatientBalance());
        assertEquals(150.0, controller.getGrandTotalRefund());
        assertEquals(0.0, controller.getGrandTotalPatientBalance());
    }

    @Test
    void cancelledRefundLeavesNoRefund() {
        admission(1, 1000);
        pay(1, BillTypeAtomic.INWARD_DEPOSIT, 1000);
        pay(1, BillTypeAtomic.INWARD_DEPOSIT_REFUND, -100);
        pay(1, BillTypeAtomic.INWARD_DEPOSIT_REFUND_CANCELLATION, 100);

        InwardInvoiceJournalRowDto row = onlyRow();

        assertEquals("0.0", String.valueOf(row.getRefundTotal()), "no minus zero");
        assertEquals(1000.0, row.getTotalDeposit());
        assertEquals(0.0, row.getPatientBalance());
    }

    @Test
    void cancelledPaymentIsNotARefund() {
        admission(1, 1000);
        pay(1, BillTypeAtomic.INWARD_PAYMENT, 1000);
        pay(1, BillTypeAtomic.INWARD_PAYMENT_CANCELLATION, -1000);

        InwardInvoiceJournalRowDto row = onlyRow();

        assertEquals(0.0, row.getRefundTotal());
        assertEquals(1000.0, row.getPatientBalance());
    }

    @Test
    void creditAdmissionWithoutACompanyBillKeepsTheWholeAmountOpen() {
        admission(1, 1000);

        assertEquals(1000.0, onlyRow().getPatientBalance());
    }

    @Test
    void companyBillLeavesOnlyThePatientShare() {
        PatientEncounter encounter = admission(1, 1000);
        Bill bill = new Bill();
        bill.setPatientEncounter(encounter);
        bill.setNetTotal(800);
        companyBills.add(bill);

        InwardInvoiceJournalRowDto row = onlyRow();

        assertEquals(800.0, row.getCreditCompanyDue());
        assertEquals(200.0, row.getPatientBalance());
    }

    @Test
    void postFinalPaymentReducesTheBalanceAndShowsItsColumn() {
        admission(1, 1000);
        admission(2, 500);
        pay(1, BillTypeAtomic.POST_FINAL_BILL_INWARD_PAYMENT, 700);
        pay(1, BillTypeAtomic.POST_FINAL_BILL_INWARD_PAYMENT_REFUND, -100);

        controller.generateReport();
        InwardInvoiceJournalRowDto row = controller.getReportRows().get(0);

        assertEquals(600.0, row.getPostFinalPayment());
        assertEquals(100.0, row.getRefundTotal());
        assertEquals(400.0, row.getPatientBalance());
        assertTrue(controller.isAnyPostFinalPayment());
        assertEquals(600.0, controller.getGrandTotalPostFinalPayment());
        assertEquals(900.0, controller.getGrandTotalPatientBalance());
    }

    @Test
    void postFinalColumnStaysHiddenWithoutSuchPaymentsAndNothingCarriesOver() {
        admission(1, 1000);
        pay(1, BillTypeAtomic.POST_FINAL_BILL_INWARD_PAYMENT, 300);
        pay(1, BillTypeAtomic.INWARD_DEPOSIT_REFUND, -40);
        controller.generateReport();

        payments.clear();
        controller.generateReport();

        assertFalse(controller.isAnyPostFinalPayment());
        assertEquals(0.0, controller.getGrandTotalPostFinalPayment());
        assertEquals(0.0, controller.getGrandTotalRefund());

        controller.makeNull();

        assertEquals(0.0, controller.getGrandTotalPatientBalance());
    }

    @Test
    void printedRowAndFooterFiguresAddUpToZero() {
        for (long id = 1; id <= 3; id++) {
            admission(id, 100.004);
            pay(id, BillTypeAtomic.INWARD_DEPOSIT, 40.004);
            pay(id, BillTypeAtomic.INWARD_PAYMENT, 60.006);
        }

        controller.generateReport();

        for (InwardInvoiceJournalRowDto row : controller.getReportRows()) {
            assertEquals(-0.01, row.getPatientBalance());
            assertEquals(0.0, InwardInvoiceJournalRowDto.balanceOf(row.getGrandTotal(), row.getTotalDeposit(),
                    row.getTotalFinalPayment(), row.getPatientBalance()));
        }
        assertEquals(-0.02, controller.getGrandTotalPatientBalance());
        assertEquals(0.0, InwardInvoiceJournalRowDto.balanceOf(controller.getGrandTotalCharges(),
                controller.getGrandTotalDeposit(), controller.getGrandTotalFinalPayment(),
                controller.getGrandTotalPatientBalance()));
    }

    @Test
    void whatOneCompanyPaidIsCountedOnceOverItsCommitmentBills() throws Exception {
        PatientEncounter encounter = admission(1, 1000);
        Institution company = new Institution();
        company.setId(7L);
        for (double net : new double[]{500, 200}) {
            Bill bill = new Bill();
            bill.setPatientEncounter(encounter);
            bill.setCreditCompany(company);
            bill.setNetTotal(net);
            companyBills.add(bill);
        }
        inject("inwardBean", new InwardBeanController() {
            @Override
            public double fetchCompanyPaidAmount(PatientEncounter pe, Institution cc) {
                return 300;
            }
        });
        pay(1, BillTypeAtomic.INWARD_DEPOSIT, 100);
        pay(1, BillTypeAtomic.INPATIENT_CREDIT_COMPANY_PAYMENT_RECEIVED, 300);

        InwardInvoiceJournalRowDto row = onlyRow();

        assertEquals(400.0, row.getCreditCompanyDue());
        assertEquals(300.0, row.getCreditSettlementTotal());
        assertEquals(200.0, row.getPatientBalance());
        assertEquals(200.0, controller.getGrandTotalPatientBalance());
    }

    private PatientEncounter admission(long id, double netTotal) {
        PatientEncounter encounter = new PatientEncounter();
        encounter.setId(id);
        encounters.put(id, encounter);
        charges.put(id, netTotal);
        return encounter;
    }

    private void pay(long encounterId, BillTypeAtomic billType, double amount) {
        payments.add(new Entry(encounterId, billType, amount));
    }

    private InwardInvoiceJournalRowDto onlyRow() {
        controller.generateReport();
        assertEquals(1, controller.getReportRows().size());
        return controller.getReportRows().get(0);
    }

    /** Stands in for the payment sum queries: filters by the bound bill types. */
    private List<Object[]> sumLedger(Map<String, Object> params) {
        Collection<?> billTypes = params.containsKey("btas")
                ? (Collection<?>) params.get("btas")
                : Collections.singletonList(params.get("bta"));
        Map<Long, Double> sums = new LinkedHashMap<>();
        for (Entry entry : payments) {
            if (billTypes.contains(entry.billType)) {
                sums.merge(entry.encounterId, entry.amount, Double::sum);
            }
        }
        List<Object[]> rows = new ArrayList<>();
        sums.forEach((id, sum) -> rows.add(new Object[]{id, sum}));
        return rows;
    }

    private void inject(String fieldName, Object value) throws Exception {
        Field field = InwardInvoiceJournalController.class.getDeclaredField(fieldName);
        field.setAccessible(true);
        field.set(controller, value);
    }
}
