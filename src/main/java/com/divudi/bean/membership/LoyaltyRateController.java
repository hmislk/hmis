package com.divudi.bean.membership;

import com.divudi.bean.common.SessionController;
import com.divudi.bean.common.WebUserController;
import com.divudi.core.data.BillTypeAtomic;
import com.divudi.core.entity.membership.LoyaltyRate;
import com.divudi.core.entity.membership.MembershipScheme;
import com.divudi.core.facade.LoyaltyRateFacade;
import com.divudi.core.util.JsfUtil;
import java.io.Serializable;
import java.util.ArrayList;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import javax.ejb.EJB;
import javax.enterprise.context.SessionScoped;
import javax.inject.Inject;
import javax.inject.Named;

/**
 * Screen to set the loyalty point earning rate (percent of the bill) for each
 * membership scheme and bill type. Issue #25848.
 */
@Named
@SessionScoped
public class LoyaltyRateController implements Serializable {

    private static final long serialVersionUID = 1L;

    /** Bill types that earn points today. Add a type here when its settle path calls the service. */
    private static final BillTypeAtomic[] SUPPORTED_BILL_TYPES = {BillTypeAtomic.OPD_BILL_WITH_PAYMENT};

    @EJB
    private LoyaltyRateFacade rateFacade;
    @Inject
    private SessionController sessionController;
    @Inject
    private WebUserController webUserController;

    private MembershipScheme scheme;
    private List<RateRow> rows = new ArrayList<>();

    public static class RateRow implements Serializable {

        private static final long serialVersionUID = 1L;
        private BillTypeAtomic billTypeAtomic;
        private Double ratePercent;

        public BillTypeAtomic getBillTypeAtomic() {
            return billTypeAtomic;
        }

        public void setBillTypeAtomic(BillTypeAtomic billTypeAtomic) {
            this.billTypeAtomic = billTypeAtomic;
        }

        public Double getRatePercent() {
            return ratePercent;
        }

        public void setRatePercent(Double ratePercent) {
            this.ratePercent = ratePercent;
        }
    }

    public String navigateToLoyaltyRates() {
        scheme = null;
        rows = new ArrayList<>();
        return "/membership/admin/loyalty_rates?faces-redirect=true";
    }

    public void loadRows() {
        rows = new ArrayList<>();
        if (scheme == null) {
            return;
        }
        for (BillTypeAtomic bta : SUPPORTED_BILL_TYPES) {
            RateRow r = new RateRow();
            r.setBillTypeAtomic(bta);
            LoyaltyRate existing = findActive(scheme, bta);
            r.setRatePercent(existing == null ? 0.0 : existing.getRatePercent());
            rows.add(r);
        }
    }

    public void save() {
        if (!webUserController.hasPrivilege("LoyaltyRatesManage")) {
            JsfUtil.addErrorMessage("You have no privilege to set loyalty point rates.");
            return;
        }
        if (scheme == null) {
            JsfUtil.addErrorMessage("Select a membership scheme.");
            return;
        }
        if (rows == null || rows.isEmpty()) {
            JsfUtil.addErrorMessage("The page is out of date. Select the membership scheme again.");
            return;
        }
        for (RateRow r : rows) {
            double v = r.getRatePercent() == null ? 0.0 : r.getRatePercent();
            if (v < 0 || v > 100) {
                JsfUtil.addErrorMessage("The rate must be from 0 to 100 percent.");
                return;
            }
        }
        for (RateRow r : rows) {
            double v = r.getRatePercent() == null ? 0.0 : r.getRatePercent();
            LoyaltyRate existing = findActive(scheme, r.getBillTypeAtomic());
            if (existing == null && v > 0) {
                LoyaltyRate n = new LoyaltyRate();
                n.setMembershipScheme(scheme);
                n.setBillTypeAtomic(r.getBillTypeAtomic());
                n.setRatePercent(v);
                n.setCreatedAt(new Date());
                n.setCreater(sessionController.getLoggedUser());
                rateFacade.create(n);
            } else if (existing != null && v > 0) {
                existing.setRatePercent(v);
                rateFacade.edit(existing);
            } else if (existing != null) {
                // Retire every active row, not only the newest one.
                for (LoyaltyRate active : findAllActive(scheme, r.getBillTypeAtomic())) {
                    active.setRetired(true);
                    active.setRetiredAt(new Date());
                    active.setRetirer(sessionController.getLoggedUser());
                    rateFacade.edit(active);
                }
            }
        }
        JsfUtil.addSuccessMessage("Loyalty point rates saved.");
        loadRows();
    }

    private LoyaltyRate findActive(MembershipScheme ms, BillTypeAtomic bta) {
        Map<String, Object> m = new HashMap<>();
        m.put("ms", ms.getId());
        m.put("bta", bta);
        m.put("ret", false);
        return rateFacade.findFirstByJpql("select r from LoyaltyRate r where r.retired=:ret"
                + " and r.membershipScheme.id=:ms and r.billTypeAtomic=:bta order by r.id desc", m);
    }

    private List<LoyaltyRate> findAllActive(MembershipScheme ms, BillTypeAtomic bta) {
        Map<String, Object> m = new HashMap<>();
        m.put("ms", ms.getId());
        m.put("bta", bta);
        m.put("ret", false);
        List<LoyaltyRate> list = rateFacade.findByJpql("select r from LoyaltyRate r where r.retired=:ret"
                + " and r.membershipScheme.id=:ms and r.billTypeAtomic=:bta order by r.id desc", m);
        return list == null ? new ArrayList<>() : list;
    }

    public MembershipScheme getScheme() {
        return scheme;
    }

    public void setScheme(MembershipScheme scheme) {
        this.scheme = scheme;
    }

    public List<RateRow> getRows() {
        return rows;
    }

    public void setRows(List<RateRow> rows) {
        this.rows = rows;
    }
}
