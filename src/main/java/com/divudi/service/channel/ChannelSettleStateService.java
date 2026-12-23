package com.divudi.service.channel;

import com.divudi.core.entity.Bill;
import com.divudi.core.entity.BillFee;
import com.divudi.core.entity.BillItem;
import com.divudi.core.entity.Item;
import com.divudi.core.entity.ItemFee;
import com.divudi.core.entity.PriceMatrix;
import com.divudi.core.entity.WebUser;
import com.divudi.core.facade.BillFacade;
import com.divudi.core.facade.BillFeeFacade;
import com.divudi.core.facade.BillItemFacade;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import javax.ejb.EJB;
import javax.ejb.Stateless;

/**
 * Saves the changes that the By Date and By Month pages make to a booking (#27144, #27176).
 *
 * <p>Each method loads the saved record and sets its own columns. The page objects are for
 * display only.</p>
 */
@Stateless
public class ChannelSettleStateService {

    @EJB
    BillFacade billFacade;
    @EJB
    BillItemFacade billItemFacade;
    @EJB
    BillFeeFacade billFeeFacade;

    /**
     * Copies the fees of the booking to the paid bill. A discount is also saved on the fee of the
     * booking, and the item of each fee gets the new totals.
     *
     * @param bookingFees the fees that the page shows
     * @param bookingItems all page copies of the booking items
     * @param discount the discount of the payment scheme, or null
     */
    public void copyFeesToPaidBill(List<BillFee> bookingFees, List<BillItem> bookingItems, PriceMatrix discount,
            Bill paidBill, BillItem paidItem, WebUser user) {
        List<BillItem> changedItems = new ArrayList<>();
        Totals paidTotals = new Totals();
        List<Totals> itemTotals = new ArrayList<>();
        for (BillFee bookingFee : bookingFees) {
            double discountValue = applyDiscount(bookingFee, discount);
            saveFeeValues(bookingFee);

            BillFee paidFee = new BillFee();
            paidFee.copy(bookingFee);
            paidFee.setCreatedAt(new Date());
            paidFee.setCreater(user);
            paidFee.setBill(paidBill);
            paidFee.setBillItem(paidItem);
            billFeeFacade.create(paidFee);
            paidBill.getBillFees().add(paidFee);
            paidItem.getBillFees().add(paidFee);

            // The totals of the booking are kept for each item.
            BillItem owner = bookingFee.getBillItem();
            if (owner != null) {
                int at = indexOf(changedItems, owner);
                if (at < 0) {
                    at = changedItems.size();
                    changedItems.add(owner);
                    itemTotals.add(new Totals());
                }
                itemTotals.get(at).add(bookingFee, discountValue);
            }
            Item service = bookingFee.getFee() instanceof ItemFee ? ((ItemFee) bookingFee.getFee()).getItem() : null;
            if (service != null && service.equals(paidItem.getItem())) {
                paidTotals.add(bookingFee, discountValue);
            }
        }
        for (int i = 0; i < changedItems.size(); i++) {
            BillItem shown = changedItems.get(i);
            itemTotals.get(i).setOn(shown);
            for (BillItem pageItem : bookingItems) {
                if (sameRecord(pageItem, shown)) {
                    itemTotals.get(i).setOn(pageItem);
                    shown = pageItem;
                }
            }
            saveItemValues(shown);
        }
        if (paidTotals.fees > 0) {
            paidTotals.setOn(paidItem);
            saveItemValues(paidItem);
        }
    }

    /** Saves the totals and the fee shares of the item. */
    public void saveItemValues(BillItem item) {
        BillItem saved = billItemFacade.find(item.getId());
        if (saved == null) {
            return;
        }
        saved.setGrossValue(item.getGrossValue());
        saved.setNetValue(item.getNetValue());
        saved.setDiscount(item.getDiscount());
        saved.setHospitalFee(item.getHospitalFee());
        saved.setStaffFee(item.getStaffFee());
    }

    public void saveReprinted(Bill bill) {
        Bill saved = savedBill(bill.getId());
        saved.setDuplicatedPrinted(bill.isDuplicatedPrinted());
        saved.setDuplicatePrintedAt(bill.getDuplicatePrintedAt());
        saved.setDuplicatePrintedUser(bill.getDuplicatePrintedUser());
    }

    /** Saves the amounts that the page shows: the fees, the items and the totals of the booking. */
    public void saveShownAmounts(Bill booking) {
        for (BillFee fee : booking.getBillFees()) {
            saveFeeValues(fee);
        }
        for (BillItem item : booking.getBillItems()) {
            saveItemValues(item);
        }
        saveTotals(savedBill(booking.getId()), booking.getTotal(), booking.getDiscount(), booking.getNetTotal());
    }

