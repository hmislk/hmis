package com.divudi.bean.common;

import com.divudi.core.data.dto.PharmacyTransferRequestListDTO;
import java.util.Date;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Verifies that SearchController's issuing-department request list JPQL
 * treats a request as cancelled when either the approved request or its
 * paired pre-bill is cancelled (#26726).
 */
class SearchControllerTransferRequestListJpqlTest {

    @Test
    void jpqlChecksCancellationOnBothApprovedAndReferenceBill() {
        String jpql = SearchController.buildTransferRequestListDtoJpql(false);
        assertTrue(jpql.contains("left join b.referenceBill ref"));
        assertTrue(jpql.contains("left join ref.cancelledBill refCb"));
        assertTrue(jpql.contains("b.cancelled = true or ref.cancelled = true"));
        // CASE, or COALESCE of timestamps, as a constructor argument fails at
        // run time with "argument type mismatch", so both values are selected.
        String constructorArguments = jpql.substring(0, jpql.indexOf(" from Bill b"));
        assertFalse(constructorArguments.contains("case "));
        assertTrue(constructorArguments.contains("b.cancelled,  ref.cancelled, "));
        assertTrue(constructorArguments.contains("cb.createdAt,  refCb.createdAt, "));
        assertFalse(constructorArguments.contains("coalesce(cb.createdAt"));
        assertTrue(jpql.contains("coalesce(cbp.name, refCbp.name)"));
        assertFalse(jpql.contains(":billNo"));

        String filtered = SearchController.buildTransferRequestListDtoJpql(true);
        assertTrue(filtered.contains(":billNo"));
    }

    @Test
    void rowIsCancelledWhenEitherBillIsCancelled() {
        assertTrue(row(true, false).getCancelled());
        assertTrue(row(false, true).getCancelled());
        assertTrue(row(true, null).getCancelled());
        assertFalse(row(false, false).getCancelled());
        // No paired bill: the left join gives null.
        assertFalse(row(false, null).getCancelled());
        assertFalse(row(null, null).getCancelled());
    }

    @Test
    void ownCancellationTimeWinsOverPairedBillTime() {
        Date own = new Date(1000L);
        Date paired = new Date(2000L);
        assertEquals(own, row(true, true, own, paired).getCancelledAt());
        assertEquals(paired, row(false, true, null, paired).getCancelledAt());
        assertNull(row(false, false, null, null).getCancelledAt());
    }

    private static PharmacyTransferRequestListDTO row(Boolean cancelled, Boolean referenceCancelled) {
        return row(cancelled, referenceCancelled, null, null);
    }

    private static PharmacyTransferRequestListDTO row(Boolean cancelled, Boolean referenceCancelled,
            Date cancelledAt, Date referenceCancelledAt) {
        return new PharmacyTransferRequestListDTO(1L, "REQ-1", new Date(), "Department", "User",
                false, false, cancelled, referenceCancelled, cancelledAt, referenceCancelledAt, null);
    }
}
