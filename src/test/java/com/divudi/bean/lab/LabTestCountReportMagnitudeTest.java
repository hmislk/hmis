package com.divudi.bean.lab;

import static org.junit.jupiter.api.Assertions.assertEquals;

import com.divudi.core.data.BillTypeAtomic;
import com.divudi.core.data.TestWiseCountReport;
import com.divudi.core.data.dto.TestCountDTO;
import com.divudi.core.facade.BillItemFacade;
import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import javax.persistence.TemporalType;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * One investigation, in one period: four sales of 100, one cancellation saved
 * as +100, one cancellation saved as -100, one refund saved as +10 and one
 * refund saved as -10. The count is 2 and each amount is 180.
 */
@DisplayName("Laboratory test count reports: cancellations and refunds with different signs")
class LabTestCountReportMagnitudeTest {

    private static final Pattern SUM = Pattern.compile("sum\\((abs\\()?bi\\.\\w+\\)");
    private static final int MONEY_FIELDS = 7;

    private LaborataryReportController controller;

    @BeforeEach
    void setUp() throws Exception {
        controller = new LaborataryReportController();
        Field field = LaborataryReportController.class.getDeclaredField("billItemFacade");
        field.setAccessible(true);
        field.set(controller, new SignedItems());
    }

    @Test
    void entityReportRemovesEachCancellationAndRefund() {
        controller.processLabTestWiseCountReport();

        assertEquals(1, controller.getTestWiseCounts().size());
        TestWiseCountReport row = controller.getTestWiseCounts().get(0);
        assertEquals(2L, row.getCount());
        assertAmounts(row.getHosFee(), row.getCcFee(), row.getProFee(), row.getReagentFee(),
                row.getOtherFee(), row.getDiscount(), row.getTotal());
        assertEquals(180.0, controller.getTotalNetTotal(), 0.001);
    }

    @Test
    void dtoReportRemovesEachCancellationAndRefund() {
        controller.processLabTestWiseCountReportDto();

        assertEquals(1, controller.getTestWiseCountDtos().size());
        TestCountDTO row = controller.getTestWiseCountDtos().get(0);
        assertEquals(2L, row.getCount());
        assertAmounts(row.getHosFee(), row.getCcFee(), row.getProFee(), row.getReagentFee(),
                row.getOtherFee(), row.getDiscount(), row.getTotal());
        assertEquals(180.0, controller.getTotalNetTotal(), 0.001);
    }

    private static void assertAmounts(Double... amounts) {
        for (Double amount : amounts) {
            assertEquals(180.0, amount, 0.001);
        }
    }

    /**
     * Answers each query from the saved values, with or without abs() as the
     * query says.
     */
    private static class SignedItems extends BillItemFacade {

        @Override
        public List<?> findLightsByJpql(String jpql, Map<String, Object> parameters, TemporalType tt) {
            Collection<?> types = (Collection<?>) parameters.get("bType");
            double[] saved;
            if (types.contains(BillTypeAtomic.PACKAGE_OPD_BILL_CANCELLATION)) {
                saved = new double[]{100, -100};
            } else if (types.contains(BillTypeAtomic.PACKAGE_OPD_BILL_REFUND)) {
                saved = new double[]{10, -10};
            } else {
                saved = new double[]{100, 100, 100, 100};
            }
            List<Double> sums = new ArrayList<>();
            Matcher matcher = SUM.matcher(jpql);
            while (matcher.find()) {
                double sum = 0;
                for (double value : saved) {
                    sum += matcher.group(1) == null ? value : Math.abs(value);
                }
                sums.add(sum);
            }
            assertEquals(MONEY_FIELDS, sums.size());
            long count = saved.length;
            Object row = jpql.contains("TestCountDTO")
                    ? new TestCountDTO(1L, "T1", "Test 1", count, sums.get(0), sums.get(1), sums.get(2),
                            sums.get(3), sums.get(4), sums.get(5), sums.get(6))
                    : new TestWiseCountReport("Test 1", count, sums.get(0), sums.get(1), sums.get(2),
                            sums.get(3), sums.get(4), sums.get(5), sums.get(6));
            return new ArrayList<>(Collections.singletonList(row));
        }
    }
}
