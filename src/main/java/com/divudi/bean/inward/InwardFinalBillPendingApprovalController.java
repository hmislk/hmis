/*
 * Dr M H B Ariyaratne
 * buddhika.ari@gmail.com
 */
package com.divudi.bean.inward;

import com.divudi.bean.common.WebUserController;
import com.divudi.core.data.BillType;
import com.divudi.core.data.BillTypeAtomic;
import com.divudi.core.data.dto.InwardFinalBillPendingApprovalDTO;
import com.divudi.core.entity.Bill;
import com.divudi.core.entity.Department;
import com.divudi.core.entity.Institution;
import com.divudi.core.entity.inward.Admission;
import com.divudi.core.facade.BillFacade;
import com.divudi.core.util.CommonFunctions;
import com.divudi.core.util.JsfUtil;
import com.divudi.service.BillService;
import java.io.Serializable;
import java.util.ArrayList;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.logging.Level;
import java.util.logging.Logger;
import javax.ejb.EJB;
import javax.enterprise.context.SessionScoped;
import javax.faces.context.FacesContext;
import javax.inject.Inject;
import javax.inject.Named;
import javax.persistence.TemporalType;

/**
 * Final Bills Pending Approval list (issue #26804): all inward final bill
 * versions that wait for approval, so that an approver can approve them from
 * one page instead of one admission at a time.
 *
 * Approval itself is not done here. The Approve row action opens the existing
 * approve page, which calls {@link InwardSearch#approveFinalBillVersion(Bill)}.
 *
 * Every action checks the privilege on the server, and every row action loads
 * the bill again by the id that the row rendered and checks that it is still a
 * final bill that waits for approval.
 */
@Named
@SessionScoped
public class InwardFinalBillPendingApprovalController implements Serializable {

    private static final long serialVersionUID = 1L;

    private static final Logger LOGGER = Logger.getLogger(InwardFinalBillPendingApprovalController.class.getName());

    /**
     * Row cap for one search. The page shows a message when the cap is
     * reached, so the user can narrow the filters.
     */
    static final int MAX_RESULTS = 500;

    static final int DEFAULT_DAYS = 30;

    static final String PRIVILEGE_APPROVE = "InwardFinalBillApprove";
    static final String PRIVILEGE_VIEW_UNAPPROVED = "InwardFinalBillViewUnapproved";
    static final String PRIVILEGE_MANAGE_FINAL_BILLS = "InwardSettleFinalBill";

    static final String PAGE = "/inward/inward_final_bills_pending_approval?faces-redirect=true";

    /**
     * Request parameter that carries the row's bill id. Must match the
     * f:param name on the row buttons of
     * inward/inward_final_bills_pending_approval.xhtml.
     */
    private static final String ROW_ID_PARAM = "pendingFinalBillId";

    @EJB
    private BillFacade billFacade;
    @EJB
    private BillService billService;

    @Inject
    private InwardSearch inwardSearch;
    @Inject
    private WebUserController webUserController;
    @Inject
    private AdmissionController admissionController;

    private Date fromDate;
    private Date toDate;
    private String bhtNo;
    private String patientName;
    private Institution institution;
    private Department department;

    private List<InwardFinalBillPendingApprovalDTO> items;
    private boolean searched;
    private boolean maxResultsReached;

    // <editor-fold defaultstate="collapsed" desc="Navigation">
    /**
     * Menu entry. Sets the default date range (last 30 days) the first time
     * and lists the bills.
     */
    public String navigateToPendingApprovalList() {
        if (!canViewList()) {
            JsfUtil.addErrorMessage("You are not authorized to view final bills pending approval");
            return "";
        }
        if (fromDate == null || toDate == null) {
            resetDates();
        }
        search();
        return PAGE;
    }

    /**
     * Return path from the approve page when the user opened it from this
     * list. Lists the bills again with the same filters, so an approved bill
     * goes off the list.
     */
    public String navigateBackToPendingApprovalList() {
        if (!canViewList()) {
            items = null;
            searched = false;
            return "/home?faces-redirect=true";
        }
        if (searched) {
            search();
        }
        return PAGE;
    }

    public String navigateToApproveFinalBill() {
        if (!webUserController.hasPrivilege(PRIVILEGE_APPROVE)) {
            JsfUtil.addErrorMessage("You are not authorized to approve final bills");
            return "";
        }
        Bill b = loadPendingFinalBill(readRowBillId());
        if (b == null) {
            return "";
        }
        String outcome = inwardSearch.navigateToApproveFinalBill(b);
        if (outcome == null || outcome.isEmpty()) {
            return outcome;
        }
        inwardSearch.setFinalBillApproveFromPendingList(true);
        return outcome;
    }

