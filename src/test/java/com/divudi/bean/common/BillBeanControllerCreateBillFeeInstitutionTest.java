package com.divudi.bean.common;

import com.divudi.core.entity.Bill;
import com.divudi.core.entity.BillFee;
import com.divudi.core.entity.BillItem;
import com.divudi.core.entity.Department;
import com.divudi.core.entity.Institution;
import com.divudi.core.entity.Item;
import com.divudi.core.entity.inward.Admission;
import com.divudi.core.entity.Fee;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;

/**
 * Issue #26349: createBillFee must not fail when the item has no institution
 * and the bill has no department yet.
 */
class BillBeanControllerCreateBillFeeInstitutionTest {

    private static Department dept(Institution ins) {
        Department d = new Department();
        d.setInstitution(ins);
        return d;
    }

    private static BillItem billItem(Item item, Bill bill) {
        BillItem bi = new BillItem();
        bi.setItem(item);
        bi.setBill(bill);
        bi.setQty(1.0);
        return bi;
    }

    private static BillBeanController controllerWithSessionDept(Department d) {
        BillBeanController c = new BillBeanController();
        SessionController sc = new SessionController();
        sc.setDepartment(d);
        c.sessionController = sc;
        return c;
    }

    private static BillFee create(BillBeanController c, BillItem bi) {
        return c.createBillFee(bi, new Fee(), new Admission());
    }

    @Test
    void itemInstitutionWins() {
        Institution itemIns = new Institution();
        Item item = new Item();
        item.setInstitution(itemIns);
        item.setDepartment(dept(itemIns));
        Bill bill = new Bill();
        bill.setDepartment(dept(new Institution()));
        BillFee f = create(controllerWithSessionDept(dept(new Institution())), billItem(item, bill));
        assertSame(itemIns, f.getInstitution());
    }

    @Test
    void billDepartmentInstitutionUsedWhenItemHasNone() {
        Institution ins = new Institution();
        Bill bill = new Bill();
        bill.setDepartment(dept(ins));
        BillFee f = create(controllerWithSessionDept(dept(new Institution())), billItem(new Item(), bill));
        assertSame(ins, f.getInstitution());
    }

    @Test
    void billInstitutionUsedWhenBillHasNoDepartment() {
        Institution ins = new Institution();
        Bill bill = new Bill();
        bill.setInstitution(ins);
        BillFee f = create(controllerWithSessionDept(dept(new Institution())), billItem(new Item(), bill));
        assertSame(ins, f.getInstitution());
    }

    @Test
    void loggedDepartmentUsedWhenBillHasNothing() {
        Institution ins = new Institution();
        Department logged = dept(ins);
        BillFee f = create(controllerWithSessionDept(logged), billItem(new Item(), new Bill()));
        assertSame(ins, f.getInstitution());
        assertSame(logged, f.getDepartment());
    }

    @Test
    void neverThrowsWhenNothingIsKnown() {
        BillBeanController c = new BillBeanController();
        BillFee f = assertDoesNotThrow(() -> create(c, billItem(new Item(), null)));
        assertNull(f.getInstitution());
        assertNull(f.getDepartment());
    }
}
