package com.divudi.bean.common;

import com.divudi.core.data.PaymentMethod;
import com.divudi.core.entity.PaymentScheme;
import com.divudi.core.entity.PriceMatrix;
import com.divudi.core.facade.PriceMatrixFacade;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Issue #26591: the channelling lookup, which asks only for "no department",
 * never reads a flat rate range row.
 */
class PriceMatrixChannelFlatRateRangeTest {

    private static final String LOOKUP_OF_OTHER_SCHEMES = "Select i from PaymentSchemeDiscount i"
            + "  where i.retired=false "
            + " and i.paymentScheme=:m "
            + " and i.paymentMethod=:p"
            + " and i.department is null ";

    private static class RecordingFacade extends PriceMatrixFacade {

        String jpql;

        @Override
        public PriceMatrix findFirstByJpql(String jpql, Map<String, Object> parameters) {
            this.jpql = jpql;
            return null;
        }
    }

    private final RecordingFacade facade = new RecordingFacade();
    private final PriceMatrixController controller = new PriceMatrixController();

    @BeforeEach
    void setUp() {
        controller.priceMatrixFacade = facade;
    }

    private String lookupFor(PaymentScheme scheme) {
        controller.fetchPaymentSchemeDiscount(scheme, PaymentMethod.Cash);
        return facade.jpql;
    }

    @Test
    void schemeThatIsNotTickedIsLookedUpAsBefore() {
        assertEquals(LOOKUP_OF_OTHER_SCHEMES, lookupFor(new PaymentScheme()));
        assertEquals(LOOKUP_OF_OTHER_SCHEMES, lookupFor(null));
    }

    @Test
    void tickedSchemeReadsOnlyRowsThatHaveATarget() {
        PaymentScheme scheme = new PaymentScheme();
        scheme.setFlatRate(true);
        String jpql = lookupFor(scheme);
        assertTrue(jpql.startsWith(LOOKUP_OF_OTHER_SCHEMES + " and ("));
        for (String field : new String[]{"billType", "membershipScheme", "toInstitution", "institution",
            "creditCompany", "category", "item"}) {
            assertTrue(jpql.contains("i." + field + " is not null"), field);
        }
    }
}
