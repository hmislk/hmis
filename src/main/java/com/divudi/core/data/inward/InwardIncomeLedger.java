package com.divudi.core.data.inward;

import java.io.Serializable;
import java.util.ArrayList;
import java.util.Collection;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.function.Function;

/**
 * The lines of the Inpatient Income Ledger (issue #27477): the Inpatient
 * Invoice Journal summed to one line per service. Pure arithmetic with no
 * queries, so it can be unit tested.
 *
 * Every total comes from the journal. An amount that no line explains is shown
 * on its own line instead of being hidden in a total.
 */
public class InwardIncomeLedger implements Serializable {

    private static final long serialVersionUID = 1L;
    /** Half a cent: smaller differences are floating point noise. */
    private static final double TOLERANCE = 0.005;

    public enum MedicineSource {
        ETU("ETU Medicine"),
        THEATRE("Theatre Medicine"),
        PHARMACY("Pharmacy Medicine"),
        /** Issued by a department of any other type, or of no type. */
        OTHER("Other Departments Medicine");

        private final String label;

        MedicineSource(String label) {
            this.label = label;
        }

        public String getLabel() {
            return label;
        }
    }

    public enum LineType {
        SECTION, ITEM, SUBTOTAL, TOTAL, DEDUCTION, NET
    }

    /** One row of the report. A null value is an empty cell. */
    public static class Line implements Serializable {

        private static final long serialVersionUID = 1L;
        private final LineType type;
        private final String label;
        private final Double amount;
        private final Double serviceCharge;
        private final Double discount;
        private final Double net;

        public Line(LineType type, String label, Double amount, Double serviceCharge, Double discount, Double net) {
            this.type = type;
            this.label = label;
            this.amount = amount;
            this.serviceCharge = serviceCharge;
            this.discount = discount;
            this.net = net;
        }

        public LineType getType() { return type; }
        public String getLabel() { return label; }
        public Double getAmount() { return amount; }
        public Double getServiceCharge() { return serviceCharge; }
        public Double getDiscount() { return discount; }
        public Double getNet() { return net; }

        /** CSS class of the row on the page. */
        public String getStyleClass() {
            return "ledger-" + type.name().toLowerCase();
        }
    }

    /** The journal's grand totals, which the ledger must end on. */
    public static class JournalTotals {

        public double gross;
        public double serviceCharge;
        /** Discounts of the services plus the charge type discounts of the final bill. */
        public double serviceDiscount;
        public double billLevelDiscount;
        public double adjustment;
        public double net;
    }

    /** Medicine income with neither an issue nor a named service, such as a package's price when nothing was issued. */
    static final String MEDICINE_NOT_ISSUED = "Medicine Not Issued";

    static final String HOSPITAL_PART = " (Hospital Fee)";

    /** {amount, service charge, discount} */
    private final Map<InwardChargeType, double[]> services = new EnumMap<>(InwardChargeType.class);
    private final Map<MedicineSource, double[]> medicines = new EnumMap<>(MedicineSource.class);
    private final double[] professionalFees = new double[3];
    private final double[] technicianFees = new double[3];
    /** Services filed under Medicine, by service name. */
    private final Map<String, double[]> medicineServices = new TreeMap<>();

    public void addCharge(InwardChargeType type, double amount, double serviceCharge, double discount) {
        add(services.computeIfAbsent(type, k -> new double[3]), amount, serviceCharge, discount);
    }

    /**
     * Moves one admission's doctor and technician fees out of the charge type
     * that the journal counts them under, into Professional Fees and Technician
     * Fees.
     *
     * @param amount            the admission's amount of the type, fees included
     * @param all               {amount, service charge, discount} of all staff fees of the type
     * @param technician        the technicians' part of it
     * @param finalBillDiscount the final bill's discount on the type. On a fee
     *                          type it belongs to the fees; on a service it stays
     *                          on the service as far as the service has an amount
     *                          of its own.
     */
    public void moveStaffFees(InwardChargeType type, double amount, double[] all, double[] technician,
            double finalBillDiscount) {
        double[] taken = takeStaffFees(type, amount, all, technician, finalBillDiscount);
        addCharge(type, -taken[0], -taken[1], -taken[2]);
    }

