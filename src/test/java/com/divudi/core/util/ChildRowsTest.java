package com.divudi.core.util;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class ChildRowsTest {

    /** "7:a" has id 7; "new" has no id. */
    private static Long id(String child) {
        int colon = child.indexOf(':');
        return colon < 0 ? null : Long.valueOf(child.substring(0, colon));
    }

    @Test
    void savedRowsThatThePageDoesNotHoldAreKept() {
        List<String> kept = ChildRows.keepSaved(Arrays.asList("1:page", "new"),
                Arrays.asList("1:saved", "2:removedLine"), ChildRowsTest::id);
        assertEquals(Arrays.asList("1:page", "new", "2:removedLine"), kept);
    }

    @Test
    void aNewRowIsNotAddedTwice() {
        String created = "new";
        assertEquals(Collections.singletonList(created), ChildRows.keepSaved(
                Collections.singletonList(created), Collections.singletonList(created), ChildRowsTest::id));
    }

    @Test
    void emptyListsAreAccepted() {
        assertEquals(Collections.emptyList(), ChildRows.keepSaved(null, null, ChildRowsTest::id));
    }
}
