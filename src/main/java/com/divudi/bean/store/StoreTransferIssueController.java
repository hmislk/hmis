/*
 * Dr M H B Ariyaratne
 * buddhika.ari@gmail.com
 */
package com.divudi.bean.store;

import com.divudi.bean.common.BillController;
import com.divudi.bean.common.SessionController;
import com.divudi.core.util.JsfUtil;
import com.divudi.core.util.TransferIssueRequestLock;
import com.divudi.bean.pharmacy.PharmacyController;
import com.divudi.bean.pharmacy.UserStockController;
import com.divudi.core.data.BillClassType;
import com.divudi.core.data.BillNumberSuffix;
import com.divudi.core.data.BillType;
import com.divudi.core.data.StockQty;
import com.divudi.ejb.BillNumberGenerator;

import com.divudi.core.entity.Bill;
import com.divudi.core.entity.BillItem;
import com.divudi.core.entity.BilledBill;
import com.divudi.core.entity.pharmacy.PharmaceuticalBillItem;
import com.divudi.core.entity.pharmacy.Stock;
import com.divudi.core.entity.pharmacy.UserStock;
import com.divudi.core.entity.pharmacy.UserStockContainer;
import com.divudi.core.entity.pharmacy.Vmp;
import com.divudi.core.entity.pharmacy.Ampp;
import com.divudi.core.entity.pharmacy.Vmpp;
import com.divudi.core.facade.BillFacade;
import com.divudi.core.facade.BillItemFacade;
import com.divudi.core.facade.PharmaceuticalBillItemFacade;
import com.divudi.core.util.CommonFunctions;
import java.io.Serializable;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Date;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import javax.ejb.EJB;
import javax.enterprise.context.SessionScoped;
import javax.inject.Inject;
import javax.inject.Named;
import org.primefaces.event.RowEditEvent;

/**
 *
 * @author safrin
 */
@Named
@SessionScoped
public class StoreTransferIssueController implements Serializable {

    private Bill requestedBill;
    private Bill issuedBill;
    private boolean printPreview;
    private Date fromDate;
    private Date toDate;
    ///////
    @Inject
    private SessionController sessionController;
    @Inject
    UserStockController userStockController;
    @Inject
    BillController billController;
    ////
    @EJB
    private BillFacade billFacade;
    @EJB
    private PharmaceuticalBillItemFacade pharmaceuticalBillItemFacade;
    @EJB
    private BillItemFacade billItemFacade;
    ////
    @EJB
    StoreBean storeBean;
    @Inject
    StoreCalculation storeCalculation;
    @EJB
    private BillNumberGenerator billNumberBean;

    private List<BillItem> billItems;
    UserStockContainer userStockContainer;
    /** Id of the request the current userStockContainer was made for (#26852). */
    Long userStockContainerRequestId;

    private double totalItemQuantity;

    public UserStockContainer getUserStockContainer() {
        if (userStockContainer == null) {
            userStockContainer = new UserStockContainer();
        }

        return userStockContainer;
    }

    public void setUserStockContainer(UserStockContainer userStockContainer) {
        this.userStockContainer = userStockContainer;
    }

    public void remove(BillItem billItem) {
        if (billItem.getTransUserStock() != null) {
            // Hardening, tracked under #26854.
            if (!billItem.getTransUserStock().isRetired()) {
                userStockController.removeUserStock(billItem.getTransUserStock(), getSessionController().getLoggedUser());
            }
        }

        getBillItems().remove(billItem.getSearialNo());
        int serialNo = 0;
        for (BillItem b : getBillItems()) {
            b.setSearialNo(serialNo++);
        }
    }

    public void makeNull() {
        getStoreBean().retiredAllUserStockContainer(getSessionController().getLoggedUser());
        requestedBill = null;
        issuedBill = null;
        printPreview = false;
        fromDate = null;
        toDate = null;
        billItems = null;
        userStockContainer = null;
        userStockContainerRequestId = null;
    }

    public StoreTransferIssueController() {
    }

    public String navigateToStoreIssueForRequests() {
        if (requestedBill == null) {
            JsfUtil.addErrorMessage("No Bill Selected");
            return "";
        }
        if (refuseIfRequestCancelled()) {
            return "";
        }
        if (refuseIfFullyIssued()) {
            return "";
        }
        createRequestIssueBillItems(requestedBill);
        return "/store/store_transfer_issue";
    }