    /**
     * As moveStaffFees, for a caller that lowers the charge itself: medicine is
     * not one charge line but a set of departments and services.
     *
     * @return {amount, service charge, discount} to take off the charge
     */
    public double[] takeStaffFees(InwardChargeType type, double amount, double[] all, double[] technician,
            double finalBillDiscount) {
        double moved = isFeeType(type)
                ? Math.min(finalBillDiscount, Math.max(0, all[0]))
                : finalBillDiscount - Math.min(finalBillDiscount, Math.max(0, amount - all[0]));
        double technicianShare = all[0] > TOLERANCE ? Math.min(1, Math.max(0, technician[0] / all[0])) : 0;
        double technicianDiscount = technician[2] + Math.min(moved, Math.round(moved * technicianShare * 100) / 100.0);
        double allDiscount = all[2] + moved;
        add(professionalFees, all[0] - technician[0], all[1] - technician[1], allDiscount - technicianDiscount);
        add(technicianFees, technician[0], technician[1], technicianDiscount);
        return new double[]{all[0], all[1], allDiscount};
    }

    /** The services less the staff fees billed with them, both as {amount, service charge, discount} by name. */
    public static Map<String, double[]> withoutStaffFees(Map<String, double[]> services, Map<String, double[]> staffFees) {
        Map<String, double[]> result = new TreeMap<>();
        for (Map.Entry<String, double[]> e : services.entrySet()) {
            double[] rest = e.getValue().clone();
            double[] fees = staffFees.getOrDefault(e.getKey(), new double[3]);
            add(rest, -fees[0], -fees[1], -fees[2]);
            result.put(e.getKey(), rest);
        }
        return result;
    }

    public static boolean isFeeType(InwardChargeType type) {
        return type == InwardChargeType.ProfessionalCharge || type == InwardChargeType.DoctorAndNurses
                || type == InwardChargeType.TechnicianAndParamedicalCharge;
    }

    /**
     * Splits one admission's medicine into what the departments issued, shown
     * under Medicine, and the services filed under Medicine, which no
     * department issued and which are shown by name under Inward Services.
     *
     * @param amount        the admission's Medicine amount on the journal
     * @param serviceCharge its Medicine service charge
     * @param discount      its Medicine discount, without departmentDiscounts
     * @param departmentDiscounts discounts that the final bill gives to the
     *                      medicine of one department
     * @param issued        {gross, margin} per source, from the issue bills
     * @param billedServices {gross, margin, discount} per service name
     * @param packagePriced true when the admission's package covers medicine, so
     *                      the journal shows the package's price and not the
     *                      actual value; that price is shared out in proportion
     */
    public void addMedicine(double amount, double serviceCharge, double discount,
            Map<MedicineSource, Double> departmentDiscounts, Map<MedicineSource, double[]> issued,
            Map<String, double[]> billedServices, boolean packagePriced) {
        List<double[]> targets = new ArrayList<>();
        List<double[]> parts = new ArrayList<>();
        for (Map.Entry<MedicineSource, double[]> e : issued.entrySet()) {
            targets.add(medicines.computeIfAbsent(e.getKey(), k -> new double[3]));
            parts.add(new double[]{e.getValue()[0], e.getValue()[1], 0});
        }
        for (Map.Entry<String, double[]> e : billedServices.entrySet()) {
            targets.add(medicineServices.computeIfAbsent(e.getKey(), k -> new double[3]));
            parts.add(e.getValue());
        }
        double[] actual = new double[3];
        double[] weights = new double[parts.size()];
        for (int i = 0; i < weights.length; i++) {
            double[] v = parts.get(i);
            add(actual, v[0], v[1], v[2]);
            // Shared by the positive parts only: with a return in another department the
            // net can be close to zero, and shares of it would be far above the amount.
            weights[i] = Math.max(0, v[0]);
        }
        boolean repriced = packagePriced
                && (Math.abs(actual[0] - amount) > TOLERANCE || Math.abs(actual[1] - serviceCharge) > TOLERANCE);
        // A discount on the whole charge type belongs to no single part. The package
        // price replaces the services' own discounts, also when it equals the actual value.
        double[] discounts = shareInCents(packagePriced ? discount : discount - actual[2], weights);
        double[] amounts = shareInCents(amount, weights);
        double[] charges = shareInCents(serviceCharge, weights);
        double[] rest = {amount, serviceCharge, discount};
        for (int i = 0; i < weights.length; i++) {
            double[] v = parts.get(i);
            double partAmount = repriced ? amounts[i] : v[0];
            double partCharge = repriced ? charges[i] : v[1];
            double partDiscount = discounts[i] + (packagePriced ? 0 : v[2]);
            add(targets.get(i), partAmount, partCharge, partDiscount);
            add(rest, -partAmount, -partCharge, -partDiscount);
        }
        add(medicineServices.computeIfAbsent(MEDICINE_NOT_ISSUED, k -> new double[3]), rest[0], rest[1], rest[2]);
        for (Map.Entry<MedicineSource, Double> e : departmentDiscounts.entrySet()) {
            add(medicines.computeIfAbsent(e.getKey(), k -> new double[3]), 0, 0, e.getValue());
        }
    }

