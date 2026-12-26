package com.divudi.bean.pharmacy;

import com.divudi.core.entity.Bill;
import com.divudi.core.entity.BillItem;
import com.divudi.core.entity.Patient;
import com.divudi.core.entity.Payment;
import com.divudi.core.entity.clinical.Prescription;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;

class PharmacyRetailSaleSettleGuardTest {

    private static Bill saleBill(Long id, int items) {
        Bill b = new Bill();
        b.setId(id);
        List<BillItem> list = new ArrayList<>();
        for (int i = 0; i < items; i++) {
            list.add(new BillItem());
        }
        b.setBillItems(list);
        return b;
    }

    private static List<Payment> onePayment() {
        return Collections.singletonList(new Payment());
    }

    @Test
    void dropUnsavedPatientsCleansEveryItemAndKeepsSavedPatients() {
        BillItem unsaved = new BillItem();
        Prescription p1 = new Prescription();
        p1.setPatient(new Patient());
        unsaved.setPrescription(p1);
        BillItem saved = new BillItem();
        Prescription p2 = new Prescription();
        Patient sp = new Patient();
        sp.setId(5L);
        p2.setPatient(sp);
        saved.setPrescription(p2);
        BillItem none = new BillItem();
        PharmacyRetailSaleSettleGuard.dropUnsavedPatients(java.util.Arrays.asList(unsaved, saved, none, null));
        assertNull(p1.getPatient());
        assertSame(sp, p2.getPatient());
        assertNull(none.peekPrescription());
        PharmacyRetailSaleSettleGuard.dropUnsavedPatients(null);
    }

    @Test
    void failureMessageUsesSaleBillNumberThenPreBillNumber() {
        Bill sale = new Bill();
        sale.setDeptId("S-1");
        Bill pre = new Bill();
        pre.setInsId("P-9");
        org.junit.jupiter.api.Assertions.assertTrue(PharmacyRetailSaleSettleGuard.failureMessage(sale, pre).contains("S-1"));
        org.junit.jupiter.api.Assertions.assertTrue(PharmacyRetailSaleSettleGuard.failureMessage(new Bill(), pre).contains("P-9"));
        String none = PharmacyRetailSaleSettleGuard.failureMessage(null, null);
        org.junit.jupiter.api.Assertions.assertFalse(none.contains("null"));
        org.junit.jupiter.api.Assertions.assertFalse(none.toLowerCase().contains("new bill"));
    }

    @Test
    void completeBillPasses() {
        assertNull(PharmacyRetailSaleSettleGuard.incompleteReason(saleBill(1L, 2), 2, onePayment()));
    }

    @Test
    void nullOrUnsavedBillIsIncomplete() {
        assertNotNull(PharmacyRetailSaleSettleGuard.incompleteReason(null, 1, onePayment()));
        assertNotNull(PharmacyRetailSaleSettleGuard.incompleteReason(saleBill(null, 1), 1, onePayment()));
    }

    @Test
    void billWithoutItemsIsIncomplete() {
        assertNotNull(PharmacyRetailSaleSettleGuard.incompleteReason(saleBill(1L, 0), 2, onePayment()));
    }

    @Test
    void billWithFewerItemsThanPreBillIsIncomplete() {
        assertNotNull(PharmacyRetailSaleSettleGuard.incompleteReason(saleBill(1L, 1), 2, onePayment()));
    }

    @Test
    void billWithoutPaymentIsIncomplete() {
        assertNotNull(PharmacyRetailSaleSettleGuard.incompleteReason(saleBill(1L, 1), 1, new ArrayList<>()));
        assertNotNull(PharmacyRetailSaleSettleGuard.incompleteReason(saleBill(1L, 1), 1, null));
    }

    @Test
    void savedPatientOrNull() {
        Patient unsaved = new Patient();
        Patient saved = new Patient();
        saved.setId(5L);
        assertNull(PharmacyRetailSaleSettleGuard.savedPatientOrNull(null));
        assertNull(PharmacyRetailSaleSettleGuard.savedPatientOrNull(unsaved));
        assertSame(saved, PharmacyRetailSaleSettleGuard.savedPatientOrNull(saved));
    }

    @Test
    void dropUnsavedPatientRemovesOnlyUnsavedPatient() {
        PharmacyRetailSaleSettleGuard.dropUnsavedPatient(null);
        Prescription withUnsaved = new Prescription();
        withUnsaved.setPatient(new Patient());
        PharmacyRetailSaleSettleGuard.dropUnsavedPatient(withUnsaved);
        assertNull(withUnsaved.getPatient());

        Patient saved = new Patient();
        saved.setId(9L);
        Prescription withSaved = new Prescription();
        withSaved.setPatient(saved);
        PharmacyRetailSaleSettleGuard.dropUnsavedPatient(withSaved);
        assertSame(saved, withSaved.getPatient());
    }

    @Test
    void cloneOfPrescriptionWithUnsavedPatientCanBeCleaned() {
        Prescription p = new Prescription();
        p.setPatient(new Patient());
        Prescription c = p.cloneForNewEntity();
        PharmacyRetailSaleSettleGuard.dropUnsavedPatient(c);
        assertNull(c.getPatient());
    }
}
