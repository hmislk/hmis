package com.divudi.bean.common;

import com.divudi.bean.RecordingFacesContext;
import com.divudi.core.data.BillType;
import com.divudi.core.data.BillTypeAtomic;
import com.divudi.core.data.PaymentMethod;
import com.divudi.core.data.dataStructure.QuickBookFormat;
import com.divudi.core.entity.Department;
import com.divudi.core.entity.Institution;
import com.divudi.core.facade.BillFacade;
import java.lang.reflect.Field;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Date;
import java.util.GregorianCalendar;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import javax.persistence.TemporalType;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * "Daily Return by Date" must use the same payment methods and the same
 * professional fee choice as "Daily Return" in the QuickBooks report.
 */
public class QuickBookDailyReturnByDateTest {

    private static final double ITEM_TOTAL = 100.0;
    private static final double FEE_TOTAL = 40.0;

    /**
     * Records the arguments of the two OPD fetch methods and leaves out the
     * database. The other sections are empty.
     */
    private static class RecordingController extends QuickBookReportController {

        private final List<List<PaymentMethod>> itemMethods = new ArrayList<>();
        private final List<List<PaymentMethod>> feeMethods = new ArrayList<>();
        private final List<String> feePeriods = new ArrayList<>();

        @Override
        public List<QuickBookFormat> fetchOPdListDayEndTable(List<PaymentMethod> paymentMethods, Date fd, Date td, Institution creditCompany) {
            itemMethods.add(paymentMethods);
            return line("item", ITEM_TOTAL);
        }

        @Override
        public List<QuickBookFormat> fetchOPdListProfessionalFeeDayEndTable(List<PaymentMethod> paymentMethods, Date fd, Date td, Institution creditCompany) {
            feeMethods.add(paymentMethods);
            SimpleDateFormat sdf = new SimpleDateFormat("yyyy-MM-dd HH:mm:ss.SSS");
            feePeriods.add(sdf.format(fd) + " - " + sdf.format(td));
            return line("fee", FEE_TOTAL);
        }

        private List<QuickBookFormat> line(String memo, double value) {
            setGrantTot(getGrantTot() + value);
            QuickBookFormat qbf = new QuickBookFormat();
            qbf.setRowType("SPL");
            qbf.setMemo(memo);
            qbf.setAmount(0 - value);
            return new ArrayList<>(Collections.singletonList(qbf));
        }

        @Override
        public List<QuickBookFormat> createPharmacySale(BillType bt, Date fd, Date td) {
            return new ArrayList<>();
        }

        @Override
        public List<QuickBookFormat> createInwardCollection(Date fd, Date td) {
            return new ArrayList<>();
        }

        @Override
        public List<QuickBookFormat> createAgencyAndCollectionCenterTotal(Date fd, Date td) {
            return new ArrayList<>();
        }

        @Override
        public List<QuickBookFormat> createPatientDepositSection(Date fd, Date td) {
            return new ArrayList<>();
        }

        @Override
        public List<QuickBookFormat> createCreditCompanyCollectionSection(Date fd, Date td) {
            return new ArrayList<>();
        }
    }

    private static RecordingController controller(int days, boolean withProfessionalFee) {
        RecordingController c = new RecordingController();
        c.setFromDate(new GregorianCalendar(2001, 0, 1, 0, 0, 0).getTime());
        c.setToDate(new GregorianCalendar(2001, 0, days, 23, 59, 59).getTime());
        c.setWithProfessionalFee(withProfessionalFee);
        return c;
    }

    private static List<String> rows(QuickBookReportController c) {
        return c.getQuickBookFormats().stream()
                .map(q -> q.getRowType() + "|" + q.getMemo() + "|" + q.getAmount())
                .collect(Collectors.toList());
    }

    @Test
    public void byDateUsesAllNonCreditPaymentMethods() {
        RecordingController c = controller(1, false);
        c.createQBFormatOpdDayIncomeByDate();

        assertEquals(Collections.singletonList(PaymentMethod.getNonCreditPaymentMethods()), c.itemMethods);
        assertEquals(0, c.feeMethods.size());
    }

    @Test
    public void oneDayGivesTheSameRowsAsDailyReturn() {
        for (boolean withFee : new boolean[]{false, true}) {
            RecordingController daily = controller(1, withFee);
            daily.createQBFormatOpdDayIncome();
            RecordingController byDate = controller(1, withFee);
            byDate.createQBFormatOpdDayIncomeByDate();

            assertEquals(rows(daily), rows(byDate));
            assertEquals(daily.itemMethods, byDate.itemMethods);
            assertEquals(daily.feeMethods, byDate.feeMethods);
        }
    }

