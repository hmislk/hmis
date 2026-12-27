package com.divudi.bean.pharmacy;

import com.divudi.bean.RecordingFacesContext;
import com.divudi.bean.common.AuditEventApplicationController;
import com.divudi.core.data.BillType;
import com.divudi.core.data.BillTypeAtomic;
import com.divudi.core.data.dto.PharmacyItemPurchaseDTO;
import com.divudi.core.data.table.String1Value3;
import com.divudi.core.entity.AuditEvent;
import com.divudi.core.entity.Department;
import com.divudi.core.facade.BillFacade;
import java.lang.reflect.Field;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Date;
import java.util.List;
import java.util.Map;
import javax.faces.context.ExternalContext;
import javax.faces.context.ExternalContextWrapper;
import javax.persistence.TemporalType;
import javax.servlet.ServletContext;
import javax.servlet.http.HttpServletRequest;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Tests for #26811: department issue reports must subtract disposal issue
 * returns and cancellations instead of adding their positive stored totals.
 */
class ReportsTransferDisposalSignTest {

    private final HttpServletRequest stubRequest = (HttpServletRequest) Proxy.newProxyInstance(
            HttpServletRequest.class.getClassLoader(),
            new Class<?>[]{HttpServletRequest.class},
            (proxy, method, args) -> {
                if ("getRequestURL".equals(method.getName())) {
                    return new StringBuffer("http://localhost/pharmacy_report_unit_issue.xhtml");
                }
                if ("getRemoteAddr".equals(method.getName())) {
                    return "127.0.0.1";
                }
                return null;
            });

    private final ServletContext stubServletContext = (ServletContext) Proxy.newProxyInstance(
            ServletContext.class.getClassLoader(),
            new Class<?>[]{ServletContext.class},
            (proxy, method, args) -> null);

    private final RecordingFacesContext faces = new RecordingFacesContext() {
        private final ExternalContext ext = new ExternalContextWrapper() {
            @Override
            public ExternalContext getWrapped() {
                return null;
            }

            @Override
            public Object getRequest() {
                return stubRequest;
            }

            @Override
            public Object getContext() {
                return stubServletContext;
            }
        };

        @Override
        public ExternalContext getExternalContext() {
            return ext;
        }
    };

    private ReportsTransfer controller;

    @BeforeEach
    void setUp() throws Exception {
        faces.install();
        controller = new ReportsTransfer();
        Field auditField = ReportsTransfer.class.getDeclaredField("auditEventApplicationController");
        auditField.setAccessible(true);
        auditField.set(controller, new AuditEventApplicationController() {
            @Override
            public void logAuditEvent(AuditEvent event) {
                // No-op in unit tests.
            }
        });
    }

    @AfterEach
    void tearDown() {
        faces.uninstall();
    }

    @Test
    void disposalSignAndSignedAmountNormalizePositiveAndNegativeStoredValues() {
        assertEquals(1.0, ReportsTransfer.disposalIssueSign(BillTypeAtomic.PHARMACY_DISPOSAL_ISSUE), 0.0001);
        assertEquals(-1.0, ReportsTransfer.disposalIssueSign(BillTypeAtomic.PHARMACY_DISPOSAL_ISSUE_RETURN), 0.0001);
        assertEquals(-1.0, ReportsTransfer.disposalIssueSign(BillTypeAtomic.PHARMACY_DISPOSAL_ISSUE_CANCELLED), 0.0001);
        assertEquals(-1.0, ReportsTransfer.disposalIssueSign(BillTypeAtomic.PHARMACY_ISSUE_CANCELLED), 0.0001);

        assertEquals(1000.0, ReportsTransfer.signedDisposalAmount(BillTypeAtomic.PHARMACY_DISPOSAL_ISSUE, 1000.0), 0.0001);
        assertEquals(-300.0, ReportsTransfer.signedDisposalAmount(BillTypeAtomic.PHARMACY_DISPOSAL_ISSUE_RETURN, 300.0), 0.0001);
        assertEquals(-300.0, ReportsTransfer.signedDisposalAmount(BillTypeAtomic.PHARMACY_DISPOSAL_ISSUE_RETURN, -300.0), 0.0001);
        assertEquals(-500.0, ReportsTransfer.signedDisposalAmount(BillTypeAtomic.PHARMACY_DISPOSAL_ISSUE_CANCELLED, 500.0), 0.0001);
        assertEquals(-500.0, ReportsTransfer.signedDisposalAmount(BillTypeAtomic.PHARMACY_DISPOSAL_ISSUE_CANCELLED, -500.0), 0.0001);
        assertEquals(-250.0, ReportsTransfer.signedDisposalAmount(BillTypeAtomic.PHARMACY_ISSUE_CANCELLED, 250.0), 0.0001);
        assertEquals(0.0, ReportsTransfer.signedDisposalAmount(BillTypeAtomic.PHARMACY_DISPOSAL_ISSUE_CANCELLED, null), 0.0001);
        assertEquals(Double.valueOf(0.0), ReportsTransfer.signedDisposalAmount(BillTypeAtomic.PHARMACY_DISPOSAL_ISSUE_CANCELLED, 0.0));
    }

