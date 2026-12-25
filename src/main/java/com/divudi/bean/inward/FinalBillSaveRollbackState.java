package com.divudi.bean.inward;

import com.divudi.core.entity.Bill;
import com.divudi.core.entity.BillFee;
import com.divudi.core.entity.BillFinanceDetails;
import com.divudi.core.entity.BillItem;
import com.divudi.core.entity.BillItemFinanceDetails;
import com.divudi.core.entity.PatientEncounter;
import com.divudi.core.entity.pharmacy.PharmaceuticalBillItem;
import java.util.ArrayList;
import java.util.List;

/**
 * Page-copy state of a Save Final Bill, captured before the single locked
 * transaction runs and put back if that transaction rolls back (#17562).
 * <p>
 * The database undoes every row of a failed save. The session's own objects do
 * not undo themselves: the new bill keeps the id the insert gave it, the bill
 * items stay in its list, and the admission copy still shows the payment as
 * finalized. Left like that, the next Save Final Bill would answer "already
 * saved". Package-private and free of CDI so it can be unit tested.
 */
final class FinalBillSaveRollbackState {

    private final Bill current;
    private final Long currentId;
    private final int billItemCount;
    private final int billFeeCount;
    private final PatientEncounter encounter;
    private final Bill encounterFinalBill;
    private final double encounterGrantTotal;
    private final double encounterDiscount;
    private final double encounterNetTotal;
    private final boolean encounterPaymentFinalized;
    private final double encounterCreditUsedAmount;
    private final Bill currentReferenceBill;
    private final boolean currentConfirmedFinalBill;
    private final Bill originalBill;
    private final Long originalBillId;
    private final int originalBillItemCount;
    private final int originalBillFeeCount;
    private final double originalBillDiscount;
    private final double originalBillNetTotal;
    /**
     * One entry per child row that had no id before the save. A cascade from the
     * bill or a bill item gives such a child an id inside the failed transaction;
     * the row is rolled back, so the id must go too, or the retry merges a row
     * that does not exist.
     */
    private final List<Runnable> childIdResets = new ArrayList<>();
    /** -1 until the Save has the lock. */
    private int committedSavesWhenLocked = -1;

    FinalBillSaveRollbackState(Bill current, PatientEncounter encounter) {
        this(current, encounter, null);
    }

    /**
     * @param originalBill the page's original bill as it is before the save, or
     * null when the page has none yet; the save may create or change it.
     */
    FinalBillSaveRollbackState(Bill current, PatientEncounter encounter, Bill originalBill) {
        this.current = current;
        this.currentId = current.getId();
        this.billItemCount = current.getBillItems() == null ? 0 : current.getBillItems().size();
        this.billFeeCount = current.getBillFees() == null ? 0 : current.getBillFees().size();
        this.encounter = encounter;
        this.encounterFinalBill = encounter.getFinalBill();
        this.encounterGrantTotal = encounter.getGrantTotal();
        this.encounterDiscount = encounter.getDiscount();
        this.encounterNetTotal = encounter.getNetTotal();
        this.encounterPaymentFinalized = encounter.isPaymentFinalized();
        this.encounterCreditUsedAmount = encounter.getCreditUsedAmount();
        this.currentReferenceBill = current.getReferenceBill();
        this.currentConfirmedFinalBill = current.isConfirmedFinalBill();
        this.originalBill = originalBill;
        if (originalBill != null) {
            this.originalBillId = originalBill.getId();
            this.originalBillItemCount = originalBill.getBillItems() == null ? 0 : originalBill.getBillItems().size();
            this.originalBillFeeCount = originalBill.getBillFees() == null ? 0 : originalBill.getBillFees().size();
            this.originalBillDiscount = originalBill.getDiscount();
            this.originalBillNetTotal = originalBill.getNetTotal();
        } else {
            this.originalBillId = null;
            this.originalBillItemCount = 0;
            this.originalBillFeeCount = 0;
            this.originalBillDiscount = 0;
            this.originalBillNetTotal = 0;
        }
        captureChildren(current);
        if (originalBill != null) {
            captureChildren(originalBill);
        }
    }