    public String navigateToViewFinalBill() {
        if (!canViewList()) {
            JsfUtil.addErrorMessage("You are not authorized to view unapproved final bills");
            return "";
        }
        Bill b = loadPendingFinalBill(readRowBillId());
        if (b == null) {
            return "";
        }
        return inwardSearch.navigateToReprintFinalBill(b);
    }

    public String navigateToManageFinalBills() {
        if (!webUserController.hasPrivilege(PRIVILEGE_MANAGE_FINAL_BILLS)) {
            JsfUtil.addErrorMessage("You are not authorized to manage final bills");
            return "";
        }
        Bill b = loadFinalBill(readRowBillId());
        if (b == null) {
            return "";
        }
        if (!(b.getPatientEncounter() instanceof Admission)) {
            JsfUtil.addErrorMessage("No admission found for this bill");
            return "";
        }
        Admission admission = (Admission) b.getPatientEncounter();
        admissionController.setCurrent(admission);
        inwardSearch.setAdmission(admission);
        return inwardSearch.navigateToManageFinalBills();
    }
    // </editor-fold>

    // <editor-fold defaultstate="collapsed" desc="Search">
    public void search() {
        items = new ArrayList<>();
        maxResultsReached = false;
        if (!canViewList()) {
            searched = false;
            JsfUtil.addErrorMessage("You are not authorized to view final bills pending approval");
            return;
        }
        if (fromDate == null || toDate == null) {
            JsfUtil.addErrorMessage("Please select the From and To dates");
            return;
        }
        if (fromDate.after(toDate)) {
            JsfUtil.addErrorMessage("From date must be before To date");
            return;
        }
        searched = true;

        Map<String, Object> params = new HashMap<>();
        String jpql = "SELECT NEW com.divudi.core.data.dto.InwardFinalBillPendingApprovalDTO("
                + "b.id, b.deptId, pe.bhtNo, per.name, pe.dateOfAdmission, pe.dateOfDischarge, "
                + "b.finalBillVersionSerial, b.createdAt, bcrp.name, b.netTotal, b.claimableTotal, b.paymentMethod) "
                + "FROM Bill b "
                + "LEFT JOIN b.patientEncounter pe "
                + "LEFT JOIN pe.patient p "
                + "LEFT JOIN p.person per "
                + "LEFT JOIN b.creater bcr "
                + "LEFT JOIN bcr.webUserPerson bcrp "
                + "WHERE b.billType = :billType "
                + "AND b.billTypeAtomic = :atomic "
                + "AND b.retired = false "
                + "AND b.cancelled = false "
                + "AND b.approveAt IS NULL "
                + "AND b.createdAt BETWEEN :fromDate AND :toDate ";
        params.put("billType", BillType.InwardFinalBill);
        params.put("atomic", BillTypeAtomic.INWARD_FINAL_BILL);
        params.put("fromDate", fromDate);
        params.put("toDate", toDate);

        if (bhtNo != null && !bhtNo.trim().isEmpty()) {
            jpql += "AND UPPER(pe.bhtNo) LIKE :bhtNo ";
            params.put("bhtNo", "%" + bhtNo.trim().toUpperCase() + "%");
        }
        if (patientName != null && !patientName.trim().isEmpty()) {
            jpql += "AND UPPER(per.name) LIKE :patientName ";
            params.put("patientName", "%" + patientName.trim().toUpperCase() + "%");
        }
        if (institution != null) {
            jpql += "AND pe.institution = :ins ";
            params.put("ins", institution);
        }
        if (department != null) {
            jpql += "AND pe.department = :dept ";
            params.put("dept", department);
        }
        jpql += "ORDER BY b.createdAt ASC";

        try {
            @SuppressWarnings("unchecked")
            List<InwardFinalBillPendingApprovalDTO> rows
                    = (List<InwardFinalBillPendingApprovalDTO>) billFacade.findLightsByJpqlStrict(jpql, params, TemporalType.TIMESTAMP, MAX_RESULTS);
            items = rows;
        } catch (Exception ex) {
            // Do not show an empty list as "nothing to approve" when the query failed.
            LOGGER.log(Level.SEVERE, "Final bills pending approval search failed", ex);
            searched = false;
            JsfUtil.addErrorMessage("Could not list the final bills pending approval. Please try again.");
            return;
        }
        if (items.size() >= MAX_RESULTS) {
            maxResultsReached = true;
            JsfUtil.addErrorMessage("Only the first " + MAX_RESULTS + " bills are shown. Please narrow the filters.");
        }
    }

