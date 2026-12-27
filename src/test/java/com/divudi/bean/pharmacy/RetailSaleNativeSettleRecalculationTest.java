package com.divudi.bean.pharmacy;

import com.divudi.bean.RecordingFacesContext;
import com.divudi.bean.common.ConfigOptionApplicationController;
import com.divudi.bean.common.SessionController;
import com.divudi.core.data.PaymentMethod;
import com.divudi.core.data.BooleanMessage;
import com.divudi.core.data.dataStructure.PaymentMethodData;
import com.divudi.core.data.dto.BillItemData;
import com.divudi.core.entity.Bill;
import com.divudi.core.entity.Department;
import com.divudi.core.entity.PaymentScheme;
import com.divudi.core.entity.PreBill;
import com.divudi.core.entity.UserPreference;
import com.divudi.service.DiscountSchemeValidationService;
import com.divudi.service.FlatRateDiscountService;
import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Predicate;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

/**
 * Issue #26591: the totals of a retail sale are worked out again at Settle, on
 * every window of the screen.
 */
class RetailSaleNativeSettleRecalculationTest {

    private final RecordingFacesContext facesContext = new RecordingFacesContext();

    @BeforeEach
    void setUp() {
        facesContext.install();
    }

    @AfterEach
    void tearDown() {
        facesContext.uninstall();
    }

    private static void inject(Object target, String name, Object value) throws Exception {
        Field field = target.getClass().getDeclaredField(name);
        field.setAccessible(true);
        field.set(target, value);
    }

    private static Object read(Object target, String name) throws Exception {
        Field field = target.getClass().getDeclaredField(name);
        field.setAccessible(true);
        return field.get(target);
    }

    // A cash sale that showed a net total of 1800, with 1800 tendered.
    private Object saleReadyToSettle(String controllerName, FlatRateDiscountService flatRate) throws Exception {
        Object controller = Class.forName("com.divudi.bean.pharmacy." + controllerName).getDeclaredConstructor().newInstance();
        inject(controller, "sessionController", new SessionController() {
            @Override
            public UserPreference getApplicationPreference() {
                return new UserPreference();
            }

            @Override
            public Department getDepartment() {
                return new Department();
            }
        });
        inject(controller, "configOptionApplicationController", new ConfigOptionApplicationController() {
            @Override
            public Boolean getBooleanValueByKey(String key) {
                return false;
            }

            @Override
            public Boolean getBooleanValueByKey(String key, boolean defaultValue) {
                return defaultValue;
            }
        });
        inject(controller, "discountSchemeValidationService", new DiscountSchemeValidationService() {
            @Override
            public BooleanMessage validateDiscountScheme(PaymentMethod method, PaymentScheme scheme, PaymentMethodData data) {
                BooleanMessage valid = new BooleanMessage();
                valid.setFlag(true);
                return valid;
            }
        });
        inject(controller, "flatRateDiscountService", flatRate);
        BillItemData line = new BillItemData();
        line.setQty(-1.0);
        line.setGrossValue(-2000.0);
        line.setNetValue(-1800.0);
        List<BillItemData> lines = new ArrayList<>();
        lines.add(line);
        inject(controller, "billItemDataList", lines);
        Bill preBill = new PreBill();
        preBill.setNetTotal(1800.0);
        inject(controller, "preBill", preBill);
        inject(controller, "paymentMethod", PaymentMethod.Cash);
        inject(controller, "cashPaid", 1800.0);
        return controller;
    }

    private static void settle(Object controller) throws Exception {
        controller.getClass().getMethod("settleBillWithPay").invoke(controller);
    }

    private static final String[] WINDOWS = {"RetailSaleNativeSqlController", "RetailSaleNativeSqlController1",
        "RetailSaleNativeSqlController2", "RetailSaleNativeSqlController3"};

    private static final String[] ALL_WINDOWS = {"RetailSaleNativeSqlController", "RetailSaleNativeSqlController1",
        "RetailSaleNativeSqlController2", "RetailSaleNativeSqlController3", "RetailSaleForCashierNativeSqlController"};

    @Test
    void cashBelowTheRecalculatedNetTotalDoesNotSettle() throws Exception {
        for (String window : WINDOWS) {
            facesContext.messages.clear();
            assertShortCashRefused(window);
        }
    }

    @Test
    void aFailedRecalculationLeavesSettleAvailable() throws Exception {
        for (String window : WINDOWS) {
            facesContext.messages.clear();
            assertLatchReleased(window);
        }
    }

