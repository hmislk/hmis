package com.divudi.bean.common;

import com.divudi.core.data.FeeType;
import com.divudi.core.entity.BillFee;
import com.divudi.core.entity.Fee;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

public class PackageFeeBreakdownTest {

    private static BillFee fee(FeeType type, double value) {
        Fee f = new Fee();
        f.setFeeType(type);
        BillFee bf = new BillFee();
        bf.setFee(f);
        bf.setFeeValue(value);
        bf.setFeeGrossValue(value + 7.0); // gross must not be used
        return bf;
    }

    @Test
    public void noChemicalOrAdditionalGivesOldValues() {
        List<BillFee> fees = new ArrayList<>();
        fees.add(fee(FeeType.OwnInstitution, 100.0));
        fees.add(fee(FeeType.OtherInstitution, 15.0));
        fees.add(fee(FeeType.Staff, 40.0));
        fees.add(fee(FeeType.CollectingCentre, 10.0));
        BillPackageController.PackageFeeBreakdown r = BillPackageController.calculatePackageFeeBreakdown(fees);
        assertEquals(115.0, r.hospitalFee, 0.001);
        assertEquals(40.0, r.staffFee, 0.001);
        assertEquals(10.0, r.collectingCentreFee, 0.001);
        assertEquals(0.0, r.reagentFee, 0.001);
        assertEquals(0.0, r.otherFee, 0.001);
    }

    @Test
    public void chemicalAndAdditionalAreInsideHospitalFee() {
        List<BillFee> fees = new ArrayList<>();
        fees.add(fee(FeeType.OwnInstitution, 100.0));
        fees.add(fee(FeeType.Chemical, 30.0));
        fees.add(fee(FeeType.Additional, 20.0));
        fees.add(fee(FeeType.Staff, 40.0));
        BillPackageController.PackageFeeBreakdown r = BillPackageController.calculatePackageFeeBreakdown(fees);
        assertEquals(150.0, r.hospitalFee, 0.001);
        assertEquals(30.0, r.reagentFee, 0.001);
        assertEquals(20.0, r.otherFee, 0.001);
        assertEquals(40.0, r.staffFee, 0.001);
        assertEquals(100.0, r.hospitalFee - r.reagentFee - r.otherFee, 0.001);
    }

    @Test
    public void doctorCollectedFeeIsLeftOut() {
        BillFee f = fee(FeeType.Chemical, 50.0);
        f.setCollectedByDoctorAtBilling(true);
        List<BillFee> fees = new ArrayList<>();
        fees.add(f);
        BillPackageController.PackageFeeBreakdown r = BillPackageController.calculatePackageFeeBreakdown(fees);
        assertEquals(0.0, r.hospitalFee, 0.001);
        assertEquals(0.0, r.reagentFee, 0.001);
    }
}
