package com.divudi.service;

import com.divudi.bean.common.ConfigOptionApplicationController;
import com.divudi.core.data.BooleanMessage;
import com.divudi.core.data.PaymentMethod;
import com.divudi.core.data.dataStructure.ComponentDetail;
import com.divudi.core.data.dataStructure.PaymentMethodData;
import com.divudi.core.entity.Bill;
import com.divudi.core.entity.PaymentScheme;
import com.divudi.core.entity.membership.RestrictedPaymentMethod;
import com.divudi.core.facade.RestrictedPaymentMethodFacade;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import javax.ejb.EJB;
import javax.ejb.Stateless;
import javax.inject.Inject;

/**
 *
 * @author Dr M H B Ariyaratne
 *
 */
@Stateless
public class DiscountSchemeValidationService {

    @Inject
    ConfigOptionApplicationController configOptionApplicationController;

    @EJB
    RestrictedPaymentMethodFacade restrictedPaymentMethodFacade;

    /**
     * True when the scheme has a minimum bill value and the bill gross total (before discount)
     * is below it. A null scheme, or a null, zero or negative minimum, means no minimum.
     * A gross total equal to the minimum qualifies.
     */
    public static boolean isBelowMinimumBillValue(PaymentScheme scheme, double grossTotal) {
        if (scheme == null || scheme.getMinimumBillValue() == null) {
            return false;
        }
        double minimum = scheme.getMinimumBillValue();
        if (minimum <= 0) {
            return false;
        }
        BigDecimal roundedGross = BigDecimal.valueOf(grossTotal).setScale(2, RoundingMode.HALF_UP);
        return roundedGross.doubleValue() < minimum;
    }

    /**
     * Sum of the amounts of every row of a multiple payment, counting only the amount of the method
     * chosen for that row.
     */
    public static double sumOfMultiplePayments(PaymentMethodData pmd) {
        double sum = 0.0;
        if (pmd == null || pmd.getPaymentMethodMultiple() == null
                || pmd.getPaymentMethodMultiple().getMultiplePaymentMethodComponentDetails() == null) {
            return sum;
        }
        for (ComponentDetail cd : pmd.getPaymentMethodMultiple().getMultiplePaymentMethodComponentDetails()) {
            if (cd == null || cd.getPaymentMethod() == null || cd.getPaymentMethodData() == null) {
                continue;
            }
            PaymentMethodData d = cd.getPaymentMethodData();
            switch (cd.getPaymentMethod()) {
                case Cash:
                    sum += d.getCash().getTotalValue();
                    break;
                case Card:
                    sum += d.getCreditCard().getTotalValue();
                    break;
                case Cheque:
                    sum += d.getCheque().getTotalValue();
                    break;
                case ewallet:
                    sum += d.getEwallet().getTotalValue();
                    break;
                case PatientDeposit:
                    sum += d.getPatient_deposit().getTotalValue();
                    break;
                case Slip:
                    sum += d.getSlip().getTotalValue();
                    break;
                case Staff:
                    sum += d.getStaffCredit().getTotalValue();
                    break;
                case Staff_Welfare:
                    sum += d.getStaffWelfare().getTotalValue();
                    break;
                case OnlineSettlement:
                    sum += d.getOnlineSettlement().getTotalValue();
                    break;
                case IOU:
                case YouOweMe:
                    sum += d.getIou().getTotalValue();
                    break;
                default:
                    break;
            }
        }
        return sum;
    }

    /**
     * One tolerance for every "payment equals the new net total" check of the minimum bill value
     * rule (#26449). The same value as the existing multiple payment check in pharmacy retail sale.
     */
    public static final double PAYMENT_MATCH_TOLERANCE = 1.0;

    /**
     * The amount the cashier entered for a single non-cash payment method. Returns 0 when the
     * method has no entered amount (for example Cash, OnCall) or when nothing was entered.
     */
    public static double enteredSinglePaymentAmount(PaymentMethod pm, PaymentMethodData pmd) {
        if (pm == null || pmd == null) {
            return 0.0;
        }
        switch (pm) {
            case Card:
                return pmd.getCreditCard().getTotalValue();
            case Cheque:
                return pmd.getCheque().getTotalValue();
            case ewallet:
                return pmd.getEwallet().getTotalValue();
            case Slip:
                return pmd.getSlip().getTotalValue();
            case OnlineSettlement:
                return pmd.getOnlineSettlement().getTotalValue();
            case Agent:
            case PatientDeposit:
                return pmd.getPatient_deposit().getTotalValue();
            case Staff:
                return pmd.getStaffCredit().getTotalValue();
            case Staff_Welfare:
                return pmd.getStaffWelfare().getTotalValue();
            case Credit:
                return pmd.getCredit().getTotalValue();
            case IOU:
                return pmd.getIou().getTotalValue();
            default:
                return 0.0;
        }
    }

