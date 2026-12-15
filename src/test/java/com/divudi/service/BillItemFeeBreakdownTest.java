package com.divudi.service;

import com.divudi.core.data.FeeType;
import com.divudi.core.data.InstitutionType;
import com.divudi.core.entity.BillFee;
import com.divudi.core.entity.Fee;
import com.divudi.core.entity.Institution;
import com.divudi.core.entity.Staff;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

public class BillItemFeeBreakdownTest {

    private static BillFee fee(FeeType type, double value) {
        Fee f = new Fee();
        f.setFeeType(type);
        BillFee bf = new BillFee();
        bf.setFee(f);
        bf.setFeeValue(value);
        bf.setFeeGrossValue(value);
        return bf;
    }

    @Test
    public void chemicalAndAdditionalAreInsideHospitalFee() {
        List<BillFee> fees = new ArrayList<>();
        fees.add(fee(FeeType.OwnInstitution, 100.0));
        fees.add(fee(FeeType.Chemical, 30.0));
        fees.add(fee(FeeType.Additional, 20.0));
        BillService.BillItemFeeBreakdown r = BillService.calculateBillItemFeeBreakdown(fees);
        assertEquals(150.0, r.hospitalFee, 0.001);
        assertEquals(30.0, r.reagentFee, 0.001);
        assertEquals(20.0, r.otherFee, 0.001);
        assertEquals(0.0, r.staffFee, 0.001);
        assertEquals(0.0, r.collectingCentreFee, 0.001);
        // Lab order report share: hospital minus reagent minus other
        assertEquals(100.0, r.hospitalFee - r.reagentFee - r.otherFee, 0.001);
    }

    @Test
    public void staffAndCollectingCentreStaySeparate() {
        BillFee staff = fee(FeeType.Staff, 40.0);
        staff.setStaff(new Staff());
        BillFee cc = fee(FeeType.CollectingCentre, 10.0);
        Institution ins = new Institution();
        ins.setInstitutionType(InstitutionType.CollectingCentre);
        cc.setInstitution(ins);
        List<BillFee> fees = new ArrayList<>();
        fees.add(staff);
        fees.add(cc);
        fees.add(fee(FeeType.Chemical, 5.0));
        BillService.BillItemFeeBreakdown r = BillService.calculateBillItemFeeBreakdown(fees);
        assertEquals(40.0, r.staffFee, 0.001);
        assertEquals(10.0, r.collectingCentreFee, 0.001);
        assertEquals(5.0, r.hospitalFee, 0.001);
        assertEquals(5.0, r.reagentFee, 0.001);
    }

    @Test
    public void cancelFeesGiveSameBreakdownAsOriginal() {
        List<BillFee> fees = new ArrayList<>();
        fees.add(fee(FeeType.Additional, 20.0));
        BillService.BillItemFeeBreakdown r = BillService.calculateBillItemFeeBreakdown(fees);
        assertEquals(20.0, r.hospitalFee, 0.001);
        assertEquals(20.0, r.otherFee, 0.001);
        assertEquals(0.0, r.reagentFee, 0.001);
    }

    @Test
    public void doctorCollectedFeeIsLeftOut() {
        BillFee f = fee(FeeType.OwnInstitution, 50.0);
        f.setCollectedByDoctorAtBilling(true);
        List<BillFee> fees = new ArrayList<>();
        fees.add(f);
        assertEquals(0.0, BillService.calculateBillItemFeeBreakdown(fees).hospitalFee, 0.001);
    }
}