    @Test
    public void severalDaysHaveOneBlockAndOneTotalForEachDay() {
        RecordingController c = controller(3, true);
        c.createQBFormatOpdDayIncomeByDate();

        List<String> oneDay = Arrays.asList(
                "TRNS|Sales|" + (ITEM_TOTAL + FEE_TOTAL),
                "SPL|item|" + (0 - ITEM_TOTAL),
                "SPL|fee|" + (0 - FEE_TOTAL),
                "ENDTRNS|null|0.0");
        List<String> expected = new ArrayList<>();
        for (int i = 0; i < 3; i++) {
            expected.addAll(oneDay);
        }
        assertEquals(expected, rows(c));
        assertEquals(Arrays.asList(
                "2001-01-01 00:00:00.000 - 2001-01-01 23:59:59.999",
                "2001-01-02 00:00:00.000 - 2001-01-02 23:59:59.999",
                "2001-01-03 00:00:00.000 - 2001-01-03 23:59:59.999"), c.feePeriods);
    }

    private static QuickBookReportController controllerWithFailingBillFacade() throws Exception {
        RecordingController c = new RecordingController() {
            @Override
            public List<QuickBookFormat> createPatientDepositSection(Date fd, Date td) {
                // Delegate to real method so it invokes getBillFacade().findDoubleByJpqlStrict(...)
                return QuickBookDailyReturnByDateTest.superCreatePatientDepositSection(this, fd, td);
            }
        };
        c.setFromDate(new GregorianCalendar(2001, 0, 1, 0, 0, 0).getTime());
        c.setToDate(new GregorianCalendar(2001, 0, 1, 23, 59, 59).getTime());

        BillFacade failingFacade = new BillFacade() {
            @Override
            public double findDoubleByJpqlStrict(String jpql, Map<String, Object> parameters, TemporalType tt) {
                throw new IllegalStateException("simulated DB failure");
            }
        };
        Field f = QuickBookReportController.class.getDeclaredField("billFacade");
        f.setAccessible(true);
        f.set(c, failingFacade);
        return c;
    }

    private static List<QuickBookFormat> superCreatePatientDepositSection(
            QuickBookReportController c, Date fd, Date td) {
        c.getBillFacade().findDoubleByJpqlStrict("select 1", Collections.emptyMap(), TemporalType.TIMESTAMP);
        return Collections.emptyList();
    }

    @Test
    public void collectingCentreTotalPropagatesQueryFailure() throws Exception {
        BillBeanController failingBean = new BillBeanController() {
            @Override
            public double calBillTotal(BillType billType, Date fromDate, Date toDate, Institution institution) {
                return 0.0;
            }

            @Override
            public double calBillTotalStrict(List<BillTypeAtomic> billTypeAtomics, Date fromDate, Date toDate,
                    Institution institution, Institution site, Department department) {
                throw new IllegalStateException("simulated DB failure");
            }
        };
        QuickBookReportController c = new QuickBookReportController();
        Field f = QuickBookReportController.class.getDeclaredField("billBeanController");
        f.setAccessible(true);
        f.set(c, failingBean);
        Date day = new GregorianCalendar(2001, 0, 1).getTime();

        assertThrows(IllegalStateException.class, () -> c.createAgencyAndCollectionCenterTotal(day, day));
    }

    @Test
    public void dailyReturnClearsRowsAndShowsErrorWhenQueryFails() throws Exception {
        QuickBookReportController c = controllerWithFailingBillFacade();
        RecordingFacesContext fc = new RecordingFacesContext() {
            {
                setCurrentInstance(this);
            }

            @Override
            public void release() {
                setCurrentInstance(null);
            }
        };
        try {
            c.createQBFormatOpdDayIncome();
        } finally {
            fc.release();
        }

        assertTrue(c.getQuickBookFormats().isEmpty());
        assertEquals(0.0, c.getGrantTot(), 0.0001);
        assertFalse(fc.messages.isEmpty());
    }

    @Test
    public void dailyReturnByDateClearsRowsAndShowsErrorWhenQueryFails() throws Exception {
        QuickBookReportController c = controllerWithFailingBillFacade();
        RecordingFacesContext fc = new RecordingFacesContext() {
            {
                setCurrentInstance(this);
            }

            @Override
            public void release() {
                setCurrentInstance(null);
            }
        };
        try {
            c.createQBFormatOpdDayIncomeByDate();
        } finally {
            fc.release();
        }

        assertTrue(c.getQuickBookFormats().isEmpty());
        assertEquals(0.0, c.getGrantTot(), 0.0001);
        assertFalse(fc.messages.isEmpty());
    }
}
