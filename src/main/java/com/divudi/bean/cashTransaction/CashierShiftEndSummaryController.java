package com.divudi.bean.cashTransaction;

import com.divudi.bean.common.ConfigOptionApplicationController;
import com.divudi.bean.common.SessionController;
import com.divudi.bean.common.WebUserController;
import com.divudi.core.data.BillCategory;
import com.divudi.core.data.BillFinanceType;
import com.divudi.core.data.BillType;
import com.divudi.core.data.BillTypeAtomic;
import com.divudi.core.data.CountedServiceType;
import com.divudi.core.data.PaymentMethod;
import com.divudi.core.data.ServiceType;
import com.divudi.core.entity.Bill;
import com.divudi.core.entity.WebUser;
import com.divudi.core.facade.BillFacade;
import com.divudi.core.facade.PaymentFacade;
import com.divudi.core.util.JsfUtil;
import java.io.Serializable;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Date;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import javax.ejb.EJB;
import javax.enterprise.context.SessionScoped;
import javax.inject.Inject;
import javax.inject.Named;
import javax.persistence.TemporalType;

/**
 * Cashier Shift End Summary: a print-only A4 summary of one shift of the
 * logged-in cashier. It covers OPD (laboratory is billed through OPD),
 * Channelling, Pharmacy and Inward income, and the Channelling and Inward
 * doctor payments. Each value is split into Cash, Credit Card and Others.
 *
 * A shift is the payments created by the shift user on bills made after the
 * shift start bill and, for an ended shift, before the shift end bill.
 */
@Named
@SessionScoped
public class CashierShiftEndSummaryController implements Serializable {

    private static final long serialVersionUID = 1L;

    @EJB
    private PaymentFacade paymentFacade;
    @EJB
    private BillFacade billFacade;
    @Inject
    private SessionController sessionController;
    @Inject
    private WebUserController webUserController;
    @Inject
    private ConfigOptionApplicationController configOptionApplicationController;

    // Configuration keys (application scope). Changed only by an Admin in the page's Settings dialog.
    public static final String CFG_SHOW_OPD = "Cashier Shift End Summary - Show OPD Group";
    public static final String CFG_SHOW_CHANNELLING = "Cashier Shift End Summary - Show Channelling Group";
    public static final String CFG_SHOW_PHARMACY = "Cashier Shift End Summary - Show Pharmacy Group";
    public static final String CFG_SHOW_INWARD = "Cashier Shift End Summary - Show Inward Group";
    public static final String CFG_SHOW_BILL_COUNT = "Cashier Shift End Summary - Show Bill Count Column";

    private static final String SETTINGS_PRIVILEGE = "Admin";

    private boolean showBillCount = true;

    // Values in the Settings dialog
    private boolean settingShowOpd = true;
    private boolean settingShowChannelling = true;
    private boolean settingShowPharmacy = true;
    private boolean settingShowInward = true;
    private boolean settingShowBillCount = true;

    private Bill shiftStartBill;
    private Bill shiftEndBill;
    private Date generatedAt;

    private List<SummaryGroup> incomeGroups;
    private List<SummaryGroup> doctorPaymentGroups;
    private SummaryLine totalIncome;
    private SummaryLine totalDoctorPayments;
    private SummaryLine netTotal;

    // <editor-fold defaultstate="collapsed" desc="Settings">
    /**
     * Loads the five settings into the dialog fields.
     */
    public void prepareSettings() {
        settingShowOpd = configOptionApplicationController.getBooleanValueByKey(CFG_SHOW_OPD, true);
        settingShowChannelling = configOptionApplicationController.getBooleanValueByKey(CFG_SHOW_CHANNELLING, true);
        settingShowPharmacy = configOptionApplicationController.getBooleanValueByKey(CFG_SHOW_PHARMACY, true);
        settingShowInward = configOptionApplicationController.getBooleanValueByKey(CFG_SHOW_INWARD, true);
        settingShowBillCount = configOptionApplicationController.getBooleanValueByKey(CFG_SHOW_BILL_COUNT, true);
    }

    /**
     * Only a user with the Admin privilege can change the settings.
     */
    public boolean isCanChangeSettings() {
        return webUserController.hasPrivilege(SETTINGS_PRIVILEGE);
    }

