package com.divudi.bean.pharmacy;

import com.divudi.bean.report.PharmacyReportController;
import com.divudi.core.data.BillTypeAtomic;
import com.divudi.core.entity.Bill;
import com.divudi.core.entity.BillFinanceDetails;
import com.divudi.core.entity.CancelledBill;
import com.divudi.core.facade.BillFacade;
import com.divudi.core.facade.BillItemFacade;
import org.junit.jupiter.api.Test;

import javax.persistence.TemporalType;
import java.lang.reflect.Field;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Date;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class DisposalCancelConsumptionReportTest {

    private static void setField(Object target, String name, Object value) throws Exception {
        Class<?> cls = target.getClass();
        while (cls != null) {
            try {
                Field f = cls.getDeclaredField(name);
                f.setAccessible(true);
                f.set(target, value);
                return;
            } catch (NoSuchFieldException ignored) {
                cls = cls.getSuperclass();
            }
        }
        throw new NoSuchFieldException(name);
    }

    @Test
    void pharmacyControllerIncludesDisposalCancelsAndSubtractsTotals() throws Exception {
        PharmacyController controller = new PharmacyController();
        List<String> capturedJpql = new ArrayList<>();
        List<Map<String, Object>> capturedParams = new ArrayList<>();

        Bill issue = new Bill();
        issue.setBillTypeAtomic(BillTypeAtomic.PHARMACY_DISPOSAL_ISSUE);
        issue.setCompleted(true);
        BillFinanceDetails issueFd = new BillFinanceDetails();
        issueFd.setTotalPurchaseValue(BigDecimal.valueOf(-100.0));
        issueFd.setTotalCostValue(BigDecimal.valueOf(-120.0));
        issueFd.setTotalRetailSaleValue(BigDecimal.valueOf(-150.0));
        issue.setBillFinanceDetails(issueFd);

        CancelledBill cancel = new CancelledBill();
        cancel.setBillTypeAtomic(BillTypeAtomic.PHARMACY_DISPOSAL_ISSUE_CANCELLED);
        cancel.setCompleted(false);
        BillFinanceDetails cancelFd = new BillFinanceDetails();
        cancelFd.setTotalPurchaseValue(BigDecimal.valueOf(100.0));
        cancelFd.setTotalCostValue(BigDecimal.valueOf(120.0));
        cancelFd.setTotalRetailSaleValue(BigDecimal.valueOf(150.0));
        cancel.setBillFinanceDetails(cancelFd);

        BillFacade stubFacade = new BillFacade() {
            @Override
            public List<Bill> findByJpql(String jpql, Map<String, Object> parameters, TemporalType tt) {
                capturedJpql.add(jpql);
                capturedParams.add(parameters);
                return Arrays.asList(issue, cancel);
            }
        };
        setField(controller, "billFacade", stubFacade);
        controller.setFromDate(new Date(0));
        controller.setToDate(new Date(1000));

        List<BillTypeAtomic> btas = Arrays.asList(
                BillTypeAtomic.PHARMACY_DISPOSAL_ISSUE,
                BillTypeAtomic.PHARMACY_DISPOSAL_ISSUE_RETURN,
                BillTypeAtomic.PHARMACY_DISPOSAL_ISSUE_CANCELLED
        );
        controller.generateConsumptionReportTableByBill(btas);

        assertEquals(1, capturedJpql.size());
        assertTrue(capturedJpql.get(0).contains("b.completed = true OR b.billTypeAtomic = :disposalCancelBta"));
        assertEquals(BillTypeAtomic.PHARMACY_DISPOSAL_ISSUE_CANCELLED, capturedParams.get(0).get("disposalCancelBta"));
        assertEquals(0.0, controller.getTotalPurchase(), 1e-6);
        assertEquals(0.0, controller.getTotalCostValue(), 1e-6);
        assertEquals(0.0, controller.getTotalRetailValue(), 1e-6);
        assertEquals(2, controller.getPharmacyRows().size());
        assertEquals(100.0, controller.getPharmacyRows().get(0).getConsumptionPurchaseValue(), 1e-6);
        assertEquals(120.0, controller.getPharmacyRows().get(0).getConsumptionCostValue(), 1e-6);
        assertEquals(150.0, controller.getPharmacyRows().get(0).getConsumptionRetailValue(), 1e-6);
        assertEquals(-100.0, controller.getPharmacyRows().get(1).getConsumptionPurchaseValue(), 1e-6);
        assertEquals(-120.0, controller.getPharmacyRows().get(1).getConsumptionCostValue(), 1e-6);
        assertEquals(-150.0, controller.getPharmacyRows().get(1).getConsumptionRetailValue(), 1e-6);
    }

    @Test
    void pharmacyReportControllerProcessStockConsumptionDtoAllowsDisposalCancel() throws Exception {
        PharmacyReportController reportController = new PharmacyReportController();
        List<String> capturedJpql = new ArrayList<>();
        List<Map<String, Object>> capturedParams = new ArrayList<>();

        BillItemFacade stubItemFacade = new BillItemFacade() {
            @Override
            public List<Object[]> findObjectsArrayByJpql(String jpql, Map<String, Object> parameters, TemporalType tt) {
                capturedJpql.add(jpql);
                capturedParams.add(parameters);
                return Collections.emptyList();
            }
        };
        setField(reportController, "billItemFacade", stubItemFacade);
        reportController.setFromDate(new Date(0));
        reportController.setToDate(new Date(1000));

        reportController.processStockConsumptionDto();

        assertEquals(1, capturedJpql.size());
        assertTrue(capturedJpql.get(0).contains("b.completed = true OR b.billTypeAtomic = :disposalCancelBta"));
        assertEquals(BillTypeAtomic.PHARMACY_DISPOSAL_ISSUE_CANCELLED, capturedParams.get(0).get("disposalCancelBta"));
    }
}
