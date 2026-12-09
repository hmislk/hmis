package com.divudi.bean.common;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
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
        assertTrue(jpql.contains("coalesce(cb.createdAt, refCb.createdAt)"));
        assertTrue(jpql.contains("coalesce(cbp.name, refCbp.name)"));
        assertFalse(jpql.contains(":billNo"));

        String filtered = SearchController.buildTransferRequestListDtoJpql(true);
        assertTrue(filtered.contains(":billNo"));
    }
}
