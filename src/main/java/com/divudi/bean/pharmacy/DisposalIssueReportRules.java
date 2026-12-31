package com.divudi.bean.pharmacy;

import com.divudi.core.data.BillTypeAtomic;
import java.util.Arrays;
import java.util.List;
import java.util.Map;

/**
 * Rules that the disposal issue (consumption) reports have in common: which
 * bills they count, and how a cancellation changes the totals.
 */
public final class DisposalIssueReportRules {

    private DisposalIssueReportRules() {
    }

    /**
     * PHARMACY_ISSUE_CANCELLED is the type of older disposal cancellations.
     * Cancelled transfer issues have it too, so always use it together with
     * {@link #settledCondition(String)}.
     */
    public static List<BillTypeAtomic> billTypes() {
        return Arrays.asList(
                BillTypeAtomic.PHARMACY_DISPOSAL_ISSUE,
                BillTypeAtomic.PHARMACY_DISPOSAL_ISSUE_RETURN,
                BillTypeAtomic.PHARMACY_DISPOSAL_ISSUE_CANCELLED,
                BillTypeAtomic.PHARMACY_ISSUE_CANCELLED);
    }

    public static boolean isCancellation(BillTypeAtomic type) {
        return type == BillTypeAtomic.PHARMACY_DISPOSAL_ISSUE_CANCELLED
                || type == BillTypeAtomic.PHARMACY_ISSUE_CANCELLED;
    }

    /**
     * JPQL condition for the bills that count. An issue always counts: a draft
     * issue has the type PHARMACY_DISPOSAL_ISSUE_PRE. A draft return has the type
     * of a settled one, so a return must be completed or have its billed bill:
     * older settled returns do not have the completed flag, but settling has
     * always set the billed bill and saving a draft does not. A cancellation
     * counts when the disposal issue points to it: that link is saved in the last
     * step, so a cancellation that failed before the end is left out.
     *
     * The billed bill is read in a subquery. A test of the path itself changes a
     * LEFT JOIN of the billed bill in the same query to an inner join, and then
     * the issues are lost.
     *
     * @param bill alias or path of the bill in the query
     */
    public static String settledCondition(String bill) {
        return "((" + bill + ".billTypeAtomic NOT IN :disposalCancelTypes"
                + " AND (" + bill + ".billTypeAtomic <> :disposalReturnType"
                + " OR " + bill + ".completed = true"
                + " OR EXISTS (SELECT disposalReturn.id FROM Bill disposalReturn WHERE disposalReturn = " + bill
                + " AND disposalReturn.billedBill IS NOT NULL)))"
                + " OR (" + bill + ".billTypeAtomic IN :disposalCancelTypes"
                + " AND EXISTS (SELECT disposal.id FROM Bill disposal WHERE disposal.cancelledBill = " + bill
                + " AND disposal.cancelled = true"
                + " AND disposal.billTypeAtomic = :disposalIssueType)))";
    }

    /**
     * JPQL condition for the department type filter. Cancellations saved before
     * the type was copied to them have none, so they use the type of the issue
     * that points to them. Use it together with {@link #settledCondition(String)}
     * and its parameters.
     *
     * @param bill alias or path of the bill in the query
     */
    public static String departmentTypeCondition(String bill) {
        return "(" + bill + ".departmentType IN :departmentTypes"
                + " OR (" + bill + ".departmentType IS NULL"
                + " AND " + bill + ".billTypeAtomic IN :disposalCancelTypes"
                + " AND EXISTS (SELECT typedIssue.id FROM Bill typedIssue WHERE typedIssue.cancelledBill = " + bill
                + " AND typedIssue.departmentType IN :departmentTypes)))";
    }

    public static void addSettledParameters(Map<String, Object> parameters) {
        parameters.put("disposalCancelTypes", Arrays.asList(
                BillTypeAtomic.PHARMACY_DISPOSAL_ISSUE_CANCELLED,
                BillTypeAtomic.PHARMACY_ISSUE_CANCELLED));
        parameters.put("disposalIssueType", BillTypeAtomic.PHARMACY_DISPOSAL_ISSUE);
        parameters.put("disposalReturnType", BillTypeAtomic.PHARMACY_DISPOSAL_ISSUE_RETURN);
    }

    /**
     * Consumption value of a stored stock value. Issues are stored negative and
     * returns positive. A cancellation always decreases the consumption: older
     * ones are stored with the sign of the issue and newer ones with the
     * opposite sign, so the stored sign is not used.
     */
    public static double consumptionValue(BillTypeAtomic type, double storedValue) {
        return isCancellation(type) ? 0 - Math.abs(storedValue) : 0 - storedValue;
    }

    /**
     * JPQL sum of a value. Cancellations use absolute values, because one group
     * can contain both stored signs.
     */
    public static String sumJpql(BillTypeAtomic type, String path) {
        String value = "COALESCE(" + path + ", 0.0)";
        return isCancellation(type) ? "SUM(ABS(" + value + "))" : "SUM(" + value + ")";
    }

    /**
     * Quantity in the direction of the stock: an issue is negative, a return or
     * a cancellation is positive. The stored sign is not used.
     */
    public static double stockQuantity(BillTypeAtomic type, double storedQuantity) {
        return type == BillTypeAtomic.PHARMACY_DISPOSAL_ISSUE
                ? 0 - Math.abs(storedQuantity) : Math.abs(storedQuantity);
    }
}