    /**
     * Remembers which cascade-persisted children of the bill, and of the bill
     * items it holds now, have no id yet. Items added by the save itself are
     * dropped on restore, so only the items present now matter.
     */
    private void captureChildren(Bill bill) {
        if (bill.hasBillFinanceDetails()) {
            BillFinanceDetails bfd = bill.getBillFinanceDetails();
            if (bfd.getId() == null) {
                childIdResets.add(() -> bfd.setId(null));
            }
        } else {
            // Created by the save (writeDiscountBreakdownToFinanceDetails); remove it so the
            // retry builds a fresh one instead of reusing one that has an id.
            childIdResets.add(() -> bill.setBillFinanceDetails(null));
        }
        List<BillItem> items = bill.getBillItems();
        if (items == null) {
            return;
        }
        for (BillItem item : new ArrayList<>(items)) {
            if (item.hasBillItemFinanceDetails()) {
                BillItemFinanceDetails bifd = item.getBillItemFinanceDetails();
                if (bifd.getId() == null) {
                    childIdResets.add(() -> bifd.setId(null));
                }
            }
            PharmaceuticalBillItem pbi = item.getPharmaceuticalBillItem();
            if (pbi != null && pbi.getId() == null) {
                childIdResets.add(() -> pbi.setId(null));
            }
            for (BillFee fee : new ArrayList<>(item.getBillFees())) {
                if (fee.getId() == null) {
                    childIdResets.add(() -> fee.setId(null));
                }
            }
        }
    }

    /**
     * The original bill the page held before the save, or null if it held none.
     * The caller puts this back as the page's original bill after a rollback.
     */
    Bill getOriginalBillBeforeSave() {
        return originalBill;
    }

    /**
     * Records the count of committed Saves that the page had seen when this Save
     * got the admission lock. Call it under that lock.
     */
    void markLocked(int committedSavesWhenLocked) {
        this.committedSavesWhenLocked = committedSavesWhenLocked;
    }

    /**
     * Restores the page, unless another Save committed a final bill after this
     * Save got the lock: its page state must stay. Call it under the admission
     * lock, so no Save can commit between the check and the restore.
     *
     * @return true if the page was restored
     */
    boolean restoreUnlessSuperseded(int committedSavesNow) {
        if (committedSavesWhenLocked >= 0 && committedSavesNow != committedSavesWhenLocked) {
            return false;
        }
        restore();
        return true;
    }

    /**
     * Drops the fees the failed save added to the bill's own fee list (the
     * doctor and room fees it kept in memory). Their ids come from the rolled
     * back transaction; a retry would cascade them again. Fees on bill items
     * go with the items the save added, which are all new.
     */
    private static void trimFees(Bill bill, int size) {
        List<BillFee> fees = bill.getBillFees();
        if (fees != null && fees.size() > size) {
            fees.subList(size, fees.size()).clear();
        }
    }

    /** Puts the page copies back as they were before the save started. */
    void restore() {
        current.setId(currentId);
        List<BillItem> items = current.getBillItems();
        if (items != null && items.size() > billItemCount) {
            items.subList(billItemCount, items.size()).clear();
        }
        trimFees(current, billFeeCount);
        current.setReferenceBill(currentReferenceBill);
        current.setConfirmedFinalBill(currentConfirmedFinalBill);
        if (originalBill != null) {
            originalBill.setId(originalBillId);
            List<BillItem> originalItems = originalBill.getBillItems();
            if (originalItems != null && originalItems.size() > originalBillItemCount) {
                originalItems.subList(originalBillItemCount, originalItems.size()).clear();
            }
            trimFees(originalBill, originalBillFeeCount);
            originalBill.setDiscount(originalBillDiscount);
            originalBill.setNetTotal(originalBillNetTotal);
        }
        for (Runnable reset : childIdResets) {
            reset.run();
        }
        encounter.setFinalBill(encounterFinalBill);
        encounter.setGrantTotal(encounterGrantTotal);
        encounter.setDiscount(encounterDiscount);
        encounter.setNetTotal(encounterNetTotal);
        encounter.setPaymentFinalized(encounterPaymentFinalized);
        encounter.setCreditUsedAmount(encounterCreditUsedAmount);
    }
}
