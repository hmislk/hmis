package com.divudi.core.data.inward;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

public class InwardChargeTypeDisplayTest {

    private static final InwardChargeType ADMISSION = InwardChargeType.AdmissionFee;
    private static final InwardChargeType ROOM = InwardChargeType.RoomCharges;
    private static final InwardChargeType MEDICINE = InwardChargeType.Medicine;
    private static final InwardChargeType LAB = InwardChargeType.Laboratory;

    private static List<InwardChargeType> order(List<InwardChargeType> rows, Map<InwardChargeType, Integer> orders) {
        return InwardChargeTypeDisplay.orderRows(rows, t -> t, orders::get);
    }

    @Test
    void rowsFollowTheConfiguredOrder() {
        Map<InwardChargeType, Integer> orders = new EnumMap<>(InwardChargeType.class);
        orders.put(ROOM, 10);
        orders.put(MEDICINE, 20);
        orders.put(ADMISSION, 30);
        assertEquals(Arrays.asList(ROOM, MEDICINE, ADMISSION),
                order(Arrays.asList(ADMISSION, MEDICINE, ROOM), orders));
    }

    @Test
    void sameOrderValueKeepsTheOriginalRowOrder() {
        Map<InwardChargeType, Integer> orders = new EnumMap<>(InwardChargeType.class);
        orders.put(ROOM, 10);
        orders.put(MEDICINE, 10);
        orders.put(ADMISSION, 10);
        List<InwardChargeType> rows = Arrays.asList(MEDICINE, ADMISSION, ROOM);
        assertEquals(rows, order(rows, orders));
    }

    @Test
    void missingOrderValuesSortLastInEnumOrder() {
        Map<InwardChargeType, Integer> orders = new EnumMap<>(InwardChargeType.class);
        orders.put(MEDICINE, 5);
        // ADMISSION, LAB and ROOM have no order value.
        List<InwardChargeType> result = order(Arrays.asList(ROOM, LAB, MEDICINE, ADMISSION), orders);
        assertEquals(Arrays.asList(MEDICINE, ADMISSION, LAB, ROOM), result);
        assertTrue(ADMISSION.ordinal() < LAB.ordinal() && LAB.ordinal() < ROOM.ordinal());
    }

    @Test
    void rowsWithNoChargeTypeSortLast() {
        Map<InwardChargeType, Integer> orders = new EnumMap<>(InwardChargeType.class);
        orders.put(ROOM, 10);
        List<InwardChargeType> result = order(Arrays.asList(null, ROOM, ADMISSION), orders);
        assertEquals(Arrays.asList(ROOM, ADMISSION, null), result);
    }

    @Test
    void inputListIsNotChangedAndNullGivesEmpty() {
        Map<InwardChargeType, Integer> orders = new EnumMap<>(InwardChargeType.class);
        orders.put(ROOM, 1);
        orders.put(ADMISSION, 2);
        List<InwardChargeType> rows = new ArrayList<>(Arrays.asList(ADMISSION, ROOM));
        order(rows, orders);
        assertEquals(Arrays.asList(ADMISSION, ROOM), rows);
        assertTrue(InwardChargeTypeDisplay.orderRows(null, t -> (InwardChargeType) t, orders::get).isEmpty());
    }

    @Test
    void labelPrecedenceIsNewThenOldThenEnum() {
        assertEquals("New", InwardChargeTypeDisplay.resolveLabel("New", "Old", "Enum"));
        assertEquals("Old", InwardChargeTypeDisplay.resolveLabel("", "Old", "Enum"));
        assertEquals("Old", InwardChargeTypeDisplay.resolveLabel("  ", "Old", "Enum"));
        assertEquals("Old", InwardChargeTypeDisplay.resolveLabel(null, "Old", "Enum"));
        assertEquals("Enum", InwardChargeTypeDisplay.resolveLabel(null, " ", "Enum"));
        assertEquals("Enum", InwardChargeTypeDisplay.resolveLabel("", null, "Enum"));
    }
}
