package com.divudi.bean.common;

import com.divudi.core.data.BillType;
import com.divudi.core.data.PaymentMethod;
import com.divudi.core.data.dataStructure.QuickBookFormat;
import com.divudi.core.entity.Institution;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Date;
import java.util.GregorianCalendar;
import java.util.List;
import java.util.stream.Collectors;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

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
}