    @Test
    void createDepartmentIssueSubtractsReturnsAndCancellationsPerDepartment() {
        Department fromDept = dept(1L, "Main Pharmacy");
        Department wardA = dept(10L, "Ward A");
        Department wardB = dept(20L, "Ward B");
        Department wardC = dept(30L, "Ward C");
        Department wardD = dept(40L, "Ward D");

        final String[] capturedJpql = new String[1];
        final Map<?, ?>[] capturedParams = new Map<?, ?>[1];

        controller.setBillFacade(new BillFacade() {
            @Override
            public List<Object[]> findAggregates(String jpql, Map<String, Object> parameters, TemporalType tt) {
                capturedJpql[0] = jpql;
                capturedParams[0] = parameters;
                return Arrays.asList(
                        new Object[]{wardA, BillTypeAtomic.PHARMACY_DISPOSAL_ISSUE, 1000.0},
                        new Object[]{wardA, BillTypeAtomic.PHARMACY_DISPOSAL_ISSUE_RETURN, 300.0},
                        new Object[]{wardB, BillTypeAtomic.PHARMACY_DISPOSAL_ISSUE, 500.0},
                        new Object[]{wardB, BillTypeAtomic.PHARMACY_DISPOSAL_ISSUE_CANCELLED, 500.0},
                        new Object[]{wardC, BillTypeAtomic.PHARMACY_DISPOSAL_ISSUE, 400.0},
                        new Object[]{wardC, BillTypeAtomic.PHARMACY_DISPOSAL_ISSUE_RETURN, 150.0},
                        new Object[]{wardD, BillTypeAtomic.PHARMACY_DISPOSAL_ISSUE, 600.0},
                        new Object[]{wardD, BillTypeAtomic.PHARMACY_ISSUE_CANCELLED, 600.0}
                );
            }
        });
        controller.setFromDepartment(fromDept);
        controller.setFromDate(new Date(1_700_000_000_000L));
        controller.setToDate(new Date(1_700_100_000_000L));

        controller.createDepartmentIssue();

        assertNotNull(capturedJpql[0]);
        assertTrue(capturedJpql[0].contains("b.billTypeAtomic"), capturedJpql[0]);
        assertTrue(capturedJpql[0].contains("left join b.billedBill bb"), capturedJpql[0]);
        assertTrue(capturedJpql[0].contains("left join b.referenceBill rb"), capturedJpql[0]);
        assertTrue(capturedJpql[0].contains(":issueCancelBta"), capturedJpql[0]);
        assertTrue(capturedJpql[0].contains(":disposalBta"), capturedJpql[0]);
        assertTrue(capturedJpql[0].contains("sum(abs(b.netTotal))"), capturedJpql[0]);
        assertTrue(capturedJpql[0].contains("group by b.toDepartment, b.billTypeAtomic"), capturedJpql[0]);
        assertTrue(capturedJpql[0].contains("b.fromDepartment = :fromDept"), capturedJpql[0]);

        @SuppressWarnings("unchecked")
        List<BillTypeAtomic> bts = (List<BillTypeAtomic>) capturedParams[0].get("bts");
        assertEquals(Arrays.asList(BillTypeAtomic.PHARMACY_DISPOSAL_ISSUE,
                BillTypeAtomic.PHARMACY_DISPOSAL_ISSUE_CANCELLED), bts);
        assertEquals(BillTypeAtomic.PHARMACY_DISPOSAL_ISSUE_RETURN, capturedParams[0].get("returnBta"));
        assertEquals(BillTypeAtomic.PHARMACY_ISSUE_CANCELLED, capturedParams[0].get("issueCancelBta"));
        assertEquals(BillTypeAtomic.PHARMACY_DISPOSAL_ISSUE, capturedParams[0].get("disposalBta"));

        List<String1Value3> rows = controller.getListz();
        assertEquals(4, rows.size());

        assertEquals("Ward A", rows.get(0).getString());
        assertEquals(700.0, rows.get(0).getValue1(), 0.0001);

        assertEquals("Ward B", rows.get(1).getString());
        assertEquals(0.0, rows.get(1).getValue1(), 0.0001);

        assertEquals("Ward C", rows.get(2).getString());
        assertEquals(250.0, rows.get(2).getValue1(), 0.0001);

        assertEquals("Ward D", rows.get(3).getString());
        assertEquals(0.0, rows.get(3).getValue1(), 0.0001);

        assertEquals(950.0, controller.getNetTotalValues(), 0.0001);
        assertFalse(ReportsTransfer.buildDepartmentIssueSummaryJpql(false).contains(":fromDept"));
    }

