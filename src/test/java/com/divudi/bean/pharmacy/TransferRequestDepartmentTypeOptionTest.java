package com.divudi.bean.pharmacy;

import com.divudi.bean.common.ConfigOptionApplicationController;
import com.divudi.core.data.DepartmentType;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

public class TransferRequestDepartmentTypeOptionTest {

    private static final String SUFFIX = " Items In Pharmacy Transactions for Test Department";

    /** Holds option rows in memory and records the rows a read would create. */
    private static class Options extends ConfigOptionApplicationController {

        private final Map<String, Boolean> rows = new HashMap<>();
        private final List<String> created = new ArrayList<>();

        @Override
        public Boolean getBooleanValueByKey(String key, boolean defaultValue) {
            if (!rows.containsKey(key)) {
                rows.put(key, defaultValue);
                created.add(key);
            }
            return rows.get(key);
        }

        @Override
        public boolean getBooleanValueByKeyReadOnly(String key, boolean defaultValue) {
            return rows.getOrDefault(key, defaultValue);
        }
    }

    private static boolean allowed(DepartmentType type, Options options) {
        return TransferRequestController.isDepartmentTypeAllowedByOptions(type, "Test Department", options);
    }

    @Test
    public void keyNamesMatchTheExistingKeys() {
        Map<DepartmentType, String> expected = new HashMap<>();
        expected.put(DepartmentType.Pharmacy, "Pharmacy");
        expected.put(DepartmentType.Lab, "Lab");
        expected.put(DepartmentType.Store, "Store");
        expected.put(DepartmentType.Etu, "Etu");
        expected.put(DepartmentType.Theatre, "Theatre");
        for (DepartmentType type : DepartmentType.values()) {
            assertEquals(expected.get(type), type.getPharmacyTransactionKeyName(), type.name());
        }
    }

    @Test
    public void shortAndLabelRowsAreBothHonoured() {
        assertCombinations(DepartmentType.Lab, "Lab", "Hospital Lab");
        assertCombinations(DepartmentType.Etu, "Etu", "Emergency Treatment Unit (ETU)");
    }

    private static void assertCombinations(DepartmentType type, String shortName, String label) {
        for (boolean shortValue : new boolean[]{false, true}) {
            for (boolean labelValue : new boolean[]{false, true}) {
                Options options = new Options();
                options.rows.put("Allow " + shortName + SUFFIX, shortValue);
                options.rows.put("Allow " + label + SUFFIX, labelValue);
                assertEquals(shortValue || labelValue, allowed(type, options),
                        type + " short=" + shortValue + " label=" + labelValue);
            }
        }
    }

    @Test
    public void missingLabAndEtuRowsAreNotAllowedAndNotCreated() {
        Options options = new Options();
        assertFalse(allowed(DepartmentType.Lab, options));
        assertFalse(allowed(DepartmentType.Etu, options));
        assertTrue(options.created.isEmpty());
    }

    @Test
    public void defaultsOfTheOtherPharmacyTransactionTypesAreUnchanged() {
        assertTrue(allowed(DepartmentType.Pharmacy, new Options()));
        assertTrue(allowed(DepartmentType.Store, new Options()));
        assertFalse(allowed(DepartmentType.Theatre, new Options()));
    }
}