    /**
     * After the scheme discount is withheld: true when the entered non-cash payment still matches the
     * new net total. Multiple Payment Methods: the sum of the rows must match. Any single non-cash
     * method: the entered amount must match; a method with no entered amount settles at the new total.
     * Cash is not checked here, because each screen has its own cash-tendered rule.
     */
    public static boolean nonCashPaymentMatchesNewNetTotal(PaymentMethod pm, PaymentMethodData pmd, double newNetTotal) {
        if (pm == null || pm == PaymentMethod.Cash) {
            return true;
        }
        if (pm == PaymentMethod.MultiplePaymentMethods) {
            return Math.abs(newNetTotal - sumOfMultiplePayments(pmd)) <= PAYMENT_MATCH_TOLERANCE;
        }
        double entered = enteredSinglePaymentAmount(pm, pmd);
        if (entered <= 0.0) {
            return true;
        }
        return Math.abs(newNetTotal - entered) <= PAYMENT_MATCH_TOLERANCE;
    }

    public BooleanMessage validateDiscountScheme(Bill bill, PaymentMethodData pmd) {
        BooleanMessage validated = new BooleanMessage();
        if (bill == null) {
            validated.setFlag(false);
            validated.setMessage("Bill is missing.");
            return validated;
        }
        if (bill.getPaymentMethod() == null) {
            validated.setFlag(false);
            validated.setMessage("Payment Method is missing.");
            return validated;
        }
        if (bill.getPaymentScheme() == null) {
            validated.setFlag(true);
            validated.setMessage("No Discount Scheme. Therefore nothing to validate.");
            return validated;
        }
        return validateDiscountScheme(bill.getPaymentMethod(), bill.getPaymentScheme(), pmd);
    }

    public BooleanMessage validateDiscountScheme(PaymentMethod paymentMethod, PaymentScheme discountScheme, PaymentMethodData pmd) {
        BooleanMessage validated = new BooleanMessage();
        validated.setFlag(true);
        validated.setMessage("No error in validating discount scheme.");
        if (paymentMethod == null) {
            validated.setFlag(false);
            validated.setMessage("Payment Method is missing.");
            return validated;
        }
        if (discountScheme == null) {
            validated.setFlag(true);
            validated.setMessage("No Discount Scheme. Therefore nothing to validate.");
            return validated;
        }

        BooleanMessage restrictedCheck = validateNotRestrictedPaymentMethod(paymentMethod, discountScheme, pmd);
        if (!restrictedCheck.isFlag()) {
            return restrictedCheck;
        }

        if (discountScheme.isStaffRequired()) {
            BooleanMessage validateStaffRequirement = validateDiscountSchemeForStaffRequired(paymentMethod, discountScheme, pmd);
            if (!validateStaffRequirement.isFlag()) {
                return validateStaffRequirement;
            }
        }

        return validated;
    }

    public BooleanMessage validateDiscountScheme(PaymentMethod paymentMethod, PaymentScheme discountScheme) {
        BooleanMessage validated = new BooleanMessage();
        validated.setFlag(true);
        validated.setMessage("No error in validating discount scheme.");
        if (paymentMethod == null) {
            validated.setFlag(false);
            validated.setMessage("Payment Method is missing.");
            return validated;
        }
        if (discountScheme == null) {
            validated.setFlag(true);
            validated.setMessage("No Discount Scheme. Therefore nothing to validate.");
            return validated;
        }

        BooleanMessage restrictedCheck = validateNotRestrictedPaymentMethod(paymentMethod, discountScheme, null);
        if (!restrictedCheck.isFlag()) {
            return restrictedCheck;
        }

        if (discountScheme.isStaffRequired()) {
            BooleanMessage validateStaffRequirement = validateDiscountSchemeForStaffRequired(paymentMethod, discountScheme);
            if (!validateStaffRequirement.isFlag()) {
                return validateStaffRequirement;
            }
        }

        return validated;
    }