    // The cash field refreshes only the net total and the balance, so it must leave the discounts alone.
    @Test
    void typingTheCashDoesNotChooseARangeAgain() throws Exception {
        for (String window : ALL_WINDOWS) {
            Object controller = saleReadyToSettle(window, new FlatRateDiscountService() {
                @Override
                public boolean isFlatRateApplied(PaymentScheme scheme) {
                    return true;
                }

                @Override
                public void applyToRetailLineData(List<BillItemData> lines, PaymentScheme scheme, PaymentMethod method,
                        Predicate<BillItemData> discountableLine) {
                    lines.get(0).setNetValue(-1900.0);
                }
            });

            controller.getClass().getMethod("setCashPaid", double.class).invoke(controller, 2000.0);

            Bill preBill = (Bill) read(controller, "preBill");
            assertEquals(1800.0, preBill.getNetTotal(), 0.001, window);
            assertEquals(200.0, (Double) read(controller, "balance"), 0.001, window);
        }
    }

    // The range changes the lines and then the next step fails: the lines go back to what the screen shows.
    @Test
    void aFailureHalfWayPutsTheShownDiscountsBack() throws Exception {
        for (String window : WINDOWS) {
            Object controller = saleReadyToSettle(window, new FlatRateDiscountService() {
                @Override
                public boolean isFlatRateApplied(PaymentScheme scheme) {
                    return true;
                }

                @Override
                public void applyToRetailLineData(List<BillItemData> lines, PaymentScheme scheme, PaymentMethod method,
                        Predicate<BillItemData> discountableLine) {
                    lines.get(0).setDiscountValue(0.0);
                    lines.get(0).setNetValue(-2000.0);
                    throw new IllegalStateException("lookup failed");
                }
            });
            @SuppressWarnings("unchecked")
            List<BillItemData> lines = (List<BillItemData>) read(controller, "billItemDataList");
            lines.get(0).setDiscountValue(200.0);

            settle(controller);

            assertEquals(200.0, lines.get(0).getDiscountValue(), 0.001, window);
            assertEquals(-1800.0, lines.get(0).getNetValue(), 0.001, window);
            Bill preBill = (Bill) read(controller, "preBill");
            assertEquals(1800.0, preBill.getNetTotal(), 0.001, window);
            assertEquals(200.0, preBill.getDiscount(), 0.001, window);
        }
    }

    private void assertShortCashRefused(String controllerName) throws Exception {
        Object controller = saleReadyToSettle(controllerName, new FlatRateDiscountService() {
            @Override
            public boolean isFlatRateApplied(PaymentScheme scheme) {
                return true;
            }

            @Override
            public void applyToRetailLineData(List<BillItemData> lines, PaymentScheme scheme, PaymentMethod method,
                    Predicate<BillItemData> discountableLine) {
                // The range changed since the screen was shown: 5% instead of 10%.
                lines.get(0).setNetValue(-1900.0);
            }
        });

        settle(controller);

        assertEquals(1, facesContext.messages.size(), controllerName);
        assertEquals("The discount changed after this bill was shown. The bill is not settled. Check the new amounts and settle again.",
                facesContext.messages.get(0));
        assertFalse((Boolean) read(controller, "billSettlingStarted"), controllerName);
        // The new amounts stay on the screen; the method returns before any save.
        Bill preBill = (Bill) read(controller, "preBill");
        assertEquals(1900.0, preBill.getNetTotal(), 0.001, controllerName);
    }

    // Same net total as shown: the flat rate check passes and the later checks run as before.
    @Test
    void anUnchangedNetTotalProceedsToTheTenderedCheck() throws Exception {
        for (String window : WINDOWS) {
            facesContext.messages.clear();
            Object controller = saleReadyToSettle(window, new FlatRateDiscountService() {
                @Override
                public boolean isFlatRateApplied(PaymentScheme scheme) {
                    return true;
                }

                @Override
                public void applyToRetailLineData(List<BillItemData> lines, PaymentScheme scheme, PaymentMethod method,
                        Predicate<BillItemData> discountableLine) {
                    lines.get(0).setNetValue(-1800.0);
                }
            });
            inject(controller, "cashPaid", 1700.0);

            settle(controller);

            assertEquals(1, facesContext.messages.size(), window);
            assertEquals("Tendered amount is less than net total.", facesContext.messages.get(0), window);
            assertFalse((Boolean) read(controller, "billSettlingStarted"), window);
        }
    }

    private void assertLatchReleased(String controllerName) throws Exception {
        Object controller = saleReadyToSettle(controllerName, new FlatRateDiscountService() {
            @Override
            public boolean isFlatRateApplied(PaymentScheme scheme) {
                throw new IllegalStateException("lookup failed");
            }
        });

        settle(controller);

        assertEquals(1, facesContext.messages.size(), controllerName);
        assertEquals("Could not work out the discount. The bill is not settled. Please try again.", facesContext.messages.get(0));
        assertFalse((Boolean) read(controller, "billSettlingStarted"), controllerName);
    }
}
