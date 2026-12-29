package com.divudi.core.data.dto;

import java.math.BigDecimal;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

/**
 * Checks the Transaction Value column of the Stock Transfer report (Bill view).
 *
 * @author H.K. Damith Deshan | hkddrajapaksha@gmail.com
 */
class StockTransferBillRowDTOTest {

    private StockTransferBillRowDTO row(String cost, Double netTotal) {
        return new StockTransferBillRowDTO(1L, "BILL", null, null, null, null, 2L, "To",
                cost == null ? null : new BigDecimal(cost), null, null, netTotal);
    }

    @Test
    void transactionValueTakesTheSignOfTheNetTotal() {
        assertEquals(new BigDecimal("-100.00"), row("100.00", -120.0).getTransactionValue());
        assertEquals(new BigDecimal("100.00"), row("-100.00", 120.0).getTransactionValue());
        assertEquals(new BigDecimal("100.00"), row("100.00", 120.0).getTransactionValue());
        assertEquals(new BigDecimal("-100.00"), row("-100.00", -120.0).getTransactionValue());
    }

    @Test
    void costValueIsKeptWhenNetTotalIsZeroOrMissing() {
        assertEquals(new BigDecimal("100.00"), row("100.00", 0.0).getTransactionValue());
        assertEquals(new BigDecimal("100.00"), row("100.00", null).getTransactionValue());
    }

    @Test
    void missingCostValueStaysBlank() {
        assertNull(row(null, -120.0).getTransactionValue());
    }
}
