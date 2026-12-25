package com.divudi.bean.inward;

import com.divudi.bean.common.ConfigOptionApplicationController;
import com.divudi.bean.common.WebUserController;
import com.divudi.core.data.dto.CombinedPaymentReceiptCalculator;
import com.divudi.core.data.dto.CombinedPaymentReceiptLine;
import com.divudi.core.entity.PatientEncounter;
import com.divudi.core.facade.BillFacade;
import com.divudi.core.util.JsfUtil;
import java.io.Serializable;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.logging.Level;
import java.util.logging.Logger;
import javax.ejb.EJB;
import javax.enterprise.context.SessionScoped;
import javax.inject.Inject;
import javax.inject.Named;
import javax.persistence.TemporalType;

/**
 * Combined payment receipt of one admission, opened from the Inpatient
 * Dashboard. It is a report, not a financial entry: it reads bills and writes
 * nothing (no bill, no bill number, no payment row, no cash flow).
 *
 * Lists the patient payments (deposits, payments, post-final payments) and the
 * refunds of them as minus. Cancelled bills and cancellation bills are both
 * left out, so a cancelled payment never shows. Credit company payments are
 * not part of it. See CombinedPaymentReceiptCalculator.
 */
@Named
@SessionScoped
public class InwardCombinedPaymentReceiptController implements Serializable {

    private static final long serialVersionUID = 1L;
    private static final Logger LOGGER = Logger.getLogger(InwardCombinedPaymentReceiptController.class.getName());

    public static final String BUTTON_OPTION_KEY = "Inward - Show Combined Payment Receipt Button";
    /**
     * Config key: paper type of the combined payment receipt. Allowed values:
     * A4 (default, the original layout), FiveFivePrePrinted (5x5 paper that
     * already has the hospital header: no header is printed and printing starts
     * below the top offset) and FiveFiveBlank (5x5 blank paper: the header is
     * printed). Any other value is treated as A4.
     */
    public static final String KEY_PAPER_TYPE = "Inward Combined Payment Receipt - Paper Type";
    /**
     * Config key: distance from the top of the page where printing starts on
     * pre-printed 5x5 paper. Only a CSS length in in, mm or cm is used; anything
     * else falls back to 1.0in.
     */
    public static final String KEY_TOP_OFFSET = "Inward Combined Payment Receipt - Five Five Pre-Printed Top Offset";
    public static final String PAPER_A4 = "A4";
    public static final String PAPER_FIVE_FIVE_PRE_PRINTED = "FiveFivePrePrinted";
    public static final String PAPER_FIVE_FIVE_BLANK = "FiveFiveBlank";
    public static final String DEFAULT_TOP_OFFSET = "1.0in";
    public static final String BLANK_TOP_PADDING = "0.15in";
    private static final java.util.regex.Pattern SAFE_CSS_LENGTH
            = java.util.regex.Pattern.compile("^\\d{1,2}(\\.\\d{1,2})?(in|mm|cm)$");

    /**
     * The privilege that guards Make a Payment on the Inpatient Dashboard.
     */
    private static final String PAYMENT_PRIVILEGE = "InwardDoctorPaymentAccess";

    @EJB
    private BillFacade billFacade;
    @Inject
    private ConfigOptionApplicationController configOptionApplicationController;
    @Inject
    private WebUserController webUserController;

    private PatientEncounter patientEncounter;
    private List<CombinedPaymentReceiptLine> lines = new ArrayList<>();
    private double totalPaid;

    public String getPaperType() {
        String v = configOptionApplicationController.getShortTextValueByKey(KEY_PAPER_TYPE, PAPER_A4);
        v = v == null ? "" : v.trim();
        if (PAPER_FIVE_FIVE_PRE_PRINTED.equalsIgnoreCase(v)) {
            return PAPER_FIVE_FIVE_PRE_PRINTED;
        }
        if (PAPER_FIVE_FIVE_BLANK.equalsIgnoreCase(v)) {
            return PAPER_FIVE_FIVE_BLANK;
        }
        return PAPER_A4;
    }

    public boolean isFiveFive() {
        return !PAPER_A4.equals(getPaperType());
    }