    /**
     * Refuses a cancelled store transfer request (#26850). On refusal, retires the
     * stock reservations this issue page holds (#26852). Reservations of other
     * users and other pages are not touched.
     *
     * @return true when the request is cancelled and the operation is refused
     */
    boolean refuseIfRequestCancelled() {
        if (!isRequestCancelledFresh(getBillFacade(), requestedBill)) {
            return false;
        }
        JsfUtil.addErrorMessage(CANCELLED_REQUEST_MESSAGE);
        if (userStockController != null) {
            Long refusedId = requestedBill != null ? requestedBill.getId() : null;
            if (userStockController.releaseForRefusedRequest(userStockContainer, userStockContainerRequestId,
                    refusedId, getSessionController().getLoggedUser())) {
                userStockContainer = null;
                userStockContainerRequestId = null;
            }
        }
        return true;
    }

    /**
     * Hardening, tracked under #26854.
     *
     * @return true when the guard refuses the operation
     */
    boolean refuseIfFullyIssued() {
        if (!isFullyIssuedFresh(requestedBill)) {
            return false;
        }
        JsfUtil.addErrorMessage(FULLY_ISSUED_MESSAGE);
        releaseRefusedReservations();
        return true;
    }

    private void releaseRefusedReservations() {
        if (userStockController != null) {
            Long refusedId = requestedBill != null ? requestedBill.getId() : null;
            if (userStockController.releaseForRefusedRequest(userStockContainer, userStockContainerRequestId,
                    refusedId, getSessionController().getLoggedUser())) {
                userStockContainer = null;
                userStockContainerRequestId = null;
            }
        }
    }

    static final String FULLY_ISSUED_MESSAGE = "All items of this transfer request have already been issued.";
    static final String OVER_ISSUE_MESSAGE = "The issue quantity is more than the remaining quantity of the transfer request for ";

    /**
     * Remaining quantity of one request line: requested quantity less issued
     * quantity net of cancelled issues. Read fresh from the database.
     */
    double remainingQtyOf(BillItem requestItem) {
        double billedIssue = storeCalculation.getBilledIssuedByRequestedItem(requestItem, BillType.StoreTransferIssue);
        double cancelledIssue = storeCalculation.getCancelledIssuedByRequestedItem(requestItem, BillType.StoreTransferIssue);
        return requestItem.getQty() - (Math.abs(billedIssue) - Math.abs(cancelledIssue));
    }

    /**
     * Hardening, tracked under #26854.
     */
    boolean isFullyIssuedFresh(Bill request) {
        if (request == null || request.getId() == null) {
            return false;
        }
        List<BillItem> lines = billController.billItemsOfBill(request);
        if (lines == null || lines.isEmpty()) {
            return false;
        }
        for (BillItem line : lines) {
            if (remainingQtyOf(line) > REMAINING_TOLERANCE) {
                return false;
            }
        }
        return true;
    }

    /**
     * Hardening, tracked under #26854.
     */
    String firstOverIssuedItem() {
        Map<BillItem, Double> issuing = new LinkedHashMap<>();
        for (BillItem i : getBillItems()) {
            BillItem ref = i.getReferanceBillItem();
            double qty = issueQtyOf(i);
            if (ref == null || qty <= 0) {
                continue;
            }
            issuing.merge(ref, qty, Double::sum);
        }
        for (Map.Entry<BillItem, Double> e : issuing.entrySet()) {
            if (e.getValue() > remainingQtyOf(e.getKey()) + REMAINING_TOLERANCE) {
                return e.getKey().getItem() != null ? e.getKey().getItem().getName() : "an item";
            }
        }
        return null;
    }

    private static final double REMAINING_TOLERANCE = 0.001;

    /**
     * Hardening, tracked under #26854. Quantity used for the remaining-quantity check.
     */
    static double issueQtyOf(BillItem row) {
        double qty = Math.abs(row.getPharmaceuticalBillItem().getQty());
        if ((row.getItem() instanceof Ampp || row.getItem() instanceof Vmpp)
                && row.getItem().getDblValue() > 0) {
            qty = qty / row.getItem().getDblValue();
        }
        return qty;
    }

