package com.divudi.bean.lab;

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
 * The two result pages of Lab Analytics name only members that exist
 * (#27299, #27300).
 */
public class LabResultPagesElTest {

    private static final String SINGLE = "reportLab/test_results_single.xhtml";
    private static final String ALL = "lab/clinical_result_values.xhtml";

    @Test
    void singleTestPageNamesOnlyMembersOfItsControllers() throws Exception {
        assertMembersExist(SINGLE, "patientInvestigationController", PatientInvestigationController.class);
        assertMembersExist(SINGLE, "investigationItemController", InvestigationItemController.class);
    }

    @Test
    void testResultsPageNamesOnlyMembersOfItsController() throws Exception {
        assertMembersExist(ALL, "patientInvestigationController", PatientInvestigationController.class);
    }

    @Test
    void pagesShowTheAgeAndTheTextOfAResultWithoutNumber() throws Exception {
        for (String file : new String[]{SINGLE, ALL}) {
            String page = read(file);
            assertFalse(page.contains("person.age"), file);
            assertTrue(page.contains("patientInvestigationController.ageOfResult(v)"), file);
            assertTrue(page.contains("#{v.displayValue}"), file);
            assertFalse(page.contains("#{v.value}"), file);
            assertFalse(page.contains("escape=\"false\""), file);
        }
    }

    @Test
    void anInvestigationWithoutIdIsShownAsNothingSelected() {
        InvestigationController.InvestigationConverter converter = new InvestigationController.InvestigationConverter();
        com.divudi.core.entity.lab.Investigation ix = new com.divudi.core.entity.lab.Investigation();
        assertNull(converter.getAsString(null, null, ix));
        assertNull(converter.getAsObject(null, null, ""));
        ix.setId(5L);
        assertEquals("5", converter.getAsString(null, null, ix));
    }

    private static String read(String file) throws Exception {
        return new String(Files.readAllBytes(Paths.get("src/main/webapp/" + file)), StandardCharsets.UTF_8)
                .replaceAll("(?s)<!--.*?-->", "");
    }

    private static void assertMembersExist(String file, String bean, Class<?> type) throws Exception {
        Set<String> names = Arrays.stream(type.getMethods()).map(m -> m.getName()).collect(Collectors.toSet());
        Set<String> missing = new TreeSet<>();
        Matcher m = Pattern.compile("\\b" + bean + "\\.(\\w+)").matcher(read(file));
        int found = 0;
        while (m.find()) {
            found++;
            String member = m.group(1);
            String suffix = Character.toUpperCase(member.charAt(0)) + member.substring(1);
            if (!names.contains(member) && !names.contains("get" + suffix) && !names.contains("is" + suffix)) {
                missing.add(m.group());
            }
        }
        assertTrue(found > 0, file);
        assertEquals("[]", missing.toString(), file);
    }
}