    public BooleanMessage validateDiscountSchemeForStaffRequired(PaymentMethod paymentMethod, PaymentScheme discountScheme, PaymentMethodData pmd) {
        BooleanMessage validated = new BooleanMessage();
        if (paymentMethod == PaymentMethod.MultiplePaymentMethods) {
            if (pmd == null || pmd.getPaymentMethodMultiple() == null || pmd.getPaymentMethodMultiple().getMultiplePaymentMethodComponentDetails() == null) {
                validated.setFlag(false);
                validated.setMessage("Invalid multiple payment method data.");
                return validated;
            }
            for (ComponentDetail cd : pmd.getPaymentMethodMultiple().getMultiplePaymentMethodComponentDetails()) {

                boolean staffPaymentMethodsAreAllowedInsideMultiplePayments = configOptionApplicationController.getBooleanValueByKey("Staff Payment Methods Are Allowed Inside Multiple Payments", true);
                if (!staffPaymentMethodsAreAllowedInsideMultiplePayments) {
                    if (cd.getPaymentMethod() == PaymentMethod.Staff || cd.getPaymentMethod() == PaymentMethod.Staff_Welfare) {
                        validated.setFlag(false);
                        validated.setMessage("Discount scheme can NOT be applied for Multiple Payment Methods.");
                        return validated;
                    }
                }
            }
        } else if (paymentMethod == PaymentMethod.Staff || paymentMethod == PaymentMethod.Staff_Welfare) {
            validated.setFlag(true);
            validated.setMessage("Discount scheme is validated against Payment Method.");
            return validated;
        } else {
            validated.setFlag(false);
            validated.setMessage("Discount scheme " + discountScheme.getName() + " can NOT be allowed with the payment method " + paymentMethod.getLabel());
            return validated;
        }
        return validated;
    }



    public BooleanMessage validateDiscountSchemeForStaffRequired(PaymentMethod paymentMethod, PaymentScheme discountScheme) {
        BooleanMessage validated = new BooleanMessage();
        if (paymentMethod == PaymentMethod.MultiplePaymentMethods) {
                validated.setFlag(false);
                validated.setMessage("Invalid multiple payment method data.");
                return validated;
        } else if (paymentMethod == PaymentMethod.Staff || paymentMethod == PaymentMethod.Staff_Welfare) {
            validated.setFlag(true);
            validated.setMessage("Discount scheme is validated against Payment Method.");
            return validated;
        } else {
            validated.setFlag(false);
            validated.setMessage("Discount scheme " + discountScheme.getName() + " can NOT be allowed with the payment method " + paymentMethod.getLabel());
            return validated;
        }
    }

    public BooleanMessage validateNotRestrictedPaymentMethod(PaymentMethod paymentMethod, PaymentScheme discountScheme, PaymentMethodData pmd) {
        BooleanMessage validated = new BooleanMessage();
        validated.setFlag(true);
        validated.setMessage("No restricted payment method.");

        if (paymentMethod == null || discountScheme == null) {
            return validated;
        }

        List<PaymentMethod> restricted = loadRestrictedPaymentMethods(discountScheme);
        if (restricted == null || restricted.isEmpty()) {
            return validated;
        }

        if (paymentMethod == PaymentMethod.MultiplePaymentMethods) {
            if (pmd != null
                    && pmd.getPaymentMethodMultiple() != null
                    && pmd.getPaymentMethodMultiple().getMultiplePaymentMethodComponentDetails() != null) {
                for (ComponentDetail cd : pmd.getPaymentMethodMultiple().getMultiplePaymentMethodComponentDetails()) {
                    if (cd != null && cd.getPaymentMethod() != null && restricted.contains(cd.getPaymentMethod())) {
                        validated.setFlag(false);
                        validated.setMessage("Payment method " + cd.getPaymentMethod().getLabel()
                                + " is restricted for discount scheme " + discountScheme.getName() + ".");
                        return validated;
                    }
                }
            }
        } else if (restricted.contains(paymentMethod)) {
            validated.setFlag(false);
            validated.setMessage("Payment method " + paymentMethod.getLabel()
                    + " is restricted for discount scheme " + discountScheme.getName() + ".");
            return validated;
        }

        return validated;
    }

    private List<PaymentMethod> loadRestrictedPaymentMethods(PaymentScheme discountScheme) {
        if (discountScheme == null || discountScheme.getId() == null) {
            return null;
        }
        String jpql = "SELECT r FROM RestrictedPaymentMethod r "
                + " WHERE r.retired = false "
                + " AND r.paymentScheme = :ps";
        Map<String, Object> params = new HashMap<>();
        params.put("ps", discountScheme);
        List<RestrictedPaymentMethod> rows = restrictedPaymentMethodFacade.findByJpql(jpql, params);
        if (rows == null || rows.isEmpty()) {
            return null;
        }
        List<PaymentMethod> methods = new java.util.ArrayList<>();
        for (RestrictedPaymentMethod r : rows) {
            if (r.getPaymentMethod() != null) {
                methods.add(r.getPaymentMethod());
            }
        }
        return methods;
    }

}
