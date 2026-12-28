package com.divudi.core.data.inward;

import com.divudi.core.data.inward.InwardIncomeLedger.JournalTotals;
import com.divudi.core.data.inward.InwardIncomeLedger.Line;
import com.divudi.core.data.inward.InwardIncomeLedger.MedicineSource;
import java.util.Arrays;
import java.util.Collections;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Inpatient Income Ledger lines (issue #27477). */
class InwardIncomeLedgerTest {

    private static final Map<String, double[]> NO_SERVICES = Collections.emptyMap();
    private static final Map<MedicineSource, Double> NO_DISCOUNTS = Collections.emptyMap();

    /** Service charge: ETU none, Theatre 40%, Pharmacy 50%. */
    private static Map<MedicineSource, double[]> issued(double etu, double theatre, double pharmacy) {
        Map<MedicineSource, double[]> m = new EnumMap<>(MedicineSource.class);
        m.put(MedicineSource.ETU, new double[]{etu, 0});
        m.put(MedicineSource.THEATRE, new double[]{theatre, theatre * 0.4});
        m.put(MedicineSource.PHARMACY, new double[]{pharmacy, pharmacy * 0.5});
        return m;
    }

    private static JournalTotals journal(double gross, double charge, double discount, double billDiscount, double adjustment) {
        JournalTotals j = new JournalTotals();
        j.gross = gross;
        j.serviceCharge = charge;
        j.serviceDiscount = discount;
        j.billLevelDiscount = billDiscount;
        j.adjustment = adjustment;
        j.net = gross + charge - discount - billDiscount + adjustment;
        return j;
    }

    private static List<Line> build(InwardIncomeLedger ledger, JournalTotals j) {
        return ledger.buildLines(Arrays.asList(InwardChargeType.values()), InwardChargeType::name, j);
    }

    private static Line find(List<Line> lines, String label) {
        return lines.stream().filter(l -> l.getLabel().equals(label)).findFirst().orElse(null);
    }

    @Test
    void splitsMedicineAndEndsOnTheJournalTotals() {
        InwardIncomeLedger ledger = new InwardIncomeLedger();
        ledger.addMedicine(600, 230, 0, NO_DISCOUNTS, issued(100, 200, 300), NO_SERVICES, false);
        ledger.addCharge(InwardChargeType.Laboratory, 1000, 140, 50);
        ledger.addCharge(InwardChargeType.ProfessionalCharge, 5000, 0, 0);
        List<Line> lines = build(ledger, journal(6600, 370, 50, 80, 0));

        assertEquals(100, find(lines, "ETU Medicine").getNet(), 0.001);
        assertEquals(280, find(lines, "Theatre Medicine").getNet(), 0.001);
        assertEquals(450, find(lines, "Pharmacy Medicine").getNet(), 0.001);
        assertEquals(50, find(lines, "Laboratory").getDiscount(), 0.001);
        assertEquals(1090, find(lines, "Laboratory").getNet(), 0.001);
        assertEquals(6920, find(lines, "Total of All Services").getNet(), 0.001);
        assertEquals(-80, find(lines, "Less: Bill Level Discount").getNet(), 0.001);
        assertEquals(130, find(lines, "Net Total").getDiscount(), 0.001);
        assertEquals(6840, find(lines, "Net Total").getNet(), 0.001);
        assertNull(find(lines, "Charges With No Category"));
    }

    @Test
    void hidesTheLinesThatHaveNoValue() {
        InwardIncomeLedger ledger = new InwardIncomeLedger();
        ledger.addMedicine(300, 100, 0, NO_DISCOUNTS, issued(100, 0, 200), NO_SERVICES, false);
        ledger.addCharge(InwardChargeType.Laboratory, 0, 0, 0);
        List<Line> lines = build(ledger, journal(300, 100, 0, 0, 0));

        assertNull(find(lines, "Other Departments Medicine"));
        assertNull(find(lines, "Laboratory"));
        assertNull(find(lines, "Charges With No Category"));
        assertNull(find(lines, "Final Bill Adjustment"));
        assertNotNull(find(lines, "Theatre Medicine"));
    }

    @Test
    void medicineServicesAreInwardServicesUnderTheirOwnName() {
        InwardIncomeLedger ledger = new InwardIncomeLedger();
        Map<String, double[]> services = Collections.singletonMap("Medicine Charges", new double[]{150, 10, 5});
        ledger.addMedicine(450, 110, 5, NO_DISCOUNTS, issued(100, 0, 200), services, false);
        List<Line> lines = build(ledger, journal(450, 110, 5, 0, 0));
        assertEquals(300, find(lines, "Total Medicine").getAmount(), 0.001);
        assertEquals(0, find(lines, "Total Medicine").getDiscount(), 0.001);
        assertEquals(155, find(lines, "Medicine Charges").getNet(), 0.001);
        assertEquals(155, find(lines, "Total Inward Services").getNet(), 0.001);
        assertNull(find(lines, "Other Departments Medicine"));
        assertNull(find(lines, "Medicine Not Issued"));
        assertNull(find(lines, "Charges With No Category"));
    }

    @Test
    void medicineOfAnyOtherDepartmentStaysInMedicine() {
        InwardIncomeLedger ledger = new InwardIncomeLedger();
        Map<MedicineSource, double[]> issued = issued(100, 0, 200);
        issued.put(MedicineSource.OTHER, new double[]{50, 0});
        ledger.addMedicine(350, 100, 0, NO_DISCOUNTS, issued, NO_SERVICES, false);
        List<Line> lines = build(ledger, journal(350, 100, 0, 0, 0));
        assertEquals(50, find(lines, "Other Departments Medicine").getAmount(), 0.001);
        assertEquals(350, find(lines, "Total Medicine").getAmount(), 0.001);
        assertEquals(0, find(lines, "Total Inward Services").getAmount(), 0.001);
    }

    @Test
    void chargeTypeDiscountIsSharedOverIssuesAndServices() {
        InwardIncomeLedger ledger = new InwardIncomeLedger();
        Map<String, double[]> services = Collections.singletonMap("Medicine Charges", new double[]{100, 0, 0});
        ledger.addMedicine(400, 100, 40, NO_DISCOUNTS, issued(100, 0, 200), services, false);
        List<Line> lines = build(ledger, journal(400, 100, 40, 0, 0));
        assertEquals(20, find(lines, "Pharmacy Medicine").getDiscount(), 0.001);
        assertEquals(10, find(lines, "Medicine Charges").getDiscount(), 0.001);
    }

    @Test
    void packagePriceIsSharedInProportion() {
        InwardIncomeLedger ledger = new InwardIncomeLedger();
        ledger.addMedicine(1000, 0, 0, NO_DISCOUNTS, issued(100, 200, 100), NO_SERVICES, true);
        List<Line> lines = build(ledger, journal(1000, 0, 0, 0, 0));
        assertEquals(250, find(lines, "ETU Medicine").getAmount(), 0.001);
        assertEquals(500, find(lines, "Theatre Medicine").getAmount(), 0.001);
        assertEquals(0, find(lines, "Theatre Medicine").getServiceCharge(), 0.001);
        assertNull(find(lines, "Other Departments Medicine"));
    }

    @Test
    void packagePriceWithNoIssuesIsNotMedicineOfADepartment() {
        InwardIncomeLedger ledger = new InwardIncomeLedger();
        ledger.addMedicine(1000, 0, 0, NO_DISCOUNTS, new EnumMap<>(MedicineSource.class), NO_SERVICES, true);
        List<Line> lines = build(ledger, journal(1000, 0, 0, 0, 0));
        assertEquals(1000, find(lines, "Medicine Not Issued").getAmount(), 0.001);
        assertEquals(0, find(lines, "Total Medicine").getAmount(), 0.001);
    }

    @Test
    void staffFeesLeaveTheServiceTheyWereBilledWith() {
        InwardIncomeLedger ledger = new InwardIncomeLedger();
        ledger.addCharge(InwardChargeType.ProfessionalCharge, 5000, 0, 0);
        ledger.addCharge(InwardChargeType.TechnicianAndParamedicalCharge, 100, 0, 0);
        ledger.addCharge(InwardChargeType.Laboratory, 60, 6, 0);
        ledger.addCharge(InwardChargeType.SyringePump, 200, 0, 0);
        ledger.moveStaffFees(InwardChargeType.ProfessionalCharge, 5000, new double[]{4900, 0, 0}, new double[3], 0);
        ledger.moveStaffFees(InwardChargeType.TechnicianAndParamedicalCharge, 100, new double[]{100, 0, 0}, new double[]{100, 0, 0}, 0);
        ledger.moveStaffFees(InwardChargeType.Laboratory, 60, new double[]{30, 3, 0}, new double[]{10, 1, 0}, 0);
        ledger.moveStaffFees(InwardChargeType.SyringePump, 200, new double[]{200, 0, 0}, new double[]{200, 0, 0}, 0);
        List<Line> lines = build(ledger, journal(5360, 6, 0, 0, 0));
        assertEquals(4922, find(lines, "Professional Fees").getNet(), 0.001);
        assertEquals(311, find(lines, "Technician Fees").getNet(), 0.001);
        assertEquals(33, find(lines, "Laboratory").getNet(), 0.001);
        assertEquals(100, find(lines, "ProfessionalCharge (Hospital Fee)").getNet(), 0.001);
        assertNull(find(lines, "SyringePump"));
        assertNull(find(lines, "Charges With No Category"));
    }

    @Test
    void finalBillDiscountOnAFeeFollowsTheFee() {
        InwardIncomeLedger ledger = new InwardIncomeLedger();
        ledger.addCharge(InwardChargeType.ProfessionalCharge, 5000, 0, 500);
        ledger.moveStaffFees(InwardChargeType.ProfessionalCharge, 5000, new double[]{5000, 0, 0}, new double[3], 500);
        ledger.addCharge(InwardChargeType.TechnicianAndParamedicalCharge, 100, 0, 10);
        ledger.moveStaffFees(InwardChargeType.TechnicianAndParamedicalCharge, 100,
                new double[]{100, 0, 0}, new double[]{100, 0, 0}, 10);
        List<Line> lines = build(ledger, journal(5100, 0, 510, 0, 0));
        assertEquals(500, find(lines, "Professional Fees").getDiscount(), 0.001);
        assertEquals(4500, find(lines, "Professional Fees").getNet(), 0.001);
        assertEquals(90, find(lines, "Technician Fees").getNet(), 0.001);
        assertNull(find(lines, "ProfessionalCharge (Hospital Fee)"));
        assertEquals(0, find(lines, "Total Inward Services").getNet(), 0.001);
    }

    @Test
    void finalBillDiscountOnAServiceStaysThereAsFarAsItCan() {
        InwardIncomeLedger ledger = new InwardIncomeLedger();
        ledger.addCharge(InwardChargeType.Laboratory, 100, 0, 30);
        ledger.moveStaffFees(InwardChargeType.Laboratory, 100, new double[]{40, 0, 0}, new double[3], 30);
        ledger.addCharge(InwardChargeType.SyringePump, 200, 0, 20);
        ledger.moveStaffFees(InwardChargeType.SyringePump, 200, new double[]{200, 0, 0}, new double[]{200, 0, 0}, 20);
        List<Line> lines = build(ledger, journal(300, 0, 50, 0, 0));
        assertEquals(30, find(lines, "Laboratory").getNet(), 0.001);
        assertEquals(40, find(lines, "Professional Fees").getNet(), 0.001);
        assertEquals(180, find(lines, "Technician Fees").getNet(), 0.001);
        assertNull(find(lines, "SyringePump"));
    }

    @Test
    void discountOnOneDepartmentsMedicineStaysThere() {
        InwardIncomeLedger ledger = new InwardIncomeLedger();
        Map<MedicineSource, Double> etuDiscount = Collections.singletonMap(MedicineSource.ETU, 50.0);
        ledger.addMedicine(1000, 450, 0, etuDiscount, issued(100, 0, 900), NO_SERVICES, false);
        List<Line> lines = build(ledger, journal(1000, 450, 50, 0, 0));
        assertEquals(50, find(lines, "ETU Medicine").getDiscount(), 0.001);
        assertEquals(0, find(lines, "Pharmacy Medicine").getDiscount(), 0.001);
        assertNull(find(lines, "Medicine Not Issued"));
        assertNull(find(lines, "Charges With No Category"));
    }

    @Test
    void medicineThePackageDoesNotCoverIsNotRepriced() {
        InwardIncomeLedger ledger = new InwardIncomeLedger();
        ledger.addMedicine(1200, 500, 0, NO_DISCOUNTS, issued(0, 0, 1000), NO_SERVICES, false);
        List<Line> lines = build(ledger, journal(1200, 500, 0, 0, 0));
        assertEquals(1000, find(lines, "Pharmacy Medicine").getAmount(), 0.001);
        assertEquals(200, find(lines, "Medicine Not Issued").getAmount(), 0.001);
    }

    @Test
    void aReturnInAnotherDepartmentDoesNotInflateTheDiscount() {
        InwardIncomeLedger ledger = new InwardIncomeLedger();
        Map<MedicineSource, double[]> issued = new EnumMap<>(MedicineSource.class);
        issued.put(MedicineSource.PHARMACY, new double[]{1000, 0});
        issued.put(MedicineSource.THEATRE, new double[]{-990, 0});
        ledger.addMedicine(10, 0, 5, NO_DISCOUNTS, issued, NO_SERVICES, false);
        List<Line> lines = build(ledger, journal(10, 0, 5, 0, 0));
        assertEquals(5, find(lines, "Pharmacy Medicine").getDiscount(), 0.001);
        assertEquals(0, find(lines, "Theatre Medicine").getDiscount(), 0.001);
        assertEquals(5, find(lines, "Total Medicine").getNet(), 0.001);
    }

    @Test
    void aDepartmentDiscountIsCountedOnce() {
        Map<InwardChargeType, Double> discounts = new EnumMap<>(InwardChargeType.class);
        discounts.put(InwardChargeType.Etu_Medicine, 50.0);
        discounts.put(InwardChargeType.Laboratory, 5.0);
        Map<MedicineSource, Double> departments = InwardIncomeLedger.takeDepartmentDiscounts(discounts);
        assertEquals(Collections.singletonMap(MedicineSource.ETU, 50.0), departments);
        assertEquals(Collections.singletonMap(InwardChargeType.Laboratory, 5.0), discounts);

        InwardIncomeLedger ledger = new InwardIncomeLedger();
        ledger.addCharge(InwardChargeType.Etu_Medicine, 200, 0, discounts.getOrDefault(InwardChargeType.Etu_Medicine, 0.0));
        ledger.addMedicine(100, 0, 0, departments, issued(100, 0, 0), NO_SERVICES, false);
        List<Line> lines = build(ledger, journal(300, 0, 50, 0, 0));
        assertEquals(50, find(lines, "ETU Medicine").getDiscount(), 0.001);
        assertEquals(0, find(lines, "Etu_Medicine").getDiscount(), 0.001);
        assertNull(find(lines, "Charges With No Category"));
    }

    @Test
    void aPackagePriceEqualToTheActualValueStillDropsTheServiceDiscount() {
        InwardIncomeLedger ledger = new InwardIncomeLedger();
        Map<String, double[]> services = Collections.singletonMap("Medicine Charges", new double[]{100, 0, 10});
        ledger.addMedicine(200, 0, 0, NO_DISCOUNTS, issued(100, 0, 0), services, true);
        List<Line> lines = build(ledger, journal(200, 0, 0, 0, 0));
        assertEquals(0, find(lines, "ETU Medicine").getDiscount(), 0.001);
        assertEquals(0, find(lines, "Medicine Charges").getDiscount(), 0.001);
    }

    @Test
    void sharedDiscountsAreWholeCentsThatAddUp() {
        InwardIncomeLedger ledger = new InwardIncomeLedger();
        ledger.addMedicine(300, 90, 0.01, NO_DISCOUNTS, issued(100, 100, 100), NO_SERVICES, false);
        List<Line> lines = build(ledger, journal(300, 90, 0.01, 0, 0));
        double shown = 0;
        for (String label : Arrays.asList("ETU Medicine", "Theatre Medicine", "Pharmacy Medicine")) {
            double net = find(lines, label).getNet();
            assertEquals(Math.round(net * 100) / 100.0, net, 0.000001);
            shown += net;
        }
        assertEquals(389.99, shown, 0.000001);
        assertNull(find(lines, "Medicine Not Issued"));

        assertEquals(10, Arrays.stream(InwardIncomeLedger.shareInCents(10, new double[]{1, 1, 1})).sum(), 0.000001);
    }

    @Test
    void aDoctorsFeeInAMedicineServiceIsAProfessionalFee() {
        InwardIncomeLedger ledger = new InwardIncomeLedger();
        double[] taken = ledger.takeStaffFees(InwardChargeType.Medicine, 200, new double[]{40, 0, 0}, new double[3], 0);
        Map<String, double[]> services = InwardIncomeLedger.withoutStaffFees(
                Collections.singletonMap("Medicine Charges", new double[]{100, 0, 0}),
                Collections.singletonMap("Medicine Charges", new double[]{40, 0, 0}));
        ledger.addMedicine(200 - taken[0], 0, 0, NO_DISCOUNTS, issued(100, 0, 0), services, false);
        List<Line> lines = build(ledger, journal(200, 0, 0, 0, 0));
        assertEquals(40, find(lines, "Professional Fees").getNet(), 0.001);
        assertEquals(60, find(lines, "Medicine Charges").getNet(), 0.001);
        assertEquals(100, find(lines, "Total Medicine").getNet(), 0.001);
        assertNull(find(lines, "Medicine Not Issued"));
        assertNull(find(lines, "Charges With No Category"));
    }

    @Test
    void sharingNeverTurnsTheSign() {
        double[][] weightSets = {{1, 1, 1, 1, 1, 1}, {100, 1, 1}, {0, 5, 0}, {3, 3, 1, 0.01}};
        for (double value : new double[]{0.03, 0.01, 0.006, 10, 99.99, -0.03, -7.77}) {
            for (double[] weights : weightSets) {
                double[] shares = InwardIncomeLedger.shareInCents(value, weights);
                for (int i = 0; i < shares.length; i++) {
                    assertTrue(shares[i] * value >= 0, value + " gave " + Arrays.toString(shares));
                    assertTrue(weights[i] > 0 || shares[i] == 0);
                }
                assertEquals(value, Arrays.stream(shares).sum(), 0.0000001);
            }
        }
    }

    @Test
    void unexplainedAmountsAndTheAdjustmentAreShown() {
        InwardIncomeLedger ledger = new InwardIncomeLedger();
        ledger.addCharge(InwardChargeType.Laboratory, 1000, 0, 0);
        List<Line> lines = build(ledger, journal(1000, 25, 0, 0, -10));
        assertEquals(25, find(lines, "Charges With No Category").getServiceCharge(), 0.001);
        assertEquals(-10, find(lines, "Final Bill Adjustment").getNet(), 0.001);
        assertEquals(1015, find(lines, "Net Total").getNet(), 0.001);
    }
}