    static final String CANCELLED_REQUEST_MESSAGE = "This transfer request has been cancelled and cannot be issued.";

    /**
     * True when the store transfer request is cancelled or retired. Reads fresh database state
     * so a stale page cannot issue against a request cancelled after the page loaded (#26850).
     * The store flow has a single request bill, so there is no paired copy to check.
     */
    static boolean isRequestCancelledFresh(BillFacade facade, Bill request) {
        if (request == null) {
            return true;
        }
        Bill fresh = request;
        if (facade != null && request.getId() != null) {
            fresh = facade.findWithoutCache(request.getId());
        }
        return fresh == null || fresh.isCancelled() || fresh.isRetired();
    }

    public void createRequestIssueBillItems(Bill requestedBill) {
        userStockController.retiredAllUserStockContainer(getSessionController().getLoggedUser());
        makeNull();
        this.requestedBill = requestedBill;
        userStockContainerRequestId = requestedBill != null ? requestedBill.getId() : null;
        issuedBill = null;
        generateBillComponent();
    }

    public Bill getRequestedBill() {
        if (requestedBill == null) {
            requestedBill = new BilledBill();
        }
        return requestedBill;
    }

    public void setRequestedBill(Bill requestedBill) {
        getStoreBean().retiredAllUserStockContainer(getSessionController().getLoggedUser());
        makeNull();
        this.requestedBill = requestedBill;
        issuedBill = null;
        generateBillComponent();
    }

    public void generateBillComponent() {

        //User Stock Container Save if New Bill
        UserStockContainer usc = getStoreBean().saveUserStockContainer(getUserStockContainer(), getSessionController().getLoggedUser());
        userStockContainerRequestId = getRequestedBill().getId();
        List<BillItem> bis = billController.billItemsOfBill(getRequestedBill());
        getIssuedBill().setDepartment(requestedBill.getFromDepartment());
        getIssuedBill().setFromDepartment(getSessionController().getDepartment());
        getIssuedBill().setToDepartment(requestedBill.getDepartment());

        for (BillItem i : bis) {

            boolean flagStockFound = false;

            double billedIssue = storeCalculation.getBilledIssuedByRequestedItem(i, BillType.StoreTransferIssue);
            double cancelledIssue = storeCalculation.getCancelledIssuedByRequestedItem(i, BillType.StoreTransferIssue);

            double issuableQty = i.getQty() - (Math.abs(billedIssue) - Math.abs(cancelledIssue));

            List<StockQty> stockQtys = storeBean.getStockByQty(i.getItem(), issuableQty, getSessionController().getDepartment());

            for (StockQty sq : stockQtys) {

                if (sq.getQty() == 0) {
                    continue;
                }

                //Checking User Stock Entity
                if (!userStockController.isStockAvailable(sq.getStock(), sq.getQty(), getSessionController().getLoggedUser())) {
                    JsfUtil.addErrorMessage("Sorry Already Other User Try to Billing This Stock You Cant Add");
                    continue;
                }

                BillItem bItem = new BillItem();
                bItem.setSearialNo(getBillItems().size());
                bItem.setItem(i.getItem());
                bItem.setReferanceBillItem(i);

                bItem.setTmpQty(sq.getQty());

//               s bItem.setTmpSuggession(getSuggession(i.getBillItem().getItem()));
                //     //System.err.println("List "+bItem.getTmpSuggession());
                PharmaceuticalBillItem phItem = new PharmaceuticalBillItem();
                phItem.setBillItem(bItem);
                phItem.setQtyInUnit((double) sq.getQty());
                phItem.setPurchaseRateInUnit((double) sq.getStock().getItemBatch().getPurcahseRate());
                phItem.setRetailRateInUnit((double) sq.getStock().getItemBatch().getRetailsaleRate());
                phItem.setStock(sq.getStock());
                phItem.setDoe(sq.getStock().getItemBatch().getDateOfExpire());
                phItem.setItemBatch(sq.getStock().getItemBatch());
                phItem.setItemBatch(sq.getStock().getItemBatch());
                phItem.setQty(sq.getQty());
                bItem.setPharmaceuticalBillItem(phItem);

                //USER STOCK
                UserStock us = userStockController.saveUserStock(bItem, getSessionController().getLoggedUser(), usc);
                bItem.setTransUserStock(us);

                getBillItems().add(bItem);
                flagStockFound = true;

            }

            if (!flagStockFound) {
                BillItem bItem = new BillItem();
                bItem.setSearialNo(getBillItems().size());
                bItem.setItem(i.getItem());
                bItem.setReferanceBillItem(i);
                bItem.setTmpQty(0);
                getBillItems().add(bItem);
            }

        }

//        Stock stock = new Stock();
//        boolean flag = false;
//        for (BillItem b : getBillItems()) {
//            if (b.getPharmaceuticalBillItem().getStock().getId() == stock.getId()) {
//                flag = true;
//                break;
//            }
//            stock = b.getPharmaceuticalBillItem().getStock();
//        }
//
//        if (flag) {
//            billItems = null;
//            JsfUtil.addErrorMessage("There is Some Item in request that are added Multiple Time in Transfer request!!! please check request you can't issue errornus transfer request");
//        }
    }

