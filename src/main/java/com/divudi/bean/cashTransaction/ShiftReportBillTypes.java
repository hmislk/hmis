package com.divudi.bean.cashTransaction;

import com.divudi.core.data.BillFinanceType;
import com.divudi.core.data.BillTypeAtomic;
import com.divudi.core.data.CountedServiceType;
import com.divudi.core.data.ServiceType;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * The bill types that the cashier shift reports put in each department. The
 * Cashier Shift End Summary (cashier side) and the All Cashier Shift End
 * Detail (accountant side) use the same lists, so both reports give the same
 * totals for a shift.
 */
public final class ShiftReportBillTypes {

    private ShiftReportBillTypes() {
    }

    private static boolean movesCash(BillTypeAtomic bta) {
        return bta.getBillFinanceType() == BillFinanceType.CASH_IN
                || bta.getBillFinanceType() == BillFinanceType.CASH_OUT;
    }

    /**
     * OPD bills, cancellations and refunds (packages included). The laboratory
     * bills through OPD, so lab income is here. Credit settlements are left
     * out.
     */
    public static List<BillTypeAtomic> opdIncome() {
        List<BillTypeAtomic> list = new ArrayList<>();
        for (BillTypeAtomic bta : BillTypeAtomic.values()) {
            if (bta.getServiceType() == ServiceType.OPD
                    && movesCash(bta)
                    && bta.getCountedServiceType() != CountedServiceType.CREDIT_SETTLE_BY_COMPANY
                    && bta.getCountedServiceType() != CountedServiceType.CREDIT_SETTLE_BY_PATIENT) {
                list.add(bta);
            }
        }
        return list;
    }

    /**
     * Channelling bills (consultant and scanning sessions), cancellations and
     * refunds. Doctor payments and credit company payments are left out.
     */
    public static List<BillTypeAtomic> channellingIncome() {
        List<BillTypeAtomic> list = new ArrayList<>();
        for (BillTypeAtomic bta : BillTypeAtomic.values()) {
            if (bta.getServiceType() == ServiceType.CHANNELLING
                    && movesCash(bta)
                    && bta.getCountedServiceType() == CountedServiceType.CHANNELLING) {
                list.add(bta);
            }
        }
        return list;
    }

    /**
     * Pharmacy sales, including sale-for-cashier bills settled at the cashier,
     * with their cancellations and refunds. Based on the bill types of the
     * Cashier Summary reports (SearchController), with every sale type that
     * takes a payment (including sale without stock) and every reversal of
     * those sales (cancellations, refunds, and the cancellation of a refund).
     * Purchases, GRNs, donations, orders and credit company payments are not
     * income and are left out.
     */
    public static List<BillTypeAtomic> pharmacyIncome() {
        return new ArrayList<>(Arrays.asList(
                // Collections
                BillTypeAtomic.PHARMACY_RETAIL_SALE,
                BillTypeAtomic.PHARMACY_RETAIL_SALE_PREBILL_SETTLED_AT_CASHIER,
                BillTypeAtomic.PHARMACY_WHOLESALE,
                BillTypeAtomic.PHARMACY_SALE_WITHOUT_STOCK,
                BillTypeAtomic.PHARMACY_RETAIL_SALE_WITHOUT_STOCKS,
                // Cancellations
                BillTypeAtomic.PHARMACY_RETAIL_SALE_CANCELLED,
                BillTypeAtomic.PHARMACY_WHOLESALE_CANCELLED,
                BillTypeAtomic.PHARMACY_SALE_WITHOUT_STOCK_CANCELLED,
                // A cancelled refund gives the money back to income.
                BillTypeAtomic.PHARMACY_RETURN_ITEMS_AND_PAYMENTS_CANCELLATION,
                // Refunds
                BillTypeAtomic.PHARMACY_RETAIL_SALE_REFUND,
                BillTypeAtomic.PHARMACY_RETAIL_SALE_RETURN_ITEMS_AND_PAYMENTS,
                BillTypeAtomic.PHARMACY_RETAIL_SALE_RETURN_ITEM_PAYMENTS,
                BillTypeAtomic.PHARMACY_WHOLESALE_REFUND,
                BillTypeAtomic.PHARMACY_SALE_WITHOUT_STOCK_REFUND));
    }

    /**
     * Inward money received: deposits, payments, post final bill payments,
     * appointments, with their cancellations and refunds. Services added to a
     * BHT are paid through these bills.
     */
    public static List<BillTypeAtomic> inwardIncome() {
        List<BillTypeAtomic> list = new ArrayList<>();
        for (BillTypeAtomic bta : BillTypeAtomic.values()) {
            if (bta.getServiceType() == ServiceType.INWARD
                    && movesCash(bta)
                    && bta.getCountedServiceType() == CountedServiceType.INWARD
                    && bta != BillTypeAtomic.INWARD_SERVICE_PROFESSIONAL_PAYMENT_BILL) {
                list.add(bta);
            }
        }
        return list;
    }

    public static List<BillTypeAtomic> channellingDoctorPayment() {
        return BillTypeAtomic.findByCountedServiceType(CountedServiceType.CHANNELLING_PROFESSIONAL_PAYMENT);
    }

    public static List<BillTypeAtomic> channellingDoctorPaymentReturn() {
        return BillTypeAtomic.findByCountedServiceType(CountedServiceType.CHANNELLING_PROFESSIONAL_PAYMENT_RETURN);
    }

    /**
     * Inward doctor payments. Selected by counted service type, not by finance
     * type, because PROFESSIONAL_PAYMENT_FOR_STAFF_FOR_INWARD_SERVICE is marked
     * CASH_IN although it pays money out. The old (deprecated) inward payment
     * bill type is kept so older shifts still show.
     */
    public static List<BillTypeAtomic> inwardDoctorPayment() {
        List<BillTypeAtomic> list = new ArrayList<>(
                BillTypeAtomic.findByCountedServiceType(CountedServiceType.INWARD_PROFESSIONAL_PAYMENT));
        list.add(BillTypeAtomic.INWARD_SERVICE_PROFESSIONAL_PAYMENT_BILL);
        return list;
    }

    public static List<BillTypeAtomic> inwardDoctorPaymentReturn() {
        return BillTypeAtomic.findByCountedServiceType(CountedServiceType.INWARD_PROFESSIONAL_PAYMENT_RETURN);
    }
}
