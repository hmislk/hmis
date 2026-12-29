package com.divudi.ejb;

import com.divudi.core.data.BillClassType;
import com.divudi.core.data.BillNumberSuffix;
import com.divudi.core.data.BillType;
import com.divudi.core.data.BillTypeAtomic;
import com.divudi.core.entity.Bill;
import com.divudi.core.entity.BillFinanceDetails;
import com.divudi.core.entity.BillItem;
import com.divudi.core.entity.BillItemFinanceDetails;
import com.divudi.core.entity.Department;
import com.divudi.core.entity.Institution;
import com.divudi.core.entity.PreBill;
import com.divudi.core.entity.WebUser;
import com.divudi.core.entity.pharmacy.PharmaceuticalBillItem;
import com.divudi.core.facade.BillFacade;
import com.divudi.core.facade.BillFinanceDetailsFacade;
import com.divudi.core.facade.BillItemFacade;
import com.divudi.core.facade.PharmaceuticalBillItemFacade;
import java.lang.reflect.Field;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * A stock cancellation pre-bill saves ONE BillFinanceDetails, with create(), and holds that
 * same instance (#26979). The test uses stub facades that count the saves.
 */
public class PharmacyBeanCancelFinanceDetailsTest {

    private static class CountingBillFacade extends BillFacade {
        final List<Bill> created = new ArrayList<>();
        final List<Bill> edited = new ArrayList<>();
        long nextId = 100;
        /** When true, find() returns a new instance, as after the persistence context was cleared. */
        boolean simulateClear;
        Bill reloaded;

        @Override
        public void create(Bill b) {
            b.setId(nextId++);
            created.add(b);
        }

        @Override
        public Bill find(Object id) {
            for (Bill b : created) {
                if (b.getId().equals(id)) {
                    if (!simulateClear) {
                        return b;
                    }
                    reloaded = new PreBill();
                    reloaded.setId(b.getId());
                    return reloaded;
                }
            }
            return null;
        }

        @Override
        public void edit(Bill b) {
            edited.add(b);
        }
    }

    private static class CountingBfdFacade extends BillFinanceDetailsFacade {
        final List<BillFinanceDetails> created = new ArrayList<>();
        long nextId = 500;

        @Override
        public void create(BillFinanceDetails b) {
            b.setId(nextId++);
            created.add(b);
        }
    }

    private static class StubBillItemFacade extends BillItemFacade {
        @Override
        public void create(BillItem b) {
            b.setId(900L);
        }

        @Override
        public void edit(BillItem b) {
        }
    }

    private static class StubPharmaceuticalBillItemFacade extends PharmaceuticalBillItemFacade {
        @Override
        public void create(PharmaceuticalBillItem b) {
            b.setId(901L);
        }
    }

    private static void set(Object target, String field, Object value) throws Exception {
        Field f = target.getClass().getDeclaredField(field);
        f.setAccessible(true);
        f.set(target, value);
    }

    private static Bill originalIssueWithSavedFinanceDetails() {
        Institution ins = new Institution();
        Department dep = new Department();
        dep.setInstitution(ins);
        PreBill original = new PreBill();
        original.setId(1L);
        original.setBillType(BillType.PharmacyBhtPre);
        original.setBillTypeAtomic(BillTypeAtomic.ISSUE_MEDICINE_ON_REQUEST_INWARD);
        original.setDepartment(dep);
        BillFinanceDetails savedBfd = new BillFinanceDetails();
        savedBfd.setId(10L);
        savedBfd.setTotalRetailSaleValue(BigDecimal.valueOf(-82.5));
        original.setBillFinanceDetails(savedBfd);
        BillItem item = new BillItem();
        item.setId(2L);
        item.setBill(original);
        item.setQty(5.0);
        PharmaceuticalBillItem ph = new PharmaceuticalBillItem();
        ph.setQty(5.0);
        ph.setBillItem(item);
        item.setPharmaceuticalBillItem(ph);
        BillItemFinanceDetails bifd = new BillItemFinanceDetails();
        bifd.setValueAtRetailRate(BigDecimal.valueOf(-82.5));
        bifd.setBillItem(item);
        item.setBillItemFinanceDetails(bifd);
        List<BillItem> items = new ArrayList<>();
        items.add(item);
        original.setBillItems(items);
        return original;
    }

    private static PharmacyBean beanWith(CountingBillFacade billFacade, CountingBfdFacade bfdFacade) throws Exception {
        PharmacyBean bean = new PharmacyBean();
        set(bean, "billFacade", billFacade);
        set(bean, "billFinanceDetailsFacade", bfdFacade);
        set(bean, "billItemFacade", new StubBillItemFacade());
        set(bean, "pharmaceuticalBillItemFacade", new StubPharmaceuticalBillItemFacade());
        bean.setBillNumberBean(new BillNumberGenerator() {
            @Override
            public synchronized String institutionBillNumberGenerator(Department d, BillType t, BillClassType c, BillNumberSuffix s) {
                return "N";
            }

            @Override
            public synchronized String institutionBillNumberGenerator(Institution i, BillType t, BillClassType c, BillNumberSuffix s) {
                return "N";
            }
        });
        return bean;
    }

    @Test
    @DisplayName("when the stock save cleared the persistence context, the returned pre-bill is the managed instance that holds the finance details")
    public void returnsManagedInstanceAfterContextClear() throws Exception {
        CountingBillFacade billFacade = new CountingBillFacade();
        billFacade.simulateClear = true;
        CountingBfdFacade bfdFacade = new CountingBfdFacade();
        PharmacyBean bean = beanWith(billFacade, bfdFacade);
        Bill original = originalIssueWithSavedFinanceDetails();

        Bill preBill = bean.reAddToStock(original, new WebUser(), original.getDepartment(), BillNumberSuffix.PHISSCAN);

        assertNotNull(billFacade.reloaded, "the pre-bill was reloaded");
        assertSame(billFacade.reloaded, preBill, "the caller gets the reloaded (saved) instance, not the detached one");
        assertNotSame(billFacade.created.get(0), preBill);
        assertEquals(1, bfdFacade.created.size());
        BillFinanceDetails saved = bfdFacade.created.get(0);
        assertSame(saved, preBill.getBillFinanceDetails(), "the saved instance holds the finance details");
        assertSame(preBill, saved.getBill(), "the finance details point back to the returned instance, not the detached one");
        assertEquals(0, BigDecimal.valueOf(82.5).compareTo(saved.getTotalRetailSaleValue()), "values come from the in-memory items");
        assertSame(preBill, original.getForwardReferenceBill());
    }

    @Test
    @DisplayName("reAddToStock saves one pre-bill and one new BillFinanceDetails, with create(), and the pre-bill holds it")
    public void reAddToStockSavesOneFinanceDetailsWithCreate() throws Exception {
        CountingBillFacade billFacade = new CountingBillFacade();
        CountingBfdFacade bfdFacade = new CountingBfdFacade();
        PharmacyBean bean = new PharmacyBean();
        set(bean, "billFacade", billFacade);
        set(bean, "billFinanceDetailsFacade", bfdFacade);
        set(bean, "billItemFacade", new StubBillItemFacade());
        set(bean, "pharmaceuticalBillItemFacade", new StubPharmaceuticalBillItemFacade());
        bean.setBillNumberBean(new BillNumberGenerator() {
            @Override
            public synchronized String institutionBillNumberGenerator(Department d, BillType t, BillClassType c, BillNumberSuffix s) {
                return "N";
            }

            @Override
            public synchronized String institutionBillNumberGenerator(Institution i, BillType t, BillClassType c, BillNumberSuffix s) {
                return "N";
            }
        });
        Bill original = originalIssueWithSavedFinanceDetails();
        Department dep = original.getDepartment();

        Bill preBill = bean.reAddToStock(original, new WebUser(), dep, BillNumberSuffix.PHISSCAN);

        assertEquals(1, billFacade.created.size(), "one pre-bill is created");
        assertSame(preBill, billFacade.created.get(0));
        assertEquals(1, bfdFacade.created.size(),
                "only the aggregated finance details are saved; the clone copied from the original is not");
        BillFinanceDetails saved = bfdFacade.created.get(0);
        assertNotNull(saved.getId(), "the saved finance details have an id");
        assertSame(saved, preBill.getBillFinanceDetails(), "the pre-bill holds the saved instance");
        assertSame(preBill, saved.getBill(), "the back reference points to the pre-bill");
        assertTrue(!saved.getId().equals(original.getBillFinanceDetails().getId()), "the original finance details are not reused");
        assertEquals(10L, original.getBillFinanceDetails().getId().longValue(), "the original finance details stay untouched");
    }
}
