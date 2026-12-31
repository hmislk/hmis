package com.divudi.bean.common;

import com.divudi.core.data.PaymentMethod;
import java.util.List;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import org.junit.jupiter.api.Test;

/**
 * Issue #26262: loading a missing config option reloads the option cache,
 * and the reload calls EnumController.resetPaymentMethods(). That used to
 * null the list the getter was filling, which caused a NullPointerException.
 */
class EnumControllerPaymentMethodListsTest {

    /**
     * Stub that behaves like the real controller on the first read of a
     * missing option: it resets the payment method lists.
     */
    private static class ResettingConfigStub extends ConfigOptionApplicationController {

        private final EnumController enumController;
        private boolean resetDone;

        ResettingConfigStub(EnumController enumController) {
            this.enumController = enumController;
        }

        @Override
        public Boolean getBooleanValueByKey(String key, boolean defaultValue) {
            if (!resetDone) {
                resetDone = true;
                enumController.resetPaymentMethods();
            }
            return defaultValue;
        }
    }

    private EnumController newController() {
        EnumController c = new EnumController();
        c.configOptionApplicationController = new ResettingConfigStub(c);
        return c;
    }

    @Test
    void patientDepositListSurvivesResetDuringLoad() {
        List<PaymentMethod> list = newController().getPaymentMethodsForPatientDeposit();
        assertNotNull(list);
        assertEquals(PaymentMethod.values().length, list.size());
    }

    @Test
    void patientDepositRefundAndCancelListsSurviveResetDuringLoad() {
        assertNotNull(newController().getPaymentMethodsForPatientDepositRefund());
        assertNotNull(newController().getPaymentMethodsForPatientDepositCancel());
    }

    @Test
    void opdBillingListSurvivesResetDuringLoad() {
        List<PaymentMethod> list = newController().getPaymentMethodsForOpdBilling();
        assertNotNull(list);
        assertEquals(PaymentMethod.values().length, list.size());
    }

    @Test
    void channelClinicAndOpticianBillsDoNotOfferPatientDeposit() {
        EnumController c = newController();
        assertFalse(c.getPaymentMethodsForChanneling().contains(PaymentMethod.PatientDeposit));
        assertFalse(c.getPaymentMethodsForChannelSettling().contains(PaymentMethod.PatientDeposit));
        assertFalse(c.getPaymentMethodsForOpticianSale().contains(PaymentMethod.PatientDeposit));
        assertFalse(c.getPaymentMethodsForOpticianRepair().contains(PaymentMethod.PatientDeposit));
        assertEquals(PaymentMethod.values().length - 1, c.getPaymentMethodsForChanneling().size());
        assertEquals(PaymentMethod.values().length - 2, c.getPaymentMethodsForChannelSettling().size());
    }

    @Test
    void opdPharmacyAndChannelReportsKeepPatientDeposit() {
        EnumController c = newController();
        c.getPaymentMethodsForOpticianSale();
        c.getPaymentMethodsForOpticianRepair();
        assertTrue(c.getPaymentMethodsForOpdBilling().contains(PaymentMethod.PatientDeposit));
        assertTrue(c.getPaymentMethodsForPharmacyBilling().contains(PaymentMethod.PatientDeposit));
        assertTrue(c.getPaymentMethodsForChannelReports().contains(PaymentMethod.PatientDeposit));
        assertFalse(c.getPaymentMethodsForChannelSettling().contains(PaymentMethod.PatientDeposit));
    }
}