    @Test
    void bothQueriesLeaveOutDraftReturnsAndKeepOnlyCancellationsOfDisposalIssues() {
        // The complete condition is compared: a bracket in another place selects other bills.
        String selection = "where (b.billTypeAtomic in :bts"
                + " or (b.billTypeAtomic = :returnBta and (b.completed = true or bb.id is not null))"
                + " or (b.billTypeAtomic = :issueCancelBta"
                + " and (bb.billTypeAtomic = :disposalBta or rb.billTypeAtomic = :disposalBta)))"
                + " and b.createdAt between ";
        String summary = ReportsTransfer.buildDepartmentIssueSummaryJpql(true).replaceAll("\\s+", " ");
        String byBill = ReportsTransfer.buildDepartmentUnitIssueByBillJpql(true, true).replaceAll("\\s+", " ");
        assertTrue(summary.contains(selection), summary);
        assertTrue(byBill.contains(selection), byBill);
    }

    @Test
    void fillDepartmentUnitIssueByBillNegatesReturnAndCancelledDtosEvenWhenDbStoresPositiveOrNegative() {
        Department fromDept = dept(1L, "Main Pharmacy");
        Department toDept = dept(2L, "ICU");

        PharmacyItemPurchaseDTO issue = dto(101L, "DIS/1", BillTypeAtomic.PHARMACY_DISPOSAL_ISSUE, false, false, 1000.0, 900.0, 100.0);
        PharmacyItemPurchaseDTO partialReturnPositive = dto(102L, "RET/1", BillTypeAtomic.PHARMACY_DISPOSAL_ISSUE_RETURN, false, false, 300.0, 270.0, 30.0);
        PharmacyItemPurchaseDTO cancelledIssueNegative = dto(103L, "CAN/1", BillTypeAtomic.PHARMACY_DISPOSAL_ISSUE_CANCELLED, true, false, -500.0, -500.0, 0.0);

        final String[] capturedJpql = new String[1];
        controller.setBillFacade(new BillFacade() {
            @Override
            public List<?> findLightsByJpql(String jpql, Map<String, Object> parameters, TemporalType tt) {
                capturedJpql[0] = jpql;
                return new ArrayList<>(Arrays.asList(issue, partialReturnPositive, cancelledIssueNegative));
            }
        });
        controller.setFromDepartment(fromDept);
        controller.setToDepartment(toDept);
        controller.setFromDate(new Date(1_700_000_000_000L));
        controller.setToDate(new Date(1_700_100_000_000L));

        controller.fillDepartmentUnitIssueByBill();

        assertNotNull(capturedJpql[0]);
        assertTrue(capturedJpql[0].contains("b.billTypeAtomic"), capturedJpql[0]);
        assertTrue(capturedJpql[0].contains("b.fromDepartment=:fdept"), capturedJpql[0]);
        assertTrue(capturedJpql[0].contains("b.toDepartment=:tdept"), capturedJpql[0]);

        List<PharmacyItemPurchaseDTO> dtos = controller.getDisposalIssueBillDtos();
        assertEquals(3, dtos.size());

        assertEquals(1000.0, dtos.get(0).getBillTotal(), 0.0001);
        assertEquals(900.0, dtos.get(0).getBillNetTotal(), 0.0001);
        assertEquals(100.0, dtos.get(0).getBillDiscount(), 0.0001);

        assertEquals(-300.0, dtos.get(1).getBillTotal(), 0.0001);
        assertEquals(-270.0, dtos.get(1).getBillNetTotal(), 0.0001);
        assertEquals(-30.0, dtos.get(1).getBillDiscount(), 0.0001);

        assertEquals(-500.0, dtos.get(2).getBillTotal(), 0.0001);
        assertEquals(-500.0, dtos.get(2).getBillNetTotal(), 0.0001);
        assertEquals(Double.valueOf(0.0), dtos.get(2).getBillDiscount());

        assertEquals(200.0, controller.getTotalsValue(), 0.0001);
        assertEquals(70.0, controller.getDiscountsValue(), 0.0001);
        assertEquals(130.0, controller.getNetTotalValues(), 0.0001);
    }

    private static Department dept(Long id, String name) {
        Department d = new Department();
        d.setId(id);
        d.setName(name);
        return d;
    }

    private static PharmacyItemPurchaseDTO dto(Long billId, String deptId, BillTypeAtomic bta,
            boolean cancelled, boolean refunded, Double total, Double netTotal, Double discount) {
        return new PharmacyItemPurchaseDTO(
                billId,
                deptId,
                new Date(1_700_050_000_000L),
                "Main Hospital",
                "Ward",
                "Main Pharmacy",
                BillType.PharmacyIssue,
                bta,
                cancelled,
                refunded,
                total,
                netTotal,
                discount
        );
    }
}
