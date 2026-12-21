/*
 * Open Hospital Management Information System
 * Dr M H B Ariyaratne
 * buddhika.ari@gmail.com
 */
package com.divudi.bean.inward;

import com.divudi.bean.common.SessionController;
import com.divudi.core.util.JsfUtil;
import com.divudi.core.data.BillClassType;
import com.divudi.core.data.BillNumberSuffix;
import com.divudi.core.data.BillType;
import com.divudi.ejb.BillNumberGenerator;
import com.divudi.core.entity.Bill;
import com.divudi.core.entity.BillItem;
import com.divudi.core.entity.BilledBill;
import com.divudi.core.facade.BillFacade;
import com.divudi.core.facade.BillItemFacade;
import java.io.Serializable;
import java.util.Date;
import java.util.List;
import javax.ejb.EJB;
import javax.enterprise.context.SessionScoped;
import javax.inject.Inject;
import javax.inject.Named;

/**
 *
 * @author safrin
 */
@Named
@SessionScoped
public class IntrimPrintController implements Serializable {

    Bill currentBill;
    Bill previousBill;
    private double interimDiscount;
    @Inject
    BhtSummeryController bhtSummeryController;
    @Inject
    SessionController sessionController;
    @EJB
    BillFacade billFacade;
    @EJB
    BillItemFacade billItemFacade;
    @EJB
    BillNumberGenerator billNumberBean;

    public BillNumberGenerator getBillNumberBean() {
        return billNumberBean;
    }

    public void setBillNumberBean(BillNumberGenerator billNumberBean) {
        this.billNumberBean = billNumberBean;
    }

    public SessionController getSessionController() {
        return sessionController;
    }

    public void calAdjustedTotal() {
        double dbl = 0;
        for (BillItem b : getCurrentBill().getBillItems()) {
            dbl += b.getAdjustedValue();
        }

        getCurrentBill().setAdjustedTotal(dbl);
    }

    public void setSessionController(SessionController sessionController) {
        this.sessionController = sessionController;
    }

    public BillFacade getBillFacade() {
        return billFacade;
    }

    public void setBillFacade(BillFacade billFacade) {
        this.billFacade = billFacade;
    }

    public BillItemFacade getBillItemFacade() {
        return billItemFacade;
    }

    public void setBillItemFacade(BillItemFacade billItemFacade) {
        this.billItemFacade = billItemFacade;
    }

    public void makeNull() {
        currentBill = null;
        previousBill = null;
        interimDiscount = 0;
    }

    /**
     * Discount to show on the printed Interim Bill (issue #26526). Set when the
     * bill is made: only when the option is on and a discount was given.
     */
    public void setInterimDiscount(double interimDiscount) {
        this.interimDiscount = interimDiscount > 0 ? interimDiscount : 0;
    }

    /**
     * The discount to print for this bill: the one set for the bill being
     * printed now, and zero for any other bill (for example a reprint).
     */
    public double interimDiscountFor(Bill bill) {
        return bill != null && bill == currentBill ? interimDiscount : 0;
    }

    public BhtSummeryController getBhtSummeryController() {
        return bhtSummeryController;
    }

    public void setBhtSummeryController(BhtSummeryController bhtSummeryController) {
        this.bhtSummeryController = bhtSummeryController;
    }

    public void saveIntrimBill() {
        double different = Math.abs((getCurrentBill().getTotal() - getCurrentBill().getAdjustedTotal()));

        if (different > 0.1) {
            JsfUtil.addErrorMessage("Please Adjust category amount correctly");
            return;
        }

        List<BillItem> list = getCurrentBill().getBillItems();
        getCurrentBill().setBillItems(null);

        getCurrentBill().setDeptId(getBillNumberBean().departmentBillNumberGenerator(getSessionController().getDepartment(), BillType.InwardIntrimBill, BillClassType.BilledBill, BillNumberSuffix.INWINTRIM));
        getCurrentBill().setInsId(getBillNumberBean().institutionBillNumberGenerator(getSessionController().getInstitution(), BillType.InwardIntrimBill, BillClassType.BilledBill, BillNumberSuffix.INWINTRIM));
        getCurrentBill().setDepartment(getSessionController().getDepartment());
        getCurrentBill().setInstitution(getSessionController().getInstitution());
        getCurrentBill().setCreatedAt(new Date());
        getCurrentBill().setCreater(getSessionController().getLoggedUser());
        getBillFacade().create(getCurrentBill());

        for (BillItem b : list) {
            b.setCreatedAt(new Date());
            b.setCreater(getSessionController().getLoggedUser());
            getBillItemFacade().create(b);
        }

        getCurrentBill().setBillItems(list);
        getBillFacade().edit(getCurrentBill());

    }

    public Bill getCurrentBill() {
        if (currentBill == null) {
            currentBill = new BilledBill();
            currentBill.setBillType(BillType.InwardIntrimBill);
        }
        return currentBill;
    }

    public void setCurrentBill(Bill currentBill) {
        this.currentBill = currentBill;
    }

    public Bill getPreviousBill() {
        return previousBill;
    }

    public void setPreviousBill(Bill previousBill) {
        this.previousBill = previousBill;
    }

    /**
     * Creates a new instance of IntrimPrintController
     */
    public IntrimPrintController() {
    }

}