    public void settle() {
        // Hardening, tracked under #26854.
        Long lockedRequestId = requestedBill != null ? requestedBill.getId() : null;
        try (TransferIssueRequestLock.Hold hold = TransferIssueRequestLock.getInstance()
                .tryAcquire(lockedRequestId)) {
            if (hold == null) {
                JsfUtil.addErrorMessage("Another user is issuing this request. Try again.");
                return;
            }
            settleLocked();
        }
    }

    static final String ALREADY_SAVED_MESSAGE = "This issue is already saved.";

    private void settleLocked() {
        // Hardening, tracked under #26854.
        if (issuedBill != null && issuedBill.getId() != null) {
            JsfUtil.addErrorMessage(ALREADY_SAVED_MESSAGE);
            return;
        }
        if (refuseIfRequestCancelled()) {
            return;
        }
        if (refuseIfFullyIssued()) {
            return;
        }
        String overIssued = firstOverIssuedItem();
        if (overIssued != null) {
            JsfUtil.addErrorMessage(OVER_ISSUE_MESSAGE + overIssued + ".");
            releaseRefusedReservations();
            return;
        }
        if (getIssuedBill().getToStaff() == null) {
            JsfUtil.addErrorMessage("Please Select Staff");
            return;
        }
        totalItemQuantity = 0;
        for (BillItem i : getBillItems()) {
            if (i.getPharmaceuticalBillItem().getStock() == null) {
                JsfUtil.addErrorMessage("Please Select Item Batch for " + i.getItem().getName());
                continue;
            }
            if (i.getQty() == 0.0 || i.getItem() instanceof Vmpp || i.getItem() instanceof Vmp) {
                continue;
            } else {
                totalItemQuantity += i.getQty();
            }

        }
        if (totalItemQuantity == 0) {
            JsfUtil.addErrorMessage("No Items Available for Issuing");
            return;
        }

        saveBill();

        for (BillItem i : getBillItems()) {

            i.getPharmaceuticalBillItem().setQtyInUnit(0 - i.getPharmaceuticalBillItem().getQtyInUnit());

            if (i.getQty() == 0.0 || i.getItem() instanceof Vmpp || i.getItem() instanceof Vmp) {
                continue;
            }

            i.setBill(getIssuedBill());
            i.setCreatedAt(Calendar.getInstance().getTime());
            i.setCreater(getSessionController().getLoggedUser());
            i.setPharmaceuticalBillItem(i.getPharmaceuticalBillItem());

            PharmaceuticalBillItem tmpPh = i.getPharmaceuticalBillItem();
            i.setPharmaceuticalBillItem(null);

            if (i.getId() == null) {
                getBillItemFacade().create(i);
            }

            if (tmpPh.getId() == null) {
                getPharmaceuticalBillItemFacade().create(tmpPh);
            }

            i.setPharmaceuticalBillItem(tmpPh);
            getBillItemFacade().edit(i);

            //Checking User Stock Entity
            if (!getStoreBean().isStockAvailable(tmpPh.getStock(), tmpPh.getQtyInUnit(), getSessionController().getLoggedUser())) {
                i.setTmpQty(0);
                getBillItemFacade().edit(i);
                getIssuedBill().getBillItems().add(i);
                continue;
            }

            //Remove Department Stock
            boolean returnFlag = getStoreBean().deductFromStock(i.getPharmaceuticalBillItem().getStock(),
                    Math.abs(i.getPharmaceuticalBillItem().getQtyInUnit()),
                    i.getPharmaceuticalBillItem(),
                    getSessionController().getDepartment());

            if (returnFlag) {

                //Addinng Staff
                Stock staffStock = getStoreBean().addToStock(i.getPharmaceuticalBillItem(),
                        Math.abs(i.getPharmaceuticalBillItem().getQtyInUnit()), getIssuedBill().getToStaff());

                i.getPharmaceuticalBillItem().setStaffStock(staffStock);

            } else {
                i.setTmpQty(0);
                getBillItemFacade().edit(i);
            }

            getPharmaceuticalBillItemFacade().edit(i.getPharmaceuticalBillItem());

            getIssuedBill().getBillItems().add(i);
        }

        getIssuedBill().setDeptId(getBillNumberBean().institutionBillNumberGenerator(getSessionController().getDepartment(), BillType.StoreTransferIssue, BillClassType.BilledBill, BillNumberSuffix.STTI));
        getIssuedBill().setInsId(getBillNumberBean().institutionBillNumberGenerator(getSessionController().getInstitution(), BillType.StoreTransferIssue, BillClassType.BilledBill, BillNumberSuffix.STTI));

        getIssuedBill().setInstitution(getSessionController().getInstitution());
        getIssuedBill().setDepartment(getSessionController().getDepartment());

        getIssuedBill().setToInstitution(getIssuedBill().getToDepartment().getInstitution());

        getIssuedBill().setCreater(getSessionController().getLoggedUser());
        getIssuedBill().setCreatedAt(Calendar.getInstance().getTime());

        getIssuedBill().setNetTotal(calTotal());

        getIssuedBill().setBackwardReferenceBill(getRequestedBill());

        getBillFacade().edit(getIssuedBill());

        //Update ReferenceBill
        //     getRequestedBill().setReferenceBill(getIssuedBill());
        // Hardening, tracked under #26852: the request bill is not saved here.
        getRequestedBill().getForwardReferenceBills().add(getIssuedBill());

        Bill b = getBillFacade().find(getIssuedBill().getId());

        // Hardening, tracked under #26854.
        markRequestFullyIssuedSafely();

        getStoreBean().retiredAllUserStockContainer(getSessionController().getLoggedUser());

        issuedBill = null;
        issuedBill = b;

        printPreview = true;

    }

