package com.divudi.service.channel;

import com.divudi.core.data.PaymentMethod;
import com.divudi.core.data.dataStructure.ComponentDetail;
import com.divudi.core.data.dataStructure.PaymentMethodData;
import com.divudi.core.entity.Department;
import com.divudi.core.entity.Institution;
import com.divudi.core.entity.Payment;
import com.divudi.core.entity.WebUser;
import com.divudi.service.MultiplePaymentSplitService;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;

/**
 * Builds the unsaved payment rows of a channel credit settle.
 */
public final class ChannelSettlePaymentRows {

    public static final String NO_SPLIT_DETAILS_MESSAGE = "No Details on multiple payment methods given";

    private ChannelSettlePaymentRows() {
    }

    /**
     * The one place that decides between one row per entered part and one row for the whole amount.
     */
    public static boolean usesSplitRows(PaymentMethod settleMethod, PaymentMethod pageMethod) {
        return pageMethod == PaymentMethod.MultiplePaymentMethods;
    }

    /**
     * One row for each part that the cashier entered, with its own amount.
     *
     * @throws ChannelCreditSettleException when there is no part, or a part has no payment method
     */
    public static List<Payment> splitRows(PaymentMethodData data, Institution creditCompany,
            Institution institution, Department department, WebUser user) {
        List<Payment> rows = new ArrayList<>();
        if (data == null || data.getPaymentMethodMultiple().getMultiplePaymentMethodComponentDetails().isEmpty()) {
            throw new ChannelCreditSettleException(NO_SPLIT_DETAILS_MESSAGE);
        }
        for (ComponentDetail cd : data.getPaymentMethodMultiple().getMultiplePaymentMethodComponentDetails()) {
            if (cd == null || cd.getPaymentMethod() == null) {
                throw new ChannelCreditSettleException(NO_SPLIT_DETAILS_MESSAGE);
            }
            Payment p = newRow(cd.getPaymentMethod(), institution, department, user);
            PaymentMethodData part = cd.getPaymentMethodData();
            switch (cd.getPaymentMethod()) {
                case Card:
                    p.setBank(part.getCreditCard().getInstitution());
                    p.setCreditCardRefNo(part.getCreditCard().getNo());
                    p.setPaidValue(part.getCreditCard().getTotalValue());
                    break;
                case Cheque:
                    p.setChequeDate(part.getCheque().getDate());
                    p.setChequeRefNo(part.getCheque().getNo());
                    p.setPaidValue(part.getCheque().getTotalValue());
                    break;
                case Cash:
                    p.setPaidValue(part.getCash().getTotalValue());
                    break;
                case ewallet:
                case OnlineSettlement:
                    // Each part keeps its own amount, so reports show it under its own method
                    p.setPaidValue(MultiplePaymentSplitService.lineAmount(cd));
                    break;
                case Slip:
                    p.setPaidValue(MultiplePaymentSplitService.lineAmount(cd));
                    p.setBank(part.getSlip().getInstitution());
                    p.setRealizedAt(part.getSlip().getDate());
                    break;
                case Agent:
                case Credit:
                    p.setInstitution(creditCompany);
                    break;
                default:
                    break;
            }
            rows.add(p);
        }
        return rows;
    }

    /**
     * One row for the whole amount. The settle service sets the amount from the locked booking.
     */
    public static List<Payment> singleRow(PaymentMethod method, PaymentMethodData data, Institution creditCompany,
            Institution institution, Department department, WebUser user) {
        Payment p = newRow(method, institution, department, user);
        switch (method) {
            case Card:
                p.setBank(data.getCreditCard().getInstitution());
                p.setCreditCardRefNo(data.getCreditCard().getNo());
                break;
            case Cheque:
                p.setChequeDate(data.getCheque().getDate());
                p.setChequeRefNo(data.getCheque().getNo());
                break;
            case ewallet:
            case Agent:
            case Credit:
                p.setInstitution(creditCompany);
                break;
            default:
                break;
        }
        List<Payment> rows = new ArrayList<>();
        rows.add(p);
        return rows;
    }

    /**
     * The one row of the By Date and By Month pages. It differs from {@link #singleRow}: only Agent
     * takes another institution (the agency), and Slip has its bank and date. The settle service sets
     * the amount.
     */
    public static List<Payment> pageSingleRow(PaymentMethod method, PaymentMethodData data, Institution agency,
            Institution institution, Department department, WebUser user) {
        Payment p = newRow(method, institution, department, user);
        switch (method) {
            case Card:
                p.setBank(data.getCreditCard().getInstitution());
                p.setCreditCardRefNo(data.getCreditCard().getNo());
                break;
            case Cheque:
                p.setChequeDate(data.getCheque().getDate());
                p.setChequeRefNo(data.getCheque().getNo());
                break;
            case Agent:
                p.setInstitution(agency);
                break;
            case Slip:
                p.setBank(data.getSlip().getInstitution());
                p.setRealizedAt(data.getSlip().getDate());
                break;
            default:
                break;
        }
        List<Payment> rows = new ArrayList<>();
        rows.add(p);
        return rows;
    }

    private static Payment newRow(PaymentMethod method, Institution institution, Department department, WebUser user) {
        Payment p = new Payment();
        p.setInstitution(institution);
        p.setDepartment(department);
        p.setCreatedAt(new Date());
        p.setCreater(user);
        p.setPaymentMethod(method);
        return p;
    }
}
