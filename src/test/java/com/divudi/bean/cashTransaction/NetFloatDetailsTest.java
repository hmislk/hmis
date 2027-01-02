package com.divudi.bean.cashTransaction;

import com.divudi.core.data.AtomicBillTypeTotals;
import com.divudi.core.data.BillTypeAtomic;
import com.divudi.core.data.FinancialReport;
import com.divudi.core.data.PaymentMethod;
import java.util.ArrayList;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * The float details selection reads the bill type lists of the report. The
 * report keeps its own lists.
 */
class NetFloatDetailsTest {

    @Test
    void theReportKeepsItsOwnList() {
        AtomicBillTypeTotals totals = new AtomicBillTypeTotals();
        FinancialReport report = new FinancialReport(totals);
        BillTypeAtomic in = report.getBillTypesForFloatCollected().get(0);
        BillTypeAtomic out = report.getBillTypesForFloatHandover().get(0);
        totals.addOrUpdateAtomicRecord(in, PaymentMethod.Cash, 1000);
        totals.addOrUpdateAtomicRecord(out, PaymentMethod.Cash, -300);
        double floatReceived = report.getFloatReceived();
        double total = report.getTotal();

        FinancialTransactionController controller = new FinancialTransactionController();
        controller.setFinancialReportByPayments(report);
        controller.setPaymentsFromShiftSratToNow(new ArrayList<>());
        controller.selectNetFloatDetails();
        controller.selectNetFloatDetails();

        assertEquals(floatReceived, report.getFloatReceived());
        assertEquals(total, report.getTotal());
    }
}
