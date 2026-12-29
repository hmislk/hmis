package com.divudi.service.channel;

import com.divudi.core.data.PaymentMethod;
import com.divudi.core.data.dataStructure.ComponentDetail;
import com.divudi.core.data.dataStructure.PaymentMethodData;
import com.divudi.core.entity.Payment;
import com.divudi.service.MultiplePaymentSplitService;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

/**
 * The rules of a split (Multiple Payment Methods) settle of a channel credit booking on the old
 * booking pages.
 *
 * <p>Only the methods in {@link #ALLOWED_METHODS} can be a part. Each is money received now and
 * needs no balance change. Credit methods are never a part of a split (multiple payment
 * policy).</p>
 */
public final class ChannelSettleSplitRules {

    public static final List<PaymentMethod> ALLOWED_METHODS = Collections.unmodifiableList(Arrays.asList(
            PaymentMethod.Cash, PaymentMethod.Card, PaymentMethod.Cheque, PaymentMethod.Slip, PaymentMethod.ewallet));

    static final String NO_METHOD_MESSAGE = "Select a payment method for every payment part.";
    static final String NO_AMOUNT_MESSAGE = "Enter an amount above zero for every payment part.";

    private ChannelSettleSplitRules() {
    }

    /**
     * @return why the entered parts cannot settle this net total, or null when they can
     */
    public static String componentsError(List<ComponentDetail> parts, double netTotal) {
        if (parts == null || parts.isEmpty()) {
            return ChannelSettlePaymentRows.NO_SPLIT_DETAILS_MESSAGE;
        }
        long sum = 0;
        for (ComponentDetail cd : parts) {
            if (cd == null || cd.getPaymentMethod() == null) {
                return NO_METHOD_MESSAGE;
            }
            if (!ALLOWED_METHODS.contains(cd.getPaymentMethod())) {
                return refusedMethodMessage(cd.getPaymentMethod());
            }
            long amount = cents(MultiplePaymentSplitService.lineAmount(cd));
            if (amount <= 0) {
                return NO_AMOUNT_MESSAGE;
            }
            String detailError = detailError(cd);
            if (detailError != null) {
                return detailError;
            }
            sum += amount;
        }
        return sumError(sum, netTotal);
    }

    /**
     * The same method and amount rules on the payment rows, against the net total of the request.
     *
     * @return why the rows cannot be saved, or null when they can
     */
    public static String rowsError(List<Payment> rows, double netTotal) {
        long sum = 0;
        for (Payment p : rows) {
            if (p.getPaymentMethod() == null) {
                return NO_METHOD_MESSAGE;
            }
            if (!ALLOWED_METHODS.contains(p.getPaymentMethod())) {
                return refusedMethodMessage(p.getPaymentMethod());
            }
            long amount = cents(p.getPaidValue());
            if (amount <= 0) {
                return NO_AMOUNT_MESSAGE;
            }
            sum += amount;
        }
        return sumError(sum, netTotal);
    }

    /** The total of the entered parts. */
    public static double entered(List<ComponentDetail> parts) {
        long sum = 0;
        for (ComponentDetail cd : parts) {
            sum += cents(MultiplePaymentSplitService.lineAmount(cd));
        }
        return sum / 100.0;
    }

    /** The part of the net total that is not yet entered. Negative when the parts are too large. */
    public static double remaining(List<ComponentDetail> parts, double netTotal) {
        return (cents(netTotal) - cents(entered(parts))) / 100.0;
    }

    /**
     * Puts the amount that is not yet entered into the part that the cashier has just chosen.
     */
    public static void fillRemaining(List<ComponentDetail> parts, double netTotal) {
        double remaining = remaining(parts, netTotal);
        if (remaining <= 0) {
            return;
        }
        ComponentDetail target = ComponentDetail.autoFillTarget(parts);
        if (target == null) {
            return;
        }
        PaymentMethodData data = target.getPaymentMethodData();
        switch (target.getPaymentMethod()) {
            case Cash:
                data.getCash().setTotalValue(remaining);
                break;
            case Card:
                data.getCreditCard().setTotalValue(remaining);
                break;
            case Cheque:
                data.getCheque().setTotalValue(remaining);
                break;
            case Slip:
                data.getSlip().setTotalValue(remaining);
                break;
            case ewallet:
                data.getEwallet().setTotalValue(remaining);
                break;
            default:
                break;
        }
    }

    private static String detailError(ComponentDetail cd) {
        PaymentMethodData data = cd.getPaymentMethodData();
        switch (cd.getPaymentMethod()) {
            case Card:
                return data.getCreditCard().getInstitution() == null || isBlank(data.getCreditCard().getNo())
                        ? "Please Fill Credit Card Number and Bank" : null;
            case Cheque:
                return data.getCheque().getInstitution() == null || isBlank(data.getCheque().getNo())
                        || data.getCheque().getDate() == null
                        ? "Please select Cheque Number,Bank and Cheque Date" : null;
            case Slip:
                return data.getSlip().getInstitution() == null || data.getSlip().getDate() == null
                        ? "Please Fill Memo,Bank and Slip Date" : null;
            case ewallet:
                // The split component fills "no"; the single-method component can fill either.
                return data.getEwallet().getInstitution() == null
                        || (isBlank(data.getEwallet().getNo()) && isBlank(data.getEwallet().getReferenceNo()))
                        ? "Please Fill eWallet Reference Number and Bank" : null;
            default:
                return null;
        }
    }

    private static String sumError(long sumCents, double netTotal) {
        if (sumCents == cents(netTotal)) {
            return null;
        }
        return String.format("The payment parts (%,.2f) do not add up to the net total (%,.2f).",
                sumCents / 100.0, netTotal);
    }

    private static String refusedMethodMessage(PaymentMethod method) {
        return method.getLabel() + " cannot be a part of a split payment here.";
    }

    private static boolean isBlank(String text) {
        return text == null || text.trim().isEmpty();
    }

    private static long cents(double value) {
        return Math.round(value * 100);
    }
}
