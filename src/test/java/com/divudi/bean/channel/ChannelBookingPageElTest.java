package com.divudi.bean.channel;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.util.Arrays;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Every member of the page controller that the two booking pages name exists (#27212).
 */
public class ChannelBookingPageElTest {

    @Test
    void byDatePageNamesOnlyMembersOfItsController() throws Exception {
        assertMembersExist("channel_booking_by_date.xhtml", "bookingControllerViewScope", BookingControllerViewScope.class);
    }

    @Test
    void byMonthPageNamesOnlyMembersOfItsController() throws Exception {
        assertMembersExist("channel_booking_by_month.xhtml", "bookingControllerViewScopeMonth", BookingControllerViewScopeMonth.class);
    }

    private static void assertMembersExist(String file, String bean, Class<?> type) throws Exception {
        String page = new String(Files.readAllBytes(Paths.get("src/main/webapp/channel/" + file)), StandardCharsets.UTF_8)
                .replaceAll("(?s)<!--.*?-->", "");
        Set<String> names = Arrays.stream(type.getMethods()).map(m -> m.getName()).collect(Collectors.toSet());
        Set<String> missing = new TreeSet<>();
        // bean.member, and any bean name that only starts like the controller of the page
        Matcher m = Pattern.compile("\\b(" + bean + "\\w*)\\.(\\w+)").matcher(page);
        int found = 0;
        while (m.find()) {
            found++;
            String member = m.group(2);
            String suffix = Character.toUpperCase(member.charAt(0)) + member.substring(1);
            if (!m.group(1).equals(bean)) {
                missing.add(m.group());
            } else if (!names.contains(member) && !names.contains("get" + suffix) && !names.contains("is" + suffix)) {
                missing.add(m.group());
            }
        }
        assertTrue(found > 0, file);
        assertEquals("[]", missing.toString(), file);
    }
}