    /**
     * Saves the five settings for the whole hospital. Checked again on the
     * server, so a user without the privilege cannot save.
     */
    public void saveSettings() {
        if (!isCanChangeSettings()) {
            JsfUtil.addErrorMessage("You do not have the privilege to change these settings.");
            return;
        }
        configOptionApplicationController.setBooleanValueByKey(CFG_SHOW_OPD, settingShowOpd);
        configOptionApplicationController.setBooleanValueByKey(CFG_SHOW_CHANNELLING, settingShowChannelling);
        configOptionApplicationController.setBooleanValueByKey(CFG_SHOW_PHARMACY, settingShowPharmacy);
        configOptionApplicationController.setBooleanValueByKey(CFG_SHOW_INWARD, settingShowInward);
        configOptionApplicationController.setBooleanValueByKey(CFG_SHOW_BILL_COUNT, settingShowBillCount);
        processSummary();
        JsfUtil.addSuccessMessage("Settings saved.");
    }
    // </editor-fold>

    // <editor-fold defaultstate="collapsed" desc="Navigation">
    /**
     * Opens the summary for the logged user's open shift. When there is no
     * open shift, it opens the user's last ended shift.
     */
    public String navigateToMyShiftEndSummary() {
        WebUser user = sessionController.getLoggedUser();
        Bill start = findOpenShiftStartBill(user);
        if (start == null) {
            start = findLastEndedShiftStartBill(user);
        }
        if (start == null) {
            JsfUtil.addErrorMessage("You have no shift. Start a shift first.");
            return null;
        }
        return openSummary(start);
    }

    /**
     * Opens the summary for a shift selected from My Shifts.
     */
    public String navigateToShiftEndSummary(Bill selectedShiftStartBill) {
        if (selectedShiftStartBill == null || selectedShiftStartBill.getId() == null) {
            JsfUtil.addErrorMessage("Select a shift.");
            return null;
        }
        Bill start = billFacade.find(selectedShiftStartBill.getId());
        if (start == null || start.getBillTypeAtomic() != BillTypeAtomic.FUND_SHIFT_START_BILL) {
            JsfUtil.addErrorMessage("This is not a shift start bill.");
            return null;
        }
        WebUser user = sessionController.getLoggedUser();
        if (user == null || start.getCreater() == null || !user.equals(start.getCreater())) {
            JsfUtil.addErrorMessage("You can only see your own shifts.");
            return null;
        }
        return openSummary(start);
    }

    private String openSummary(Bill start) {
        shiftStartBill = start;
        shiftEndBill = start.getReferenceBill();
        processSummary();
        return "/cashier/shift_end_cash_summary?faces-redirect=true";
    }
    // </editor-fold>

    // <editor-fold defaultstate="collapsed" desc="Processing">
    /**
     * Reads the payments of the shift again. For an open shift this brings the
     * figures up to now.
     */
    public void processSummary() {
        incomeGroups = new ArrayList<>();
        doctorPaymentGroups = new ArrayList<>();
        totalIncome = new SummaryLine("Total Income");
        totalDoctorPayments = new SummaryLine("Total Doctor Payments");
        netTotal = new SummaryLine("Net Total");
        generatedAt = new Date();
        if (shiftStartBill == null) {
            return;
        }
        if (!isOwnedByLoggedUser()) {
            // Another user signed in on this session: drop the earlier cashier's shift.
            shiftStartBill = null;
            shiftEndBill = null;
            return;
        }
        if (shiftEndBill == null && shiftStartBill.getId() != null) {
            Bill reloaded = billFacade.find(shiftStartBill.getId());
            if (reloaded != null) {
                shiftStartBill = reloaded;
                shiftEndBill = reloaded.getReferenceBill();
            }
        }

        List<BillTypeAtomic> btas = allReportBillTypes();
        Map<BillTypeAtomic, SummaryLine> values = new EnumMap<>(BillTypeAtomic.class);
        Map<BillTypeAtomic, Long> billCounts = new EnumMap<>(BillTypeAtomic.class);
        fetchValuesAndCounts(btas, values, billCounts);

        showBillCount = configOptionApplicationController.getBooleanValueByKey(CFG_SHOW_BILL_COUNT, true);
        if (configOptionApplicationController.getBooleanValueByKey(CFG_SHOW_OPD, true)) {
            incomeGroups.add(buildIncomeGroup("OPD (including Laboratory)", opdIncomeBillTypes(), values, billCounts));
        }
        if (configOptionApplicationController.getBooleanValueByKey(CFG_SHOW_CHANNELLING, true)) {
            incomeGroups.add(buildIncomeGroup("Channelling", channellingIncomeBillTypes(), values, billCounts));
        }
        if (configOptionApplicationController.getBooleanValueByKey(CFG_SHOW_PHARMACY, true)) {
            incomeGroups.add(buildIncomeGroup("Pharmacy", pharmacyIncomeBillTypes(), values, billCounts));
        }
        if (configOptionApplicationController.getBooleanValueByKey(CFG_SHOW_INWARD, true)) {
            incomeGroups.add(buildIncomeGroup("Inward", inwardIncomeBillTypes(), values, billCounts));
        }

        doctorPaymentGroups.add(buildDoctorPaymentGroup("Channelling Doctor Payments",
                channellingDoctorPaymentBillTypes(), channellingDoctorPaymentReturnBillTypes(), values, billCounts));
        doctorPaymentGroups.add(buildDoctorPaymentGroup("Inward Doctor Payments",
                inwardDoctorPaymentBillTypes(), inwardDoctorPaymentReturnBillTypes(), values, billCounts));

        for (SummaryGroup g : incomeGroups) {
            totalIncome.addLine(g.getNetLine());
        }
        for (SummaryGroup g : doctorPaymentGroups) {
            totalDoctorPayments.addLine(g.getNetLine());
        }
        // Doctor payments are stored as negative values, so they are added.
        netTotal.addLine(totalIncome);
        netTotal.addLine(totalDoctorPayments);
    }

