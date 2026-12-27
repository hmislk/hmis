package com.divudi.bean.lab;

import static org.junit.jupiter.api.Assertions.assertEquals;

import com.divudi.core.entity.lab.InvestigationItem;
import com.divudi.core.entity.lab.TestFlag;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import org.junit.jupiter.api.Test;

/**
 * The list of flag messages on the report pages (#27385).
 */
class TestFlagControllerMessagesTest {

    private static TestFlag flag(String low, String normal, String high) {
        TestFlag f = new TestFlag();
        f.setLowMessage(low);
        f.setNormalMessage(normal);
        f.setHighMessage(high);
        return f;
    }

    private static List<String> messagesOf(TestFlag... flags) {
        return new TestFlagController() {
            @Override
            public List<TestFlag> getIxItemFlags(InvestigationItem ix) {
                return Arrays.asList(flags);
            }
        }.getIxItemFlagsString(new InvestigationItem());
    }

    @Test
    void leavesOutAMessageThatIsNotSet() {
        assertEquals(Arrays.asList("High", "Low"), messagesOf(flag("Low", null, "High")));
    }

    @Test
    void givesAnEmptyListWhenNoMessageIsSet() {
        assertEquals(Collections.emptyList(), messagesOf(flag(null, null, null)));
    }

    @Test
    void sortsTheMessagesAndGivesEachOneTime() {
        assertEquals(Arrays.asList("", "High", "Low", "Normal"),
                messagesOf(flag("Low", "Normal", "High"), flag("Low", "", "High")));
    }
}
