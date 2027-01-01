package com.divudi.bean.pharmacy;

import com.divudi.bean.common.ConfigOptionApplicationController;
import com.divudi.bean.common.SessionController;
import com.divudi.bean.report.PharmacyReportController;
import com.divudi.core.data.BillClassType;
import com.divudi.core.data.BillNumberSuffix;
import com.divudi.core.data.BillType;
import com.divudi.core.data.BillTypeAtomic;
import com.divudi.core.data.DepartmentType;
import com.divudi.core.entity.Bill;
import com.divudi.core.entity.BillFinanceDetails;
import com.divudi.core.entity.BillItem;
import com.divudi.core.entity.CancelledBill;
import com.divudi.core.entity.Department;
import com.divudi.core.entity.PreBill;
import com.divudi.core.entity.WebUser;
import com.divudi.core.facade.BillFacade;
import com.divudi.core.facade.BillItemFacade;
import com.divudi.ejb.BillNumberGenerator;
import org.junit.jupiter.api.Test;

import javax.persistence.TemporalType;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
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

        // Older cancellation: its type is that of a transfer cancellation and its values have the sign of the issue.
        CancelledBill oldCancel = new CancelledBill();
        oldCancel.setBillTypeAtomic(BillTypeAtomic.PHARMACY_ISSUE_CANCELLED);
        BillFinanceDetails oldCancelFd = new BillFinanceDetails();
        oldCancelFd.setTotalPurchaseValue(BigDecimal.valueOf(-7.0));
        oldCancelFd.setTotalCostValue(BigDecimal.valueOf(-8.0));
        oldCancelFd.setTotalRetailSaleValue(BigDecimal.valueOf(-9.0));
        oldCancel.setBillFinanceDetails(oldCancelFd);

        BillFacade stubFacade = new BillFacade() {
            @Override
            public List<Bill> findByJpql(String jpql, Map<String, Object> parameters, TemporalType tt) {
                capturedJpql.add(jpql);
                capturedParams.add(parameters);
                return Arrays.asList(issue, cancel, oldCancel);
            }
        };
        setField(controller, "billFacade", stubFacade);
        controller.setFromDate(new Date(0));
        controller.setToDate(new Date(1000));

        controller.generateConsumptionReportTableByBill(DisposalIssueReportRules.billTypes());

        assertEquals(1, capturedJpql.size());
        assertCountsOnlySettledBills(capturedJpql.get(0), capturedParams.get(0), "b");
        assertEquals(-7.0, controller.getTotalPurchase(), 1e-6);
        assertEquals(-8.0, controller.getTotalCostValue(), 1e-6);
        assertEquals(-9.0, controller.getTotalRetailValue(), 1e-6);
        assertEquals(3, controller.getPharmacyRows().size());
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
        assertCountsOnlySettledBills(capturedJpql.get(0), capturedParams.get(0), "b");
    }

    private static void assertCountsOnlySettledBills(String jpql, Map<String, Object> params, String bill) {
        assertTrue(jpql.contains(" " + DisposalIssueReportRules.settledCondition(bill) + " "), jpql);
        assertEquals(Arrays.asList(BillTypeAtomic.PHARMACY_DISPOSAL_ISSUE_CANCELLED,
                BillTypeAtomic.PHARMACY_ISSUE_CANCELLED), params.get("disposalCancelTypes"));
        assertEquals(BillTypeAtomic.PHARMACY_DISPOSAL_ISSUE, params.get("disposalIssueType"));
        assertEquals(BillTypeAtomic.PHARMACY_DISPOSAL_ISSUE_RETURN, params.get("disposalReturnType"));
    }

    @Test
    void settledConditionLeavesOutDraftReturnsAndUnfinishedCancellations() {
        // The complete text is compared: a bracket in another place selects other bills.
        assertEquals("((b.billTypeAtomic NOT IN :disposalCancelTypes"
                + " AND (b.billTypeAtomic <> :disposalReturnType"
                + " OR b.completed = true"
                + " OR EXISTS (SELECT disposalReturn.id FROM Bill disposalReturn WHERE disposalReturn = b"
                + " AND disposalReturn.billedBill IS NOT NULL)))"
                + " OR (b.billTypeAtomic IN :disposalCancelTypes"
                + " AND EXISTS (SELECT disposal.id FROM Bill disposal WHERE disposal.cancelledBill = b"
                + " AND disposal.cancelled = true"
                + " AND disposal.billTypeAtomic = :disposalIssueType)))",
                DisposalIssueReportRules.settledCondition("b"));
    }

    @Test
    void cancellationSubtractsWithBothStoredSigns() {
        assertEquals(100.0, DisposalIssueReportRules.consumptionValue(BillTypeAtomic.PHARMACY_DISPOSAL_ISSUE, -100.0), 1e-6);
        assertEquals(-30.0, DisposalIssueReportRules.consumptionValue(BillTypeAtomic.PHARMACY_DISPOSAL_ISSUE_RETURN, 30.0), 1e-6);
        for (BillTypeAtomic type : Arrays.asList(BillTypeAtomic.PHARMACY_DISPOSAL_ISSUE_CANCELLED,
                BillTypeAtomic.PHARMACY_ISSUE_CANCELLED)) {
            assertEquals(-100.0, DisposalIssueReportRules.consumptionValue(type, -100.0), 1e-6);
            assertEquals(-100.0, DisposalIssueReportRules.consumptionValue(type, 100.0), 1e-6);
            assertEquals(5.0, DisposalIssueReportRules.stockQuantity(type, -5.0), 1e-6);
            assertEquals("SUM(ABS(COALESCE(x.y, 0.0)))", DisposalIssueReportRules.sumJpql(type, "x.y"));
        }
        assertEquals("SUM(COALESCE(x.y, 0.0))",
                DisposalIssueReportRules.sumJpql(BillTypeAtomic.PHARMACY_DISPOSAL_ISSUE, "x.y"));
        assertEquals(-5.0, DisposalIssueReportRules.stockQuantity(BillTypeAtomic.PHARMACY_DISPOSAL_ISSUE, 5.0), 1e-6);
        assertEquals(5.0, DisposalIssueReportRules.stockQuantity(BillTypeAtomic.PHARMACY_DISPOSAL_ISSUE_RETURN, 5.0), 1e-6);
    }

    @Test
    void everyViewOfTheConsumptionReportUsesTheSameRule() throws Exception {
        List<String> capturedJpql = new ArrayList<>();
        List<Map<String, Object>> capturedParams = new ArrayList<>();
        PharmacyController controller = new PharmacyController();
        setField(controller, "billFacade", new BillFacade() {
            @Override
            public List<Object[]> findObjectsArrayByJpql(String jpql, Map<String, Object> parameters, TemporalType tt) {
                capturedJpql.add(jpql);
                capturedParams.add(parameters);
                return Collections.emptyList();
            }
        });
        setField(controller, "billItemFacade", new BillItemFacade() {
            @Override
            public List<Object[]> findObjectsArrayByJpql(String jpql, Map<String, Object> parameters, TemporalType tt) {
                capturedJpql.add(jpql);
                capturedParams.add(parameters);
                return Collections.emptyList();
            }
        });
        controller.setFromDate(new Date(0));
        controller.setToDate(new Date(1000));

        controller.generateConsumptionByBillDto(DisposalIssueReportRules.billTypes());
        controller.generateConsumptionByBillItemDto(DisposalIssueReportRules.billTypes());
        controller.generateConsumptionSummaryAndCategoryDto(DisposalIssueReportRules.billTypes());

        // By Bill, By Bill Item, and one query for each of the four types in the summary.
        assertEquals(6, capturedJpql.size());
        for (int i = 0; i < capturedJpql.size(); i++) {
            assertCountsOnlySettledBills(capturedJpql.get(i), capturedParams.get(i), "b");
        }
    }

    /** An item without a finance row uses the quantity and the rate; an issue has a negative quantity. */
    @Test
    void anItemWithoutFinanceRowKeepsTheDirectionOfItsBillType() throws Exception {
        PharmacyReportController reportController = new PharmacyReportController();
        List<Object[]> rows = new ArrayList<>();
        rows.add(rowWithoutFinance(BillTypeAtomic.PHARMACY_DISPOSAL_ISSUE, -10.0));
        rows.add(rowWithoutFinance(BillTypeAtomic.PHARMACY_DISPOSAL_ISSUE_RETURN, 2.0));
        rows.add(rowWithoutFinance(BillTypeAtomic.PHARMACY_DISPOSAL_ISSUE_CANCELLED, 3.0));
        rows.add(rowWithoutFinance(BillTypeAtomic.PHARMACY_ISSUE_CANCELLED, -1.0));
        setField(reportController, "billItemFacade", new BillItemFacade() {
            @Override
            public List<Object[]> findObjectsArrayByJpql(String jpql, Map<String, Object> parameters, TemporalType tt) {
                return rows;
            }
        });
        reportController.setFromDate(new Date(0));
        reportController.setToDate(new Date(1000));

        reportController.processStockConsumptionDto();

        assertEquals(4, reportController.getStockConsumptionItemDtos().size());
        double[] quantities = {-10, 2, 3, 1};
        for (int i = 0; i < quantities.length; i++) {
            assertEquals(quantities[i], reportController.getStockConsumptionItemDtos().get(i).getQty(), 0.001);
        }
        // 10 issued, less 2 returned, 3 and 1 cancelled
        assertEquals(4 * 5.0, reportController.getDtoStockConsumptionPurchaseTotal(), 0.001);
        assertEquals(4 * 6.0, reportController.getDtoStockConsumptionCostTotal(), 0.001);
        assertEquals(4 * 8.0, reportController.getDtoStockConsumptionRetailTotal(), 0.001);
    }

    private static Object[] rowWithoutFinance(BillTypeAtomic type, double qty) {
        Object[] row = new Object[20];
        row[9] = qty;
        row[10] = 5.0;
        row[12] = 6.0;
        row[14] = 8.0;
        row[19] = type;
        return row;
    }

    /** Cancellations saved before the type was copied to them use the type of their issue. */
    @Test
    void departmentTypeFilterKeepsTheCancellationOfAnIssue() throws Exception {
        assertEquals("(b.departmentType IN :departmentTypes"
                + " OR (b.departmentType IS NULL"
                + " AND b.billTypeAtomic IN :disposalCancelTypes"
                + " AND EXISTS (SELECT typedIssue.id FROM Bill typedIssue WHERE typedIssue.cancelledBill = b"
                + " AND typedIssue.departmentType IN :departmentTypes)))",
                DisposalIssueReportRules.departmentTypeCondition("b"));

        List<String> capturedJpql = new ArrayList<>();
        List<Map<String, Object>> capturedParams = new ArrayList<>();
        BillFacade bills = new BillFacade() {
            @Override
            public List<Bill> findByJpql(String jpql, Map<String, Object> parameters, TemporalType tt) {
                capturedJpql.add(jpql);
                capturedParams.add(parameters);
                return Collections.emptyList();
            }

            @Override
            public List<Object[]> findObjectsArrayByJpql(String jpql, Map<String, Object> parameters, TemporalType tt) {
                capturedJpql.add(jpql);
                capturedParams.add(parameters);
                return Collections.emptyList();
            }
        };
        BillItemFacade items = new BillItemFacade() {
            @Override
            public List<BillItem> findByJpql(String jpql, Map<String, Object> parameters, TemporalType tt) {
                capturedJpql.add(jpql);
                capturedParams.add(parameters);
                return new ArrayList<>();
            }

            @Override
            public List<Object[]> findObjectsArrayByJpql(String jpql, Map<String, Object> parameters, TemporalType tt) {
                capturedJpql.add(jpql);
                capturedParams.add(parameters);
                return Collections.emptyList();
            }
        };
        List<DepartmentType> selected = Collections.singletonList(DepartmentType.Store);

        PharmacyController consumption = new PharmacyController();
        setField(consumption, "billFacade", bills);
        setField(consumption, "billItemFacade", items);
        consumption.setSelectedDepartmentTypes(selected);
        consumption.setFromDate(new Date(0));
        consumption.setToDate(new Date(1000));
        consumption.generateConsumptionReportTableByBill(DisposalIssueReportRules.billTypes());
        consumption.generateConsumptionByBillDto(DisposalIssueReportRules.billTypes());
        consumption.generateConsumptionByBillItemDto(DisposalIssueReportRules.billTypes());
        consumption.generateConsumptionSummaryAndCategoryDto(DisposalIssueReportRules.billTypes());

        PharmacyReportController stock = new PharmacyReportController();
        setField(stock, "billItemFacade", items);
        stock.setSelectedDepartmentTypes(selected);
        stock.setFromDate(new Date(0));
        stock.setToDate(new Date(1000));
        stock.processStockConsumptionDto();
        stock.processStockConsumption();

        assertEquals(9, capturedJpql.size());
        for (int i = 0; i < capturedJpql.size(); i++) {
            assertTrue(capturedJpql.get(i).contains(
                    "AND " + DisposalIssueReportRules.departmentTypeCondition("b")), capturedJpql.get(i));
            assertEquals(selected, capturedParams.get(i).get("departmentTypes"));
            assertTrue(capturedParams.get(i).containsKey("disposalCancelTypes"));
        }
    }

    /** A second save of the new cancellation adds a second stock bill row, so the flag goes on the saved one. */
    @Test
    void aCancellationIsSavedOnceAndHasTheDepartmentTypeOfItsIssue() throws Exception {
        Department department = new Department();
        WebUser user = new WebUser();
        user.setDepartment(department);
        Bill issue = new PreBill();
        issue.setId(1L);
        issue.setBillTypeAtomic(BillTypeAtomic.PHARMACY_DISPOSAL_ISSUE);
        issue.setDepartmentType(DepartmentType.Store);
        CancelledBill saved = new CancelledBill();
        saved.setId(2L);
        List<Bill> edited = new ArrayList<>();

        PharmacyBillSearch page = new PharmacyBillSearch();
        setField(page, "bill", issue);
        setField(page, "sessionController", new SessionController() {
            @Override
            public WebUser getLoggedUser() {
                return user;
            }
        });
        setField(page, "configOptionApplicationController", new ConfigOptionApplicationController() {
            @Override
            public Boolean getBooleanValueByKey(String key, boolean defaultValue) {
                return defaultValue;
            }
        });
        setField(page, "billNumberBean", new BillNumberGenerator() {
            @Override
            public String institutionBillNumberGenerator(Department dep, BillType billType, BillClassType billClassType, BillNumberSuffix billNumberSuffix) {
                return "C1";
            }
        });
        setField(page, "billFacade", new BillFacade() {
            @Override
            public void create(Bill b) {
                b.setId(2L);
            }

            @Override
            public void edit(Bill b) {
                edited.add(b);
            }

            @Override
            public Bill find(Object id) {
                return Long.valueOf(2L).equals(id) ? saved : null;
            }
        });

        Method cancel = PharmacyBillSearch.class.getDeclaredMethod("createCancellationBill");
        cancel.setAccessible(true);
        cancel.invoke(page);

        Bill cancellation = issue.getCancelledBill();
        assertEquals(DepartmentType.Store, cancellation.getDepartmentType());
        assertEquals(1, edited.stream().filter(b -> b == cancellation).count());
        assertTrue(edited.stream().anyMatch(b -> b == saved));
        assertTrue(saved.isCompleted());
    }
}