    private List<BillTypeAtomic> allReportBillTypes() {
        List<BillTypeAtomic> btas = new ArrayList<>();
        btas.addAll(opdIncomeBillTypes());
        btas.addAll(channellingIncomeBillTypes());
        btas.addAll(pharmacyIncomeBillTypes());
        btas.addAll(inwardIncomeBillTypes());
        btas.addAll(channellingDoctorPaymentBillTypes());
        btas.addAll(channellingDoctorPaymentReturnBillTypes());
        btas.addAll(inwardDoctorPaymentBillTypes());
        btas.addAll(inwardDoctorPaymentReturnBillTypes());
        return btas;
    }

    private StringBuilder shiftWhereClause(Map<String, Object> m, List<BillTypeAtomic> btas) {
        StringBuilder where = new StringBuilder();
        where.append(" from Payment p join p.bill b ")
                .append(" where p.retired=:ret ")
                .append(" and p.creater=:user ")
                .append(" and b.billTypeAtomic in :btas ")
                .append(" and b.id > :startId ");
        m.put("ret", false);
        m.put("user", shiftStartBill.getCreater());
        m.put("btas", btas);
        m.put("startId", shiftStartBill.getId());
        if (shiftEndBill != null && shiftEndBill.getId() != null) {
            where.append(" and b.id < :endId ");
            m.put("endId", shiftEndBill.getId());
        }
        return where;
    }

    /**
     * Paid value by bill type, split into Cash, Credit Card and Others, and the
     * number of different bills by bill type. Both come from one query, so
     * they always agree. A bill paid with two methods counts once.
     */
    private void fetchValuesAndCounts(List<BillTypeAtomic> btas,
            Map<BillTypeAtomic, SummaryLine> values, Map<BillTypeAtomic, Long> billCounts) {
        Map<String, Object> m = new HashMap<>();
        String jpql = "select b.billTypeAtomic, p.paymentMethod, b.id, sum(p.paidValue) "
                + shiftWhereClause(m, btas)
                + " group by b.billTypeAtomic, p.paymentMethod, b.id";
        List<Object[]> rows = paymentFacade.findObjectArrayByJpql(jpql, m, TemporalType.TIMESTAMP);
        if (rows == null) {
            return;
        }
        Map<BillTypeAtomic, Set<Long>> billIds = new EnumMap<>(BillTypeAtomic.class);
        for (Object[] r : rows) {
            if (r == null || r[0] == null) {
                continue;
            }
            BillTypeAtomic bta = (BillTypeAtomic) r[0];
            PaymentMethod pm = (PaymentMethod) r[1];
            double value = r[3] == null ? 0.0 : ((Number) r[3]).doubleValue();
            SummaryLine line = values.get(bta);
            if (line == null) {
                line = new SummaryLine(bta.getLabel());
                values.put(bta, line);
            }
            line.addValue(pm, value);
            if (r[2] != null) {
                billIds.computeIfAbsent(bta, k -> new HashSet<>()).add(((Number) r[2]).longValue());
            }
        }
        for (Map.Entry<BillTypeAtomic, Set<Long>> e : billIds.entrySet()) {
            billCounts.put(e.getKey(), (long) e.getValue().size());
        }
    }

