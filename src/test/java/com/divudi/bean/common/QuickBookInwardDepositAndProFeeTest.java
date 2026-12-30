package com.divudi.bean.common;

import com.divudi.core.data.BillTypeAtomic;
import com.divudi.core.data.PaymentMethod;
import com.divudi.core.data.dataStructure.QuickBookFormat;
import com.divudi.core.data.inward.AdmissionTypeEnum;
import com.divudi.core.entity.Department;
import com.divudi.core.entity.Institution;
import com.divudi.core.entity.inward.AdmissionType;
import com.divudi.core.facade.BillFacade;
import com.divudi.core.facade.BillFeeFacade;
import com.divudi.core.facade.PaymentFacade;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Date;
import java.util.GregorianCalendar;
import java.util.List;
import java.util.Map;
import javax.persistence.TemporalType;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * QuickBooks Daily Return: an inward deposit is in the report once (#27393) and
 * the professional fee line uses the payment methods of the item lines
 * (#27349).
 * <p>
 * There is no database. The fake facades keep a few bills and apply the atomic
 * bill type filter that the captured query asks for, with the SQL rule that
 * NULL never matches NOT IN. The other query conditions are only checked as
 * text.
 */
public class QuickBookInwardDepositAndProFeeTest {

    private static final class Row {

        private final BillTypeAtomic atomic;
        private final double netTotal;

        private Row(BillTypeAtomic atomic, double netTotal) {
            this.atomic = atomic;
            this.netTotal = netTotal;
        }
    }

    private static class FakeBillFacade extends BillFacade {

        private final List<Row> rows = new ArrayList<>();
        private final AdmissionType admissionType = new AdmissionType();
        private String inwardJpql;
        private Map<String, Object> inwardParams;
        private TemporalType inwardTemporalType;
        private String depositJpql;
        private Collection<?> depositTypes;

        @Override
        public List<Object[]> findAggregates(String jpql, Map<String, Object> parameters, TemporalType tt) {
            inwardJpql = jpql;
            inwardParams = parameters;
            inwardTemporalType = tt;
            Collection<?> excluded = jpql.contains("b.billTypeAtomic not in :btas")
                    ? (Collection<?>) parameters.get("btas") : null;
            boolean keepsNull = jpql.contains("b.billTypeAtomic is null");
            double sum = 0;
            boolean found = false;
            for (Row r : rows) {
                if (excluded != null && (r.atomic == null ? !keepsNull : excluded.contains(r.atomic))) {
                    continue;
                }
                sum += r.netTotal;
                found = true;
            }
            List<Object[]> result = new ArrayList<>();
            if (found) {
                result.add(new Object[]{admissionType, PaymentMethod.Cash, sum});
            }
            return result;
        }

        @Override
        public double findDoubleByJpql(String jpql, Map<String, Object> parameters, TemporalType tt) {
            Collection<?> types = (Collection<?>) parameters.get("btas");
            if (!types.contains(BillTypeAtomic.INWARD_DEPOSIT)) {
                return 0;
            }
            depositJpql = jpql;
            depositTypes = types;
            return rows.stream()
                    .filter(r -> r.atomic != null && types.contains(r.atomic))
                    .mapToDouble(r -> r.netTotal)
                    .sum();
        }
    }

    private static class FakePaymentFacade extends PaymentFacade {

        @Override
        public double findDoubleByJpql(String jpql, Map<String, Object> parameters, TemporalType tt) {
            return 0;
        }
    }

    private static class FakeBillFeeFacade extends BillFeeFacade {

        private String jpql;
        private Map<String, Object> params;

        @Override
        public double findDoubleByJpql(String jpql, Map<String, Object> parameters, TemporalType tt) {
            this.jpql = jpql;
            this.params = parameters;
            return 0;
        }
    }

    private static final Date FROM = new GregorianCalendar(2001, 0, 1, 0, 0, 0).getTime();
    private static final Date TO = new GregorianCalendar(2001, 0, 1, 23, 59, 59).getTime();

    private static QuickBookReportController controller(FakeBillFacade bills) {
        bills.admissionType.setName("General");
        bills.admissionType.setAdmissionTypeEnum(AdmissionTypeEnum.Admission);
        QuickBookReportController c = new QuickBookReportController();
        c.setBillFacade(bills);
        c.setPaymentFacade(new FakePaymentFacade());
        Institution institution = new Institution();
        institution.setId(1L);
        c.setInstitution(institution);
        return c;
    }

    private static List<QuickBookFormat> inwardLines(QuickBookReportController c) {
        List<QuickBookFormat> lines = new ArrayList<>(c.createInwardCollection(FROM, TO));
        lines.addAll(c.createPatientDepositSection(FROM, TO));
        return lines;
    }

    @Test
    public void depositIsReportedOnce() {
        FakeBillFacade bills = new FakeBillFacade();
        bills.rows.add(new Row(BillTypeAtomic.INWARD_DEPOSIT, 1000));
        QuickBookReportController c = controller(bills);

        List<QuickBookFormat> lines = inwardLines(c);

        assertEquals(1, lines.size());
        assertEquals("Inward Deposit Collection", lines.get(0).getMemo());
        assertEquals(-1000, lines.get(0).getAmount(), 0.001);
        assertEquals(1000, c.getGrantTot(), 0.001);
    }

    @Test
    public void cancelledDepositIsSubtractedOnce() {
        FakeBillFacade bills = new FakeBillFacade();
        bills.rows.add(new Row(BillTypeAtomic.INWARD_DEPOSIT, 1000));
        bills.rows.add(new Row(BillTypeAtomic.INWARD_DEPOSIT_CANCELLATION, -1000));
        bills.rows.add(new Row(BillTypeAtomic.INWARD_PAYMENT, 200));
        QuickBookReportController c = controller(bills);

        List<QuickBookFormat> lines = inwardLines(c);

        assertEquals(1, lines.size());
        assertEquals(-200, lines.get(0).getAmount(), 0.001);
        assertEquals(200, c.getGrantTot(), 0.001);
    }

    @Test
    public void billWithoutAtomicTypeStaysInTheAdmissionTypeLine() {
        FakeBillFacade bills = new FakeBillFacade();
        bills.rows.add(new Row(null, 300));
        bills.rows.add(new Row(BillTypeAtomic.INWARD_DEPOSIT, 1000));
        QuickBookReportController c = controller(bills);

        List<QuickBookFormat> lines = inwardLines(c);

        assertEquals(2, lines.size());
        assertEquals(-300, lines.get(0).getAmount(), 0.001);
        assertEquals(-1000, lines.get(1).getAmount(), 0.001);
        assertEquals(1300, c.getGrantTot(), 0.001);
    }

    @Test
    public void admissionTypeLineLeavesOutOnlyWhatTheDepositLineSums() {
        FakeBillFacade bills = new FakeBillFacade();
        QuickBookReportController c = controller(bills);

        inwardLines(c);

        assertEquals(new ArrayList<>(bills.depositTypes), new ArrayList<>((Collection<?>) bills.inwardParams.get("btas")));
        assertTrue(bills.depositJpql.contains("b.department.institution = :ins"));
        assertTrue(bills.inwardJpql.contains("or di.id is null or di.id <> :insId)"));
        assertEquals(1L, bills.inwardParams.get("insId"));
        assertEquals(TemporalType.TIMESTAMP, bills.inwardTemporalType);
    }

    @Test
    public void admissionTypeLineUsesDepartmentAndSite() {
        FakeBillFacade bills = new FakeBillFacade();
        QuickBookReportController c = controller(bills);

        c.createInwardCollection(FROM, TO);
        assertFalse(bills.inwardJpql.contains(":dep"));
        assertFalse(bills.inwardJpql.contains(":site"));

        Department department = new Department();
        Institution site = new Institution();
        c.setDepartment(department);
        c.setSite(site);
        c.createInwardCollection(FROM, TO);

        assertTrue(bills.inwardJpql.contains("b.department = :dep"));
        assertTrue(bills.inwardJpql.contains("d.site = :site"));
        assertEquals(department, bills.inwardParams.get("dep"));
        assertEquals(site, bills.inwardParams.get("site"));
    }

    @Test
    public void professionalFeeUsesThePaymentMethodsOfTheItemLines() {
        FakeBillFeeFacade fees = new FakeBillFeeFacade();
        QuickBookReportController c = controller(new FakeBillFacade());
        c.setBillFeeFacade(fees);
        List<PaymentMethod> methods = PaymentMethod.getNonCreditPaymentMethods();

        c.fetchOPdListProfessionalFeeDayEndTable(methods, FROM, TO, null);

        assertTrue(fees.jpql.contains("bi.bill.paymentMethod in :pms"));
        assertEquals(methods, fees.params.get("pms"));
        assertFalse(methods.contains(PaymentMethod.Staff));
        assertFalse(methods.contains(PaymentMethod.Credit));
        Collection<?> types = (Collection<?>) fees.params.get("btas");
        assertTrue(types.containsAll(Arrays.asList(
                BillTypeAtomic.OPD_BILL_CANCELLATION, BillTypeAtomic.OPD_BILL_REFUND)));
    }
}
