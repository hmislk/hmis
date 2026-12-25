package com.divudi.bean.membership;

import com.divudi.bean.RecordingFacesContext;
import com.divudi.bean.common.ConfigOptionApplicationController;
import com.divudi.bean.common.SessionController;
import com.divudi.bean.common.WebUserController;
import com.divudi.core.data.PaymentMethod;
import com.divudi.core.entity.PaymentScheme;
import com.divudi.core.entity.WebUser;
import com.divudi.core.entity.membership.PaymentSchemeDiscount;
import com.divudi.core.facade.PaymentSchemeFacade;
import com.divudi.service.FlatRateDiscountService;
import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * Issue #26591: which record a save of the Discount Scheme page writes.
 */
class FlatRateSaveTargetTest {

    private final RecordingFacesContext facesContext = new RecordingFacesContext();
    private final List<Long> savedRangeIds = new ArrayList<>();
    private final List<PaymentScheme> updatedSchemes = new ArrayList<>();
    private final PaymentScheme scheme = new PaymentScheme();
    private boolean optionOn = true;

    private final ConfigOptionApplicationController options = new ConfigOptionApplicationController() {
        @Override
        public Boolean getBooleanValueByKey(String key, boolean defaultValue) {
            return optionOn;
        }
    };

    private final SessionController session = new SessionController() {
        @Override
        public WebUser getLoggedUser() {
            return new WebUser();
        }
    };

    private final FlatRateDiscountService service = new FlatRateDiscountService() {
        @Override
        public String saveFlatRateRange(PaymentScheme s, PaymentMethod paymentMethod, Long rangeId,
                Double fromAmount, Double toAmount, Double percentage, WebUser user) {
            savedRangeIds.add(rangeId);
            return "refused";
        }

        @Override
        public List<PaymentSchemeDiscount> fetchAllFlatRateRanges(PaymentScheme s) {
            return new ArrayList<>();
        }

        @Override
        public int updateScheme(PaymentScheme s, WebUser user) {
            updatedSchemes.add(s);
            return 0;
        }
    };

    @BeforeEach
    void setUp() {
        scheme.setId(7L);
        scheme.setName("Scheme");
        facesContext.install();
    }

    @AfterEach
    void tearDown() {
        facesContext.uninstall();
    }

    private static void inject(Object target, Class<?> type, String name, Object value) throws Exception {
        Field field = type.getDeclaredField(name);
        field.setAccessible(true);
        field.set(target, value);
    }

    private FlatRateRangeController rangeController() throws Exception {
        PaymentSchemeController schemes = new PaymentSchemeController() {
            @Override
            public PaymentScheme getCurrent() {
                return scheme;
            }
        };
        FlatRateRangeController controller = new FlatRateRangeController();
        Class<?> type = FlatRateRangeController.class;
        inject(controller, type, "paymentSchemeController", schemes);
        inject(controller, type, "sessionController", session);
        inject(controller, type, "configOptionApplicationController", options);
        inject(controller, type, "webUserController", new WebUserController() {
            @Override
            public boolean hasPrivilege(String privilege) {
                return true;
            }
        });
        inject(controller, type, "flatRateDiscountService", service);
        return controller;
    }

    // Another tab of the same session can have opened a different range since this form was shown.
    @Test
    void saveWritesTheRangeOfTheFormThatWasSubmitted() throws Exception {
        FlatRateRangeController controller = rangeController();
        inject(controller, FlatRateRangeController.class, "editingRangeId", 2L);
        facesContext.requestParameters.put("flatRateSchemeId", "7");
        facesContext.requestParameters.put("flatRateRangeId", "1");

        controller.saveRange();

        assertEquals(1, savedRangeIds.size());
        assertEquals(Long.valueOf(1), savedRangeIds.get(0));
        // A refused save keeps the form on the same range.
        assertEquals(Long.valueOf(1), controller.getEditingRangeId());
    }

    @Test
    void anAddFormNeverChangesASavedRange() throws Exception {
        FlatRateRangeController controller = rangeController();
        inject(controller, FlatRateRangeController.class, "editingRangeId", 2L);
        facesContext.requestParameters.put("flatRateSchemeId", "7");
        facesContext.requestParameters.put("flatRateRangeId", "null");

        controller.saveRange();

        assertEquals(1, savedRangeIds.size());
        assertEquals(null, savedRangeIds.get(0));
    }

    // The service decides whether the tick was removed, so every save of a saved scheme goes through it.
    @Test
    void aSchemeSavedWithTheOptionOffStillRetiresRangesWithItsTick() throws Exception {
        optionOn = false;
        PaymentSchemeController controller = new PaymentSchemeController();
        controller.setSessionController(session);
        controller.setEjbFacade(new PaymentSchemeFacade() {
            @Override
            public List<PaymentScheme> findByJpql(String jpql) {
                return new ArrayList<>();
            }

            @Override
            public List<PaymentScheme> findByJpql(String jpql, Map<String, Object> parameters) {
                return new ArrayList<>();
            }

            @Override
            public void edit(PaymentScheme entity) {
                throw new AssertionError("The scheme must be saved through the flat rate service");
            }
        });
        controller.configOptionApplicationController = options;
        inject(controller, PaymentSchemeController.class, "flatRateDiscountService", service);
        controller.setCurrent(scheme);

        controller.saveSelected();

        assertEquals(1, updatedSchemes.size());
        assertEquals(scheme, updatedSchemes.get(0));
    }
}