    private void addBillType(SummaryLine target, BillTypeAtomic bta,
            Map<BillTypeAtomic, SummaryLine> values, Map<BillTypeAtomic, Long> billCounts) {
        SummaryLine v = values.get(bta);
        if (v != null) {
            target.addValues(v);
        }
        Long c = billCounts.get(bta);
        if (c != null) {
            target.addBillCount(c);
        }
    }

    private SummaryGroup buildIncomeGroup(String name, List<BillTypeAtomic> btas,
            Map<BillTypeAtomic, SummaryLine> values, Map<BillTypeAtomic, Long> billCounts) {
        SummaryLine collections = new SummaryLine("Collections");
        SummaryLine cancellations = new SummaryLine("Cancellations");
        SummaryLine refunds = new SummaryLine("Refunds");
        for (BillTypeAtomic bta : btas) {
            BillCategory category = bta.getBillCategory();
            if (category == BillCategory.CANCELLATION) {
                addBillType(cancellations, bta, values, billCounts);
            } else if (category == BillCategory.REFUND) {
                addBillType(refunds, bta, values, billCounts);
            } else {
                addBillType(collections, bta, values, billCounts);
            }
        }
        SummaryGroup g = new SummaryGroup(name);
        g.getLines().add(collections);
        g.getLines().add(cancellations);
        g.getLines().add(refunds);
        return g;
    }

    private SummaryGroup buildDoctorPaymentGroup(String name, List<BillTypeAtomic> payments,
            List<BillTypeAtomic> returns, Map<BillTypeAtomic, SummaryLine> values,
            Map<BillTypeAtomic, Long> billCounts) {
        SummaryLine paid = new SummaryLine("Payments");
        SummaryLine returned = new SummaryLine("Cancellations and Returns");
        for (BillTypeAtomic bta : payments) {
            addBillType(paid, bta, values, billCounts);
        }
        for (BillTypeAtomic bta : returns) {
            addBillType(returned, bta, values, billCounts);
        }
        SummaryGroup g = new SummaryGroup(name);
        g.getLines().add(paid);
        g.getLines().add(returned);
        return g;
    }
    // </editor-fold>

    // <editor-fold defaultstate="collapsed" desc="Bill type sets">
    private static boolean movesCash(BillTypeAtomic bta) {
        return bta.getBillFinanceType() == BillFinanceType.CASH_IN
                || bta.getBillFinanceType() == BillFinanceType.CASH_OUT;
    }

    /**
     * OPD bills, cancellations and refunds (packages included). The laboratory
     * bills through OPD, so lab income is here. Credit settlements are left
     * out.
     */
    private List<BillTypeAtomic> opdIncomeBillTypes() {
        List<BillTypeAtomic> list = new ArrayList<>();
        for (BillTypeAtomic bta : BillTypeAtomic.values()) {
            if (bta.getServiceType() == ServiceType.OPD
                    && movesCash(bta)
                    && bta.getCountedServiceType() != CountedServiceType.CREDIT_SETTLE_BY_COMPANY
                    && bta.getCountedServiceType() != CountedServiceType.CREDIT_SETTLE_BY_PATIENT) {
                list.add(bta);
            }
        }
        return list;
    }

    /**
     * Channelling bills (consultant and scanning sessions), cancellations and
     * refunds. Doctor payments and credit company payments are left out.
     */
    private List<BillTypeAtomic> channellingIncomeBillTypes() {
        List<BillTypeAtomic> list = new ArrayList<>();
        for (BillTypeAtomic bta : BillTypeAtomic.values()) {
            if (bta.getServiceType() == ServiceType.CHANNELLING
                    && movesCash(bta)
                    && bta.getCountedServiceType() == CountedServiceType.CHANNELLING) {
                list.add(bta);
            }
        }
        return list;
    }