    /**
     * Hardening, tracked under #26854. Failure of this update is logged and shown.
     */
    void markRequestFullyIssuedSafely() {
        try {
            markRequestFullyIssuedIfDone();
        } catch (RuntimeException e) {
            java.util.logging.Logger.getLogger(StoreTransferIssueController.class.getName())
                    .log(java.util.logging.Level.SEVERE, "Request completion update failed", e);
            JsfUtil.addErrorMessage("The issue is saved, but the request status was not updated.");
        }
    }

    /**
     * Hardening, tracked under #26854.
     */
    void markRequestFullyIssuedIfDone() {
        Bill req = getRequestedBill();
        if (req == null || req.getId() == null || req.isFullyIssued()) {
            return;
        }
        Bill fresh = getBillFacade().findWithoutCache(req.getId());
        if (fresh == null || fresh.isFullyIssued() || !isFullyIssuedFresh(fresh)) {
            return;
        }
        fresh.setFullyIssued(true);
        fresh.setFullyIssuedAt(new Date());
        fresh.setFullyIssuedBy(getSessionController().getLoggedUser());
        getBillFacade().edit(fresh);
        req.setFullyIssued(true);
        req.setFullyIssuedAt(fresh.getFullyIssuedAt());
        req.setFullyIssuedBy(fresh.getFullyIssuedBy());
    }

    private double calTotal() {
        double value = 0;
        int serialNo = 0;
        for (BillItem b : getIssuedBill().getBillItems()) {
            value += (b.getPharmaceuticalBillItem().getPurchaseRate() * b.getPharmaceuticalBillItem().getQty());
            b.setSearialNo(serialNo++);
        }

        return value;

    }

    @Inject
    private PharmacyController pharmacyController;