    /**
     * Shares a value in proportion to the weights, in whole cents, so the
     * printed parts add up to it. Each share is rounded down, then the cents
     * left over go one by one to the shares that lost most, so no share gets
     * the opposite sign. A fraction of a cent stays with the largest part. With
     * no weight at all nothing is shared.
     */
    static double[] shareInCents(double value, double[] weights) {
        double[] shares = new double[weights.length];
        double sum = 0;
        int largest = 0;
        for (int i = 0; i < weights.length; i++) {
            sum += weights[i];
            largest = weights[i] > weights[largest] ? i : largest;
        }
        if (sum <= TOLERANCE) {
            return shares;
        }
        double noise = 0.000001;
        double sign = Math.signum(value);
        long total = (long) Math.floor(Math.abs(value) * 100 + noise);
        long left = total;
        long[] cents = new long[weights.length];
        double[] lost = new double[weights.length];
        List<Integer> order = new ArrayList<>();
        for (int i = 0; i < weights.length; i++) {
            double exact = total * weights[i] / sum;
            cents[i] = (long) Math.floor(exact + noise);
            lost[i] = exact - cents[i];
            left -= cents[i];
            if (weights[i] > 0) {
                order.add(i);
            }
        }
        order.sort((x, y) -> Double.compare(lost[y], lost[x]));
        for (int i = 0; i < left; i++) {
            cents[order.get(i % order.size())]++;
        }
        for (int i = 0; i < weights.length; i++) {
            shares[i] = sign * cents[i] / 100.0;
        }
        shares[largest] += value - sign * total / 100.0;
        return shares;
    }

    /**
     * Takes the final bill discounts on medicine by department out of the
     * discounts per charge type, so that each one is counted once, on the line
     * of its department.
     */
    public static Map<MedicineSource, Double> takeDepartmentDiscounts(Map<InwardChargeType, Double> discounts) {
        Map<MedicineSource, Double> result = new EnumMap<>(MedicineSource.class);
        for (InwardChargeType type : new ArrayList<>(discounts.keySet())) {
            MedicineSource source = medicineSourceOf(type);
            if (source != null) {
                result.merge(source, discounts.remove(type), Double::sum);
            }
        }
        return result;
    }

    /** The department of a final bill row for medicine by department; null for any other type. */
    private static MedicineSource medicineSourceOf(InwardChargeType type) {
        switch (type) {
            case Etu_Medicine:
                return MedicineSource.ETU;
            case Theatre_Medicine:
                return MedicineSource.THEATRE;
            case Pharmacy_Medicine:
                return MedicineSource.PHARMACY;
            case Opd_Medicine:
            case Inward_Medicine:
            case Store_Medicine:
            case Inventry_Medicine:
            case Other_Medicine:
                return MedicineSource.OTHER;
            default:
                return null;
        }
    }

    private static void add(double[] target, double amount, double serviceCharge, double discount) {
        target[0] += amount;
        target[1] += serviceCharge;
        target[2] += discount;
    }