    /**
     * Pharmacy sales, including sale-for-cashier bills settled at the cashier,
     * with their cancellations and refunds. Based on the bill types of the
     * Cashier Summary reports (SearchController), with every sale type that
     * takes a payment (including sale without stock) and every reversal of
     * those sales (cancellations, refunds, and the cancellation of a refund).
     * Purchases, GRNs, donations, orders and credit company payments are not
     * income and are left out.
     */
    private List<BillTypeAtomic> pharmacyIncomeBillTypes() {
        return new ArrayList<>(Arrays.asList(
                // Collections
                BillTypeAtomic.PHARMACY_RETAIL_SALE,
                BillTypeAtomic.PHARMACY_RETAIL_SALE_PREBILL_SETTLED_AT_CASHIER,
                BillTypeAtomic.PHARMACY_WHOLESALE,
                BillTypeAtomic.PHARMACY_SALE_WITHOUT_STOCK,
                BillTypeAtomic.PHARMACY_RETAIL_SALE_WITHOUT_STOCKS,
                // Cancellations
                BillTypeAtomic.PHARMACY_RETAIL_SALE_CANCELLED,
                BillTypeAtomic.PHARMACY_WHOLESALE_CANCELLED,
                BillTypeAtomic.PHARMACY_SALE_WITHOUT_STOCK_CANCELLED,
                // A cancelled refund gives the money back to income.
                BillTypeAtomic.PHARMACY_RETURN_ITEMS_AND_PAYMENTS_CANCELLATION,
                // Refunds
                BillTypeAtomic.PHARMACY_RETAIL_SALE_REFUND,
                BillTypeAtomic.PHARMACY_RETAIL_SALE_RETURN_ITEMS_AND_PAYMENTS,
                BillTypeAtomic.PHARMACY_RETAIL_SALE_RETURN_ITEM_PAYMENTS,
                BillTypeAtomic.PHARMACY_WHOLESALE_REFUND,
                BillTypeAtomic.PHARMACY_SALE_WITHOUT_STOCK_REFUND));
    }

    /**
     * Inward money received: deposits, payments, post final bill payments,
     * appointments, with their cancellations and refunds. Services added to a
     * BHT are paid through these bills.
     */
    private List<BillTypeAtomic> inwardIncomeBillTypes() {
        List<BillTypeAtomic> list = new ArrayList<>();
        for (BillTypeAtomic bta : BillTypeAtomic.values()) {
            if (bta.getServiceType() == ServiceType.INWARD
                    && movesCash(bta)
                    && bta.getCountedServiceType() == CountedServiceType.INWARD
                    && bta != BillTypeAtomic.INWARD_SERVICE_PROFESSIONAL_PAYMENT_BILL) {
                list.add(bta);
            }
        }
        return list;
    }

    private List<BillTypeAtomic> channellingDoctorPaymentBillTypes() {
        return BillTypeAtomic.findByCountedServiceType(CountedServiceType.CHANNELLING_PROFESSIONAL_PAYMENT);
    }

    private List<BillTypeAtomic> channellingDoctorPaymentReturnBillTypes() {
        return BillTypeAtomic.findByCountedServiceType(CountedServiceType.CHANNELLING_PROFESSIONAL_PAYMENT_RETURN);
    }

    /**
     * Inward doctor payments. Selected by counted service type, not by finance
     * type, because PROFESSIONAL_PAYMENT_FOR_STAFF_FOR_INWARD_SERVICE is marked
     * CASH_IN although it pays money out. The old (deprecated) inward payment
     * bill type is kept so older shifts still show.
     */
    private List<BillTypeAtomic> inwardDoctorPaymentBillTypes() {
        List<BillTypeAtomic> list = new ArrayList<>(
                BillTypeAtomic.findByCountedServiceType(CountedServiceType.INWARD_PROFESSIONAL_PAYMENT));
        list.add(BillTypeAtomic.INWARD_SERVICE_PROFESSIONAL_PAYMENT_BILL);
        return list;
    }

    private List<BillTypeAtomic> inwardDoctorPaymentReturnBillTypes() {
        return BillTypeAtomic.findByCountedServiceType(CountedServiceType.INWARD_PROFESSIONAL_PAYMENT_RETURN);
    }
    // </editor-fold>

    // <editor-fold defaultstate="collapsed" desc="Shift lookup">
    private Bill findOpenShiftStartBill(WebUser user) {
        if (user == null) {
            return null;
        }
        String jpql = "select b from Bill b "
                + " where b.creater=:user "
                + " and b.retired=:ret "
                + " and b.billType=:bt "
                + " and b.referenceBill is null "
                + " order by b.id desc";
        Map<String, Object> m = new HashMap<>();
        m.put("user", user);
        m.put("ret", false);
        m.put("bt", BillType.ShiftStartFundBill);
        return billFacade.findFirstByJpql(jpql, m);
    }