    /** The header is printed on A4 and on blank 5x5 paper, never on pre-printed paper. */
    public boolean isHeaderPrinted() {
        return !PAPER_FIVE_FIVE_PRE_PRINTED.equals(getPaperType());
    }

    /** A safe CSS length for the top offset; "0" on A4, a small padding on blank 5x5 paper. */
    public String getTopOffset() {
        if (PAPER_FIVE_FIVE_BLANK.equals(getPaperType())) {
            return BLANK_TOP_PADDING;
        }
        if (!PAPER_FIVE_FIVE_PRE_PRINTED.equals(getPaperType())) {
            return "0";
        }
        String v = configOptionApplicationController.getShortTextValueByKey(KEY_TOP_OFFSET, DEFAULT_TOP_OFFSET);
        v = v == null ? "" : v.trim().toLowerCase();
        return SAFE_CSS_LENGTH.matcher(v).matches() ? v : DEFAULT_TOP_OFFSET;
    }

    /**
     * True when the dashboard button may show: the option is on and the user
     * holds the inward payment privilege.
     */
    public boolean isButtonVisible() {
        return configOptionApplicationController.getBooleanValueByKey(BUTTON_OPTION_KEY, false)
                && webUserController.hasPrivilege(PAYMENT_PRIVILEGE);
    }

    /**
     * Navigation method: loads the lines fresh and opens the receipt page.
     */
    public String navigateToCombinedPaymentReceipt(PatientEncounter pe) {
        if (!isButtonVisible()) {
            JsfUtil.addErrorMessage("The combined payment receipt is not available.");
            return "";
        }
        if (pe == null || pe.getId() == null) {
            JsfUtil.addErrorMessage("No admission selected.");
            return "";
        }
        List<CombinedPaymentReceiptLine> fetched;
        try {
            fetched = fetchLines(pe.getId());
        } catch (RuntimeException e) {
            LOGGER.log(Level.SEVERE, "Combined payment receipt query failed", e);
            JsfUtil.addErrorMessage("The payments could not be read. No receipt is shown. Try again.");
            return "";
        }
        patientEncounter = pe;
        lines = fetched;
        totalPaid = CombinedPaymentReceiptCalculator.total(lines);
        return "/inward/inward_combined_payment_receipt?faces-redirect=true";
    }

    /**
     * Read-only. Cancellation types are not in the type list, and a bill that
     * was cancelled (flag set, or a cancellation bill points at it) is left
     * out, so the receipt shows only payments that stand. Ids are bound, not
     * entities. The admission and its child encounters are read, as in
     * BhtSummeryController.refreshProcessingSnapshotIfStale. A query failure
     * propagates, so a failed read never gives a 0.00 receipt.
     */
    private List<CombinedPaymentReceiptLine> fetchLines(Long encounterId) {
        Map<String, Object> params = new HashMap<>();
        String jpql = "select new com.divudi.core.data.dto.CombinedPaymentReceiptLine("
                + " b.id, b.deptId, b.insId, b.createdAt, b.billTypeAtomic, b.paymentMethod, b.netTotal) "
                + " from Bill b join b.patientEncounter e left join e.parentEncounter p "
                + " where b.retired = false "
                + " and b.cancelled = false "
                + " and b.cancelledBill is null "
                + " and (e.id = :peId or p.id = :peId) "
                + " and b.billTypeAtomic in :btas "
                + " order by b.createdAt, b.id ";
        params.put("peId", encounterId);
        params.put("btas", CombinedPaymentReceiptCalculator.INCLUDED_TYPES);
        @SuppressWarnings("unchecked")
        List<CombinedPaymentReceiptLine> fetched = (List<CombinedPaymentReceiptLine>) billFacade
                .findLightsByJpqlStrict(jpql, params, TemporalType.TIMESTAMP, Integer.MAX_VALUE);
        return fetched != null ? fetched : new ArrayList<CombinedPaymentReceiptLine>();
    }

    public PatientEncounter getPatientEncounter() {
        return patientEncounter;
    }

    public List<CombinedPaymentReceiptLine> getLines() {
        return lines;
    }

    public double getTotalPaid() {
        return totalPaid;
    }
}