    /**
     * @param order           charge types in the journal's column order
     * @param label           the journal's column name of a charge type
     */
    public List<Line> buildLines(List<InwardChargeType> order, Function<InwardChargeType, String> label,
            JournalTotals journal) {
        List<Line> lines = new ArrayList<>();
        double[] all = new double[3];

        lines.add(section("Medicine"));
        double[] medicine = new double[3];
        for (MedicineSource source : MedicineSource.values()) {
            double[] v = medicines.getOrDefault(source, new double[3]);
            if (source != MedicineSource.OTHER || hasValue(v)) {
                lines.add(line(LineType.ITEM, source.getLabel(), v));
            }
            add(medicine, v[0], v[1], v[2]);
        }
        lines.add(line(LineType.SUBTOTAL, "Total Medicine", medicine));
        add(all, medicine[0], medicine[1], medicine[2]);

        double[] inward = new double[3];
        List<Line> serviceLines = new ArrayList<>();
        for (InwardChargeType type : orderedTypes(order)) {
            double[] v = services.get(type);
            if (v == null || !hasValue(v)) {
                continue;
            }
            add(inward, v[0], v[1], v[2]);
            // What is left of a fee type is a charge with no doctor or technician on it.
            serviceLines.add(line(LineType.ITEM, label.apply(type) + (isFeeType(type) ? HOSPITAL_PART : ""), v));
        }
        for (Map.Entry<String, double[]> e : medicineServices.entrySet()) {
            double[] v = e.getValue();
            if (hasValue(v)) {
                add(inward, v[0], v[1], v[2]);
                serviceLines.add(line(LineType.ITEM, e.getKey(), v));
            }
        }

        lines.add(section("Professional Charges"));
        lines.add(line(LineType.ITEM, "Professional Fees", professionalFees));
        lines.add(line(LineType.ITEM, "Technician Fees", technicianFees));
        double[] fees = professionalFees.clone();
        add(fees, technicianFees[0], technicianFees[1], technicianFees[2]);
        lines.add(line(LineType.SUBTOTAL, "Total Professional Charges", fees));
        add(all, fees[0], fees[1], fees[2]);

        lines.add(section("Inward Services"));
        lines.addAll(serviceLines);
        lines.add(line(LineType.SUBTOTAL, "Total Inward Services", inward));
        add(all, inward[0], inward[1], inward[2]);

        double[] unclassified = {journal.gross - all[0], journal.serviceCharge - all[1], journal.serviceDiscount - all[2]};
        if (hasValue(unclassified)) {
            lines.add(line(LineType.ITEM, "Charges With No Category", unclassified));
        }
        lines.add(line(LineType.TOTAL, "Total of All Services",
                new double[]{journal.gross, journal.serviceCharge, journal.serviceDiscount}));
        lines.add(new Line(LineType.DEDUCTION, "Less: Bill Level Discount", null, null,
                clean(journal.billLevelDiscount), clean(-journal.billLevelDiscount)));
        if (Math.abs(journal.adjustment) > TOLERANCE) {
            lines.add(new Line(LineType.ITEM, "Final Bill Adjustment", null, null, null, clean(journal.adjustment)));
        }
        lines.add(new Line(LineType.NET, "Net Total", clean(journal.gross), clean(journal.serviceCharge),
                clean(journal.serviceDiscount + journal.billLevelDiscount), clean(journal.net)));
        return lines;
    }

    /** The journal's order, then any charged type the journal's list leaves out. */
    private List<InwardChargeType> orderedTypes(Collection<InwardChargeType> order) {
        List<InwardChargeType> result = new ArrayList<>(order);
        for (InwardChargeType type : services.keySet()) {
            if (!result.contains(type)) {
                result.add(type);
            }
        }
        return result;
    }

    private static boolean hasValue(double[] v) {
        return Math.abs(v[0]) > TOLERANCE || Math.abs(v[1]) > TOLERANCE || Math.abs(v[2]) > TOLERANCE;
    }

    private static Line section(String label) {
        return new Line(LineType.SECTION, label, null, null, null, null);
    }

    private static Line line(LineType type, String label, double[] v) {
        return new Line(type, label, clean(v[0]), clean(v[1]), clean(v[2]), clean(v[0] + v[1] - v[2]));
    }

    /** Floating point noise would print as -0.00. */
    private static double clean(double v) {
        return Math.abs(v) < TOLERANCE ? 0.0 : v;
    }
}
