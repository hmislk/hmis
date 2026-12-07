package com.divudi.service;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.Scanner;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Issue #26591: which discount rate rows are flat rate ranges. The searches and
 * the migration rollback must agree.
 */
class FlatRateRangeRowDefinitionTest {

    // A rate saved through the pharmacy discount API without a category has a bill type and no target.
    @Test
    void aRowWithABillTypeIsNotARange() {
        assertTrue(FlatRateDiscountService.FLAT_RATE_JPQL.contains(" and i.billType is null"));
        assertTrue(FlatRateDiscountService.ALL_FLAT_RATE_JPQL.contains(" and i.billType is null"));
        assertTrue(FlatRateDiscountService.NOT_A_FLAT_RATE_RANGE_JPQL.contains("i.billType is not null"));
    }

    @Test
    void rollbackRetiresOnlyRangeRowsBeforeItDropsTheTick() throws IOException {
        String sql = read("/db/migrations/v2.44.0/rollback.sql");
        int retire = sql.indexOf("SET pm.RETIRED = 1");
        int drop = sql.indexOf("DROP COLUMN FLATRATE");
        assertTrue(retire > 0 && drop > retire);
        String update = sql.substring(retire, drop);
        assertTrue(update.contains("ps.FLATRATE = 1"));
        assertTrue(update.contains("pm.PAYMENTMETHOD IS NOT NULL"));
        for (String column : new String[]{"BILLTYPE", "MEMBERSHIPSCHEME_ID", "DEPARTMENT_ID", "TOINSTITUTION_ID",
            "INSTITUTION_ID", "CREDITCOMPANY_ID", "CATEGORY_ID", "ITEM_ID"}) {
            assertTrue(update.contains("AND pm." + column + " IS NULL"), column);
        }
    }

    private static String read(String resource) throws IOException {
        try (InputStream in = FlatRateRangeRowDefinitionTest.class.getResourceAsStream(resource);
                Scanner scanner = new Scanner(in, StandardCharsets.UTF_8.name())) {
            return scanner.useDelimiter("\\A").next();
        }
    }
}
