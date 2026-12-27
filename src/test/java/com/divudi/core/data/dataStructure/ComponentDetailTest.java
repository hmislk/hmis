package com.divudi.core.data.dataStructure;

import com.divudi.core.data.PaymentMethod;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

public class ComponentDetailTest {

    private static ComponentDetail row(PaymentMethod method) {
        ComponentDetail cd = new ComponentDetail();
        cd.setPaymentMethod(method);
        return cd;
    }

    @Test
    public void nullListReturnsNull() {
        Assertions.assertNull(ComponentDetail.lastWithPaymentMethod(null));
    }

    @Test
    public void emptyListReturnsNull() {
        Assertions.assertNull(ComponentDetail.lastWithPaymentMethod(new ArrayList<>()));
    }

    @Test
    public void lastRowWithoutMethodIsSkipped() {
        List<ComponentDetail> rows = new ArrayList<>();
        ComponentDetail first = row(PaymentMethod.Cash);
        rows.add(first);
        rows.add(row(null));
        rows.add(row(null));
        Assertions.assertSame(first, ComponentDetail.lastWithPaymentMethod(rows));
    }

    @Test
    public void onlyRowsWithoutMethodReturnsNull() {
        List<ComponentDetail> rows = new ArrayList<>();
        rows.add(row(null));
        rows.add(row(null));
        Assertions.assertNull(ComponentDetail.lastWithPaymentMethod(rows));
    }

    @Test
    public void normalCaseReturnsLastRow() {
        List<ComponentDetail> rows = new ArrayList<>();
        rows.add(row(PaymentMethod.Cash));
        ComponentDetail last = row(PaymentMethod.Card);
        rows.add(last);
        Assertions.assertSame(last, ComponentDetail.lastWithPaymentMethod(rows));
    }

    private static ComponentDetail cashRow(double amount) {
        ComponentDetail cd = row(PaymentMethod.Cash);
        cd.setPaymentMethodData(new PaymentMethodData());
        cd.getPaymentMethodData().getCash().setTotalValue(amount);
        return cd;
    }

    @Test
    public void amountForPaymentMethodReadsFieldOfMethod() {
        ComponentDetail cd = row(PaymentMethod.Credit);
        cd.setPaymentMethodData(new PaymentMethodData());
        cd.getPaymentMethodData().getCredit().setTotalValue(7);
        Assertions.assertEquals(7, cd.amountForPaymentMethod(), 0.0001);
        cd.setPaymentMethod(PaymentMethod.Staff);
        cd.getPaymentMethodData().getStaffCredit().setTotalValue(9);
        Assertions.assertEquals(9, cd.amountForPaymentMethod(), 0.0001);
        cd.setPaymentMethod(null);
        Assertions.assertEquals(0, cd.amountForPaymentMethod(), 0.0001);
    }

    @Test
    public void amountForPaymentMethodReadsStaffWelfareField() {
        ComponentDetail cd = row(PaymentMethod.Staff_Welfare);
        cd.setPaymentMethodData(new PaymentMethodData());
        cd.getPaymentMethodData().getStaffWelfare().setTotalValue(400);
        Assertions.assertEquals(400, cd.amountForPaymentMethod(), 0.0001);
    }

    @Test
    public void amountForPaymentMethodIsZeroForMethodsWithoutAmountField() {
        for (PaymentMethod m : new PaymentMethod[]{PaymentMethod.Agent,
            PaymentMethod.Voucher, PaymentMethod.PatientPoints}) {
            ComponentDetail cd = row(m);
            cd.setPaymentMethodData(new PaymentMethodData());
            cd.getPaymentMethodData().getCash().setTotalValue(50);
            Assertions.assertEquals(0, cd.amountForPaymentMethod(), 0.0001, m.name());
        }
    }

    @Test
    public void autoFillTargetIssueCaseFillsChangedRow() {
        List<ComponentDetail> rows = new ArrayList<>();
        ComponentDetail first = cashRow(0);
        rows.add(first);
        rows.add(row(null));
        Assertions.assertSame(first, ComponentDetail.autoFillTarget(rows));
    }

    @Test
    public void autoFillTargetKeepsFilledRowThatIsNotLast() {
        List<ComponentDetail> rows = new ArrayList<>();
        rows.add(row(null));
        rows.add(cashRow(500));
        rows.add(row(null));
        Assertions.assertNull(ComponentDetail.autoFillTarget(rows));
    }

    @Test
    public void autoFillTargetFillsEmptyRowThatIsNotLast() {
        List<ComponentDetail> rows = new ArrayList<>();
        rows.add(row(null));
        ComponentDetail empty = cashRow(0);
        rows.add(empty);
        rows.add(row(null));
        Assertions.assertSame(empty, ComponentDetail.autoFillTarget(rows));
    }

    @Test
    public void autoFillTargetLastRowIsAlwaysFilled() {
        List<ComponentDetail> rows = new ArrayList<>();
        rows.add(cashRow(100));
        ComponentDetail last = cashRow(300);
        rows.add(last);
        Assertions.assertSame(last, ComponentDetail.autoFillTarget(rows));
    }

    @Test
    public void autoFillTargetNoMethodReturnsNull() {
        List<ComponentDetail> rows = new ArrayList<>();
        rows.add(row(null));
        Assertions.assertNull(ComponentDetail.autoFillTarget(rows));
        Assertions.assertNull(ComponentDetail.autoFillTarget(null));
    }
}