    /**
     * Clears the filters and opens the page again (a redirect, so the input
     * fields show the cleared values).
     */
    public String clearFilters() {
        resetDates();
        bhtNo = null;
        patientName = null;
        institution = null;
        department = null;
        items = null;
        searched = false;
        maxResultsReached = false;
        return PAGE;
    }

    private void resetDates() {
        Date now = new Date();
        toDate = CommonFunctions.getEndOfDay(now);
        fromDate = CommonFunctions.getStartOfDay(new Date(now.getTime() - DEFAULT_DAYS * 24L * 60L * 60L * 1000L));
    }
    // </editor-fold>

    // <editor-fold defaultstate="collapsed" desc="Checks">
    public boolean canViewList() {
        return webUserController.hasPrivilege(PRIVILEGE_APPROVE)
                || webUserController.hasPrivilege(PRIVILEGE_VIEW_UNAPPROVED);
    }

    /**
     * The row id comes from the f:param of the pressed row button, so the
     * action uses the row the user saw, not a row of a list that changed
     * since the page was drawn.
     */
    private Long readRowBillId() {
        try {
            String param = FacesContext.getCurrentInstance().getExternalContext()
                    .getRequestParameterMap().get(ROW_ID_PARAM);
            if (param == null || param.trim().isEmpty()) {
                return null;
            }
            return Long.valueOf(param.trim());
        } catch (NumberFormatException ex) {
            return null;
        }
    }

    /**
     * Loads the bill again from the database and checks that it is an
     * active inward final bill.
     */
    private Bill loadFinalBill(Long billId) {
        if (billId == null) {
            JsfUtil.addErrorMessage("No bill selected");
            return null;
        }
        Bill b = billService.reloadBill(billId);
        if (b == null || !isActiveFinalBill(b)) {
            JsfUtil.addErrorMessage("Final bill not found");
            return null;
        }
        return b;
    }

    /**
     * Same as {@link #loadFinalBill(Long)}, and also checks that the bill
     * still waits for approval. A bill that somebody approved, cancelled or
     * retired after the list was drawn is refused.
     */
    private Bill loadPendingFinalBill(Long billId) {
        Bill b = loadFinalBill(billId);
        if (b == null) {
            return null;
        }
        if (!isPendingApproval(b)) {
            JsfUtil.addErrorMessage("This final bill no longer waits for approval. Please search again.");
            return null;
        }
        return b;
    }

    static boolean isActiveFinalBill(Bill b) {
        return b != null
                && b.getBillType() == BillType.InwardFinalBill
                && b.getBillTypeAtomic() == BillTypeAtomic.INWARD_FINAL_BILL
                && !b.isRetired();
    }

    static boolean isPendingApproval(Bill b) {
        return isActiveFinalBill(b)
                && !b.isCancelled()
                && b.getApproveAt() == null;
    }
    // </editor-fold>

    // <editor-fold defaultstate="collapsed" desc="Getters and Setters">
    public Date getFromDate() {
        return fromDate;
    }

    public void setFromDate(Date fromDate) {
        this.fromDate = fromDate;
    }

    public Date getToDate() {
        return toDate;
    }

    public void setToDate(Date toDate) {
        this.toDate = toDate;
    }

    public String getBhtNo() {
        return bhtNo;
    }

    public void setBhtNo(String bhtNo) {
        this.bhtNo = bhtNo;
    }

    public String getPatientName() {
        return patientName;
    }

    public void setPatientName(String patientName) {
        this.patientName = patientName;
    }

    public Institution getInstitution() {
        return institution;
    }

    public void setInstitution(Institution institution) {
        this.institution = institution;
    }

    public Department getDepartment() {
        return department;
    }

    public void setDepartment(Department department) {
        this.department = department;
    }

    /**
     * Pure read. Returns no rows to a user who may not see the list, also
     * when rows from an earlier search are still in the session.
     */
    public List<InwardFinalBillPendingApprovalDTO> getItems() {
        if (items == null || !canViewList()) {
            return new ArrayList<>();
        }
        return items;
    }

    public boolean isSearched() {
        return searched;
    }

    public boolean isMaxResultsReached() {
        return maxResultsReached;
    }
    // </editor-fold>
}
