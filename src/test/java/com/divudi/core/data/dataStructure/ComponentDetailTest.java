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
}