    /** Removes an added item with its fees, and saves the amounts that the page shows after that. */
    public void removeItem(Bill booking, BillItem item) {
        Bill saved = savedBill(booking.getId());
        BillItem savedItem = billItemFacade.find(item.getId());
        if (savedItem != null && savedItem.getBill() != null && saved.getId().equals(savedItem.getBill().getId())) {
            for (BillFee fee : findFees(saved)) {
                if (sameRecord(fee.getBillItem(), savedItem)) {
                    saved.getBillFees().remove(fee);
                    savedItem.getBillFees().remove(fee);
                    billFeeFacade.remove(fee);
                }
            }
            saved.getBillItems().remove(savedItem);
            billItemFacade.remove(savedItem);
        }
        saveShownAmounts(booking);
    }

    /** Saves a fee that the user changed, and the totals of the booking and its items. */
    public void saveChangedFee(Bill booking, BillFee changedFee) {
        saveFeeValues(changedFee);
        Bill saved = savedBill(booking.getId());
        List<BillFee> fees = findFees(saved);
        double gross = 0;
        double net = 0;
        for (BillItem item : saved.getBillItems()) {
            Totals itemTotals = new Totals();
            double itemHospitalFee = 0;
            double itemStaffFee = 0;
            for (BillFee fee : fees) {
                if (fee.getFee() == null || fee.isRetired() || !sameRecord(fee.getBillItem(), item)) {
                    continue;
                }
                itemTotals.add(fee, 0);
                if (fee.getStaff() != null || fee.getSpeciality() != null) {
                    itemStaffFee += fee.getFeeGrossValue();
                } else {
                    itemHospitalFee += fee.getFeeGrossValue();
                }
            }
            item.setGrossValue(itemTotals.gross);
            item.setNetValue(itemTotals.net);
            item.setHospitalFee(itemHospitalFee);
            item.setStaffFee(itemStaffFee);
        }
        for (BillFee fee : fees) {
            if (fee.getFee() != null) {
                gross += fee.getFeeGrossValue();
                net += fee.getFeeValue();
            }
        }
        saveTotals(saved, gross, gross - net, net);
    }

    /** All saved fees of the bill. A failed read throws. */
    public List<BillFee> findFees(Bill bill) {
        Map<String, Object> params = new HashMap<>();
        params.put("id", bill.getId());
        return billFeeFacade.findByJpql("select bf from BillFee bf where bf.bill.id = :id order by bf.id", params, Collections.emptyMap());
    }

    /** The next read takes the bill, its item and its rows from the database. */
    public void readAgain(Bill bill, BillItem item) {
        billFacade.evictFromSharedCache(bill.getId());
        billItemFacade.evictFromSharedCache(item.getId());
    }

    private static void saveTotals(Bill saved, double total, double discount, double netTotal) {
        saved.setTotal(total);
        saved.setDiscount(discount);
        saved.setNetTotal(netTotal);
    }

    /** Sets the discounted values on the fee and returns the discount given now. */
    private static double applyDiscount(BillFee fee, PriceMatrix discount) {
        if (discount == null) {
            return 0;
        }
        double value = 0;
        if (fee.getFee() instanceof ItemFee && ((ItemFee) fee.getFee()).isDiscountAllowed()) {
            value = fee.getFeeValue() * (discount.getDiscountPercent() / 100);
            fee.setFeeDiscount(value);
            fee.setFeeGrossValue(fee.getFeeValue());
        }
        fee.setFeeValue(fee.getFeeGrossValue() - fee.getFeeDiscount());
        return value;
    }

    private void saveFeeValues(BillFee fee) {
        BillFee saved = billFeeFacade.find(fee.getId());
        if (saved == null) {
            return;
        }
        saved.setFeeGrossValue(fee.getFeeGrossValue());
        saved.setFeeDiscount(fee.getFeeDiscount());
        saved.setFeeValue(fee.getFeeValue());
    }

    private Bill savedBill(Long id) {
        Bill saved = billFacade.find(id);
        if (saved == null) {
            throw new IllegalStateException("The bill to settle is not found.");
        }
        return saved;
    }

    private static int indexOf(List<BillItem> items, BillItem item) {
        for (int i = 0; i < items.size(); i++) {
            if (sameRecord(items.get(i), item)) {
                return i;
            }
        }
        return -1;
    }

    private static boolean sameRecord(BillItem a, BillItem b) {
        return a == b || a != null && b != null && a.getId() != null && Objects.equals(a.getId(), b.getId());
    }

    private static class Totals {

        private int fees;
        private double gross;
        private double net;
        private double discount;

        void add(BillFee fee, double discountValue) {
            fees++;
            gross += fee.getFeeGrossValue();
            net += fee.getFeeValue();
            discount += discountValue;
        }

        void setOn(BillItem item) {
            item.setGrossValue(gross);
            item.setNetValue(net);
            item.setDiscount(discount);
        }
    }
}