    private Bill findLastEndedShiftStartBill(WebUser user) {
        if (user == null) {
            return null;
        }
        String jpql = "select b from Bill b "
                + " where b.creater=:user "
                + " and b.retired=:ret "
                + " and b.billType=:bt "
                + " and b.referenceBill is not null "
                + " order by b.id desc";
        Map<String, Object> m = new HashMap<>();
        m.put("user", user);
        m.put("ret", false);
        m.put("bt", BillType.ShiftStartFundBill);
        return billFacade.findFirstByJpql(jpql, m);
    }
    // </editor-fold>

    // <editor-fold defaultstate="collapsed" desc="Getters">
    public boolean isSettingShowOpd() {
        return settingShowOpd;
    }

    public void setSettingShowOpd(boolean settingShowOpd) {
        this.settingShowOpd = settingShowOpd;
    }

    public boolean isSettingShowChannelling() {
        return settingShowChannelling;
    }

    public void setSettingShowChannelling(boolean settingShowChannelling) {
        this.settingShowChannelling = settingShowChannelling;
    }

    public boolean isSettingShowPharmacy() {
        return settingShowPharmacy;
    }

    public void setSettingShowPharmacy(boolean settingShowPharmacy) {
        this.settingShowPharmacy = settingShowPharmacy;
    }

    public boolean isSettingShowInward() {
        return settingShowInward;
    }

    public void setSettingShowInward(boolean settingShowInward) {
        this.settingShowInward = settingShowInward;
    }

    public boolean isSettingShowBillCount() {
        return settingShowBillCount;
    }

    public void setSettingShowBillCount(boolean settingShowBillCount) {
        this.settingShowBillCount = settingShowBillCount;
    }

    /**
     * True when the selected shift belongs to the user signed in now. The page
     * shows the report only then.
     */
    public boolean isOwnedByLoggedUser() {
        WebUser user = sessionController.getLoggedUser();
        return shiftStartBill != null && user != null
                && shiftStartBill.getCreater() != null
                && user.equals(shiftStartBill.getCreater());
    }

    public boolean isShowBillCount() {
        return showBillCount;
    }

    public boolean isShiftEnded() {
        return shiftEndBill != null;
    }

    public Bill getShiftStartBill() {
        return shiftStartBill;
    }

    public Bill getShiftEndBill() {
        return shiftEndBill;
    }

    public Date getGeneratedAt() {
        return generatedAt;
    }

    public List<SummaryGroup> getIncomeGroups() {
        return incomeGroups;
    }

    public List<SummaryGroup> getDoctorPaymentGroups() {
        return doctorPaymentGroups;
    }

    public SummaryLine getTotalIncome() {
        return totalIncome;
    }

    public SummaryLine getTotalDoctorPayments() {
        return totalDoctorPayments;
    }

    public SummaryLine getNetTotal() {
        return netTotal;
    }
    // </editor-fold>

    // <editor-fold defaultstate="collapsed" desc="Row classes">
    /**
     * One report line: values split into Cash, Credit Card and Others.
     */
    public static class SummaryLine implements Serializable {

        private static final long serialVersionUID = 1L;
        private final String label;
        private double cash;
        private double card;
        private double others;
        private long billCount;

        public SummaryLine(String label) {
            this.label = label;
        }

        void addValue(PaymentMethod pm, double value) {
            if (pm == PaymentMethod.Cash) {
                cash += value;
            } else if (pm == PaymentMethod.Card) {
                card += value;
            } else {
                others += value;
            }
        }

        void addValues(SummaryLine other) {
            cash += other.cash;
            card += other.card;
            others += other.others;
        }

        void addBillCount(long count) {
            billCount += count;
        }

        void addLine(SummaryLine other) {
            addValues(other);
            billCount += other.billCount;
        }

        public String getLabel() {
            return label;
        }

        public double getCash() {
            return cash;
        }

        public double getCard() {
            return card;
        }

        public double getOthers() {
            return others;
        }

        public double getTotal() {
            return cash + card + others;
        }

        public long getBillCount() {
            return billCount;
        }
    }

    public static class SummaryGroup implements Serializable {

        private static final long serialVersionUID = 1L;
        private final String name;
        private final List<SummaryLine> lines = new ArrayList<>();

        public SummaryGroup(String name) {
            this.name = name;
        }

        public String getName() {
            return name;
        }

        public List<SummaryLine> getLines() {
            return lines;
        }

        public SummaryLine getNetLine() {
            SummaryLine net = new SummaryLine("Net " + name);
            for (SummaryLine l : lines) {
                net.addLine(l);
            }
            return net;
        }
    }
    // </editor-fold>
}