    public void onEdit(RowEditEvent event) {
        BillItem tmp = (BillItem) event.getObject();
        double availableStock = getStoreBean().getStockQty(tmp.getPharmaceuticalBillItem().getItemBatch(), getSessionController().getDepartment());

        if (availableStock < tmp.getPharmaceuticalBillItem().getQtyInUnit()) {
            tmp.setTmpQty(0.0);
            JsfUtil.addErrorMessage("You cant issue over than Stock Qty setted Old Value");
        }

        //Check Is There Any Other User using same Stock
        if (!getStoreBean().isStockAvailable(tmp.getPharmaceuticalBillItem().getStock(), tmp.getQty(), getSessionController().getLoggedUser())) {
            tmp.setTmpQty(0.0);
            JsfUtil.addErrorMessage("You cant issue over than Stock Qty setted Old Value");
        }

        getStoreBean().updateUserStock(tmp.getTransUserStock(), tmp.getQty());

    }

    public void onFocus(BillItem tmp) {
        getPharmacyController().setPharmacyItem(tmp.getItem());
    }

    private void saveBill() {
        getIssuedBill().setReferenceBill(getRequestedBill());
//        getIssuedBill().setToInstitution(getRequestedBill().getInstitution());
//        getIssuedBill().setToDepartment(getRequestedBill().getDepartment());

        if (getIssuedBill().getId() == null) {
            getBillFacade().create(getIssuedBill());
        }
    }

    public Bill getIssuedBill() {
        if (issuedBill == null) {
            issuedBill = new BilledBill();
            issuedBill.setBillType(BillType.StoreTransferIssue);
        }
        return issuedBill;
    }

    public void setIssuedBill(Bill issuedBill) {
        this.issuedBill = issuedBill;
    }

    public BillFacade getBillFacade() {
        return billFacade;
    }

    public void setBillFacade(BillFacade billFacade) {
        this.billFacade = billFacade;
    }

    public PharmaceuticalBillItemFacade getPharmaceuticalBillItemFacade() {
        return pharmaceuticalBillItemFacade;
    }

    public void setPharmaceuticalBillItemFacade(PharmaceuticalBillItemFacade pharmaceuticalBillItemFacade) {
        this.pharmaceuticalBillItemFacade = pharmaceuticalBillItemFacade;
    }

    public StoreBean getStoreBean() {
        return storeBean;
    }

    public void setStoreBean(StoreBean storeBean) {
        this.storeBean = storeBean;
    }

    public SessionController getSessionController() {
        return sessionController;
    }

    public void setSessionController(SessionController sessionController) {
        this.sessionController = sessionController;
    }

    public BillItemFacade getBillItemFacade() {
        return billItemFacade;
    }

    public void setBillItemFacade(BillItemFacade billItemFacade) {
        this.billItemFacade = billItemFacade;
    }

    public boolean isPrintPreview() {
        return printPreview;
    }

    public void setPrintPreview(boolean printPreview) {
        this.printPreview = printPreview;
    }

    public BillNumberGenerator getBillNumberBean() {
        return billNumberBean;
    }

    public void setBillNumberBean(BillNumberGenerator billNumberBean) {
        this.billNumberBean = billNumberBean;
    }

    public Date getFromDate() {
        if (fromDate == null) {
            fromDate = CommonFunctions.getStartOfDay(new Date());
        }
        return fromDate;
    }

    public Date getToDate() {
        if (toDate == null) {
            toDate = CommonFunctions.getEndOfDay(new Date());
        }
        return toDate;
    }

    public void setFromDate(Date fromDate) {
        this.fromDate = fromDate;
    }

    public void setToDate(Date toDate) {
        this.toDate = toDate;
    }

    public PharmacyController getPharmacyController() {
        return pharmacyController;
    }

    public void setPharmacyController(PharmacyController pharmacyController) {
        this.pharmacyController = pharmacyController;
    }

    public List<BillItem> getBillItems() {
        if (billItems == null) {

            billItems = new ArrayList<>();
        }
        return billItems;
    }

    public void setBillItems(List<BillItem> billItems) {
        this.billItems = billItems;
    }

    public double getTotalItemQuantity() {
        return totalItemQuantity;
    }

    public void setTotalItemQuantity(double totalItemQuantity) {
        this.totalItemQuantity = totalItemQuantity;
    }

}
