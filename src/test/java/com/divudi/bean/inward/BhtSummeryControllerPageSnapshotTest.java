package com.divudi.bean.inward;

import com.divudi.bean.RecordingFacesContext;
import com.divudi.core.data.dataStructure.ChargeItemTotal;
import com.divudi.core.entity.PatientEncounter;
import com.divudi.core.entity.PatientItem;
import com.divudi.core.entity.inward.PatientRoom;
import com.divudi.core.data.dataStructure.DepartmentBillItems;
import com.divudi.core.data.dataStructure.CreditCompanyAllocation;
import com.divudi.core.entity.Bill;
import com.divudi.core.entity.BillFee;
import com.divudi.core.entity.BilledBill;
import com.divudi.bean.inward.BhtSummeryController.DoctorFeeGroup;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** A page renders from one snapshot taken at the end of preRenderView (#27191). */
class BhtSummeryControllerPageSnapshotTest {

    private final RecordingFacesContext faces = new RecordingFacesContext();

    @BeforeEach
    void install() {
        faces.install();
    }

    @AfterEach
    void uninstall() {
        faces.uninstall();
    }

    /** A bean whose tables are plain fields, so a test can switch them like another tab does. */
    private static class FieldController extends BhtSummeryController {

        PatientEncounter admission;
        List<PatientRoom> rooms = new ArrayList<>();
        double total;
        List<CreditCompanyAllocation> allocations = new ArrayList<>();
        List<Bill> issues = new ArrayList<>();
        List<Bill> storeIssueRows = new ArrayList<>();
        List<Bill> medicine = new ArrayList<>();
        List<BillFee> fees = new ArrayList<>();
        Bill temp = new BilledBill();
        double paidPatient;

        @Override
        public List<CreditCompanyAllocation> getCreditCompanyAllocations() {
            return allocations;
        }

        @Override
        public Bill getTempBill() {
            return temp;
        }

        @Override
        public List<Bill> getPharmacyIssues() {
            return issues;
        }

        @Override
        public List<Bill> getStoreIssues() {
            return storeIssueRows;
        }

        @Override
        public List<Bill> getEtuMedicineIssues() {
            return medicine;
        }

        @Override
        public List<Bill> getPharmacyMedicineIssues() {
            return medicine;
        }

        @Override
        public List<Bill> getInwardMedicineIssues() {
            return medicine;
        }

        @Override
        public List<Bill> getTheatreMedicineIssues() {
            return medicine;
        }

        @Override
        public List<Bill> getStoreMedicineIssues() {
            return medicine;
        }

        @Override
        public List<Bill> getInventryMedicineIssues() {
            return medicine;
        }

        @Override
        public List<Bill> getAdditionalChargeBill() {
            return medicine;
        }

        @Override
        public List<Bill> getPaymentBill() {
            return medicine;
        }

        @Override
        public List<Bill> getPostFinalPaymentBill() {
            return medicine;
        }

        @Override
        public List<BillFee> getAllStaffFees() {
            return fees;
        }

        @Override
        public List<BillFee> getDoctorAndNurseFee() {
            return fees;
        }

        @Override
        public List<DoctorFeeGroup> getGroupedProfessionalFees() {
            return new ArrayList<>();
        }

        @Override
        public double getPaidByPatient() {
            return paidPatient;
        }

        @Override
        public double getPaidByCompany() {
            return 0;
        }

        @Override
        public double getAdjustedTotal() {
            return 0;
        }

        @Override
        public double getCreditDueToAllocate() {
            return 0;
        }

        @Override
        public double getUnattributedProfessionalChargeTotal() {
            return 0;
        }

        @Override
        public String getDuration() {
            return "1 day";
        }

        @Override
        public PatientEncounter getPatientEncounter() {
            return admission;
        }

        @Override
        public Long getPageEncounterId() {
            return admission == null ? null : admission.getId();
        }

        @Override
        public List<PatientRoom> getPatientRooms() {
            return rooms;
        }

        @Override
        public List<PatientRoom> getWardPatientRooms() {
            return new ArrayList<>(rooms);
        }

        @Override
        public List<PatientRoom> getTheatrePatientRooms() {
            return new ArrayList<>();
        }

        @Override
        public List<PatientItem> getPatientItems() {
            return new ArrayList<>();
        }

        @Override
        public List<ChargeItemTotal> getChargeItemTotals() {
            return new ArrayList<>();
        }

        @Override
        public List<ChargeItemTotal> getDisplayOrderedChargeItemTotals() {
            return new ArrayList<>();
        }

        @Override
        public List<DepartmentBillItems> getDepartmentBillItems() {
            return new ArrayList<>();
        }

        @Override
        public double getGrossTotal() {
            return total;
        }

        @Override
        public double getMarginTotal() {
            return 0;
        }

        @Override
        public double getItemDiscountTotal() {
            return 0;
        }

        @Override
        public double getChargeTypeDiscountTotal() {
            return 0;
        }

        @Override
        public double getBillLevelDiscount() {
            return 0;
        }

        @Override
        public double getDiscount() {
            return 0;
        }

        @Override
        public double getVatTotal() {
            return 0;
        }

        @Override
        public double getGrantTotal() {
            return total;
        }

        @Override
        public double getPaid() {
            return 0;
        }

        @Override
        public double getDue() {
            return total;
        }
    }

    private static PatientEncounter encounter(Long id) {
        PatientEncounter pe = new PatientEncounter();
        pe.setId(id);
        return pe;
    }

    private static FieldController admission(Long id, double total, PatientRoom... rows) {
        FieldController c = new FieldController();
        c.admission = encounter(id);
        c.total = total;
        for (PatientRoom r : rows) {
            c.rooms.add(r);
        }
        return c;
    }

    @Test
    void laterChangeOfTheBeanDoesNotChangeTheSnapshot() {
        PatientRoom roomOfSeven = new PatientRoom();
        FieldController c = admission(7L, 100, roomOfSeven);
        faces.requestParameters.put("admissionId", "7");
        c.takePageSnapshot();
        BhtSummeryController.PageView view = c.getView();

        // another tab of the same login switches the bean to admission 8
        c.admission = encounter(8L);
        c.rooms = new ArrayList<>();
        c.rooms.add(new PatientRoom());
        c.rooms.add(new PatientRoom());
        c.total = 999;

        assertSame(view, c.getView(), "the same snapshot for the whole request");
        assertEquals(7L, view.getPatientEncounter().getId());
        assertEquals(7L, c.getRenderedPageEncounterId());
        assertEquals(1, view.getPatientRooms().size());
        assertSame(roomOfSeven, view.getPatientRooms().get(0));
        assertEquals(1, view.getWardPatientRooms().size());
        assertEquals(100, view.getGrantTotal(), 0.0001);
        assertEquals(100, view.getDue(), 0.0001);
        assertFalse(view.isBlocked());
    }

    @Test
    void snapshotListsAreCopiesNotTheBeansLists() {
        FieldController c = admission(7L, 1, new PatientRoom());
        c.takePageSnapshot();
        List<PatientRoom> inView = c.getView().getPatientRooms();
        c.rooms.add(new PatientRoom());
        assertEquals(1, inView.size());
    }

    @Test
    void blockedIsDecidedOnceAndReadFromTheRequest() {
        FieldController c = admission(8L, 50, new PatientRoom());
        faces.requestParameters.put("admissionId", "7");
        c.takePageSnapshot();
        BhtSummeryController.PageView view = c.getView();
        assertTrue(view.isBlocked());
        assertEquals(null, view.getPatientEncounter());
        assertTrue(view.getPatientRooms().isEmpty());
        assertEquals(0, view.getGrantTotal(), 0.0001);

        // the bean now holds the requested admission: the decision of this request does not change
        c.admission = encounter(7L);
        assertTrue(c.getView().isBlocked());
        assertTrue(c.getView().getPatientRooms().isEmpty());
    }

    @Test
    void roomRowsOfThePageComeFromTheSnapshot() {
        PatientRoom mine = new PatientRoom();
        FieldController c = admission(7L, 1, mine);
        faces.requestParameters.put("admissionId", "7");
        c.takePageSnapshot();
        c.rooms = new ArrayList<>();
        assertEquals(1, c.getView().getPatientRooms().size());
        assertSame(mine, c.getView().getPatientRooms().get(0));
    }

    @Test
    void postReadsTheLiveBeanAndTakesNoSnapshot() {
        FieldController c = admission(7L, 5);
        faces.postback = true;
        c.takePageSnapshot();
        c.admission = encounter(9L);
        assertEquals(9L, c.getView().getPatientEncounter().getId());
        assertEquals(9L, c.getRenderedPageEncounterId());
    }

    @Test
    void pageListsAreCopiesAndKeepTheirRowsAfterABeanSwitch() {
        FieldController c = admission(7L, 1);
        Bill issueOfSeven = new BilledBill();
        c.issues.add(issueOfSeven);
        c.storeIssueRows.add(new BilledBill());
        c.medicine.add(new BilledBill());
        c.fees.add(new BillFee());
        c.allocations.add(new CreditCompanyAllocation(0.0, false));
        c.paidPatient = 40;
        Bill tempOfSeven = c.temp;
        faces.requestParameters.put("admissionId", "7");
        c.takePageSnapshot();
        BhtSummeryController.PageView view = c.getView();

        // another tab switches the bean to admission 8
        c.admission = encounter(8L);
        c.issues = new ArrayList<>();
        c.storeIssueRows = new ArrayList<>();
        c.medicine = new ArrayList<>();
        c.fees = new ArrayList<>();
        c.allocations = new ArrayList<>();
        c.temp = new BilledBill();
        c.paidPatient = 99;

        assertEquals(1, view.getPharmacyIssues().size());
        assertSame(issueOfSeven, view.getPharmacyIssues().get(0));
        assertEquals(1, view.getStoreIssues().size());
        assertEquals(1, view.getEtuMedicineIssues().size());
        assertEquals(1, view.getPharmacyMedicineIssues().size());
        assertEquals(1, view.getInwardMedicineIssues().size());
        assertEquals(1, view.getTheatreMedicineIssues().size());
        assertEquals(1, view.getStoreMedicineIssues().size());
        assertEquals(1, view.getInventryMedicineIssues().size());
        assertEquals(1, view.getAdditionalChargeBill().size());
        assertEquals(1, view.getPaymentBill().size());
        assertEquals(1, view.getPostFinalPaymentBill().size());
        assertEquals(1, view.getAllStaffFees().size());
        assertEquals(1, view.getDoctorAndNurseFee().size());
        assertEquals(1, view.getCreditCompanyAllocations().size());
        assertSame(tempOfSeven, view.getTempBill());
        assertEquals(40, view.getPaidByPatient(), 0.0001);
    }

    @Test
    void pageListsAreShallowCopiesOfTheBeansLists() {
        FieldController c = admission(7L, 1);
        c.issues.add(new BilledBill());
        c.allocations.add(new CreditCompanyAllocation(0.0, false));
        c.takePageSnapshot();
        c.issues.add(new BilledBill());
        c.allocations.add(new CreditCompanyAllocation(0.0, false));
        assertEquals(1, c.getView().getPharmacyIssues().size());
        assertEquals(1, c.getView().getCreditCompanyAllocations().size());
    }

    @Test
    void aPageCapturesOnlyItsOwnGroupAndTheRestReadsTheLiveBean() {
        FieldController c = admission(7L, 1);
        c.issues.add(new BilledBill());
        c.paidPatient = 5;
        c.takePageSnapshot("estimate");
        c.issues.add(new BilledBill());
        c.paidPatient = 6;
        assertEquals(1, c.getView().getPharmacyIssues().size());
        // the final group was not taken on an estimate page: live read
        assertEquals(6, c.getView().getPaidByPatient(), 0.0001);
    }

    @Test
    void blockedSnapshotHoldsNoPageLists() {
        FieldController c = admission(8L, 1);
        c.issues.add(new BilledBill());
        c.allocations.add(new CreditCompanyAllocation(0.0, false));
        c.paidPatient = 7;
        faces.requestParameters.put("admissionId", "7");
        c.takePageSnapshot("final");
        assertTrue(c.getView().isBlocked());
        assertTrue(c.getView().getPharmacyIssues().isEmpty());
        assertTrue(c.getView().getCreditCompanyAllocations().isEmpty());
        assertEquals(0, c.getView().getPaidByPatient(), 0.0001);
    }

    @Test
    void postReadsTheLivePageLists() {
        FieldController c = admission(7L, 1);
        faces.postback = true;
        c.takePageSnapshot("interim");
        c.issues.add(new BilledBill());
        assertEquals(1, c.getView().getPharmacyIssues().size());
    }
}
