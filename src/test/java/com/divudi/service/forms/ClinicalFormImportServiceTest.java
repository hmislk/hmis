package com.divudi.service.forms;

import com.divudi.core.data.web.ComponentPresentationType;
import com.divudi.core.entity.web.DesignComponent;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Collectors;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

public class ClinicalFormImportServiceTest {

    private static ClinicalFormImportService.FormSpec example() throws IOException {
        byte[] bytes = Files.readAllBytes(Paths.get("developer_docs/forms/examples/cf_mdt_review_form.json"));
        return ClinicalFormImportService.parse(new String(bytes, StandardCharsets.UTF_8));
    }

    @Test
    public void readsTheExampleFile() throws IOException {
        ClinicalFormImportService.FormSpec spec = example();
        assertEquals(37, spec.fields.size());
        assertEquals(6, spec.children.size());

        List<DesignComponent> fields = new ArrayList<>();
        spec.fields.forEach(f -> fields.add(f.field));
        spec.children.forEach(c -> c.fields.forEach(f -> fields.add(f.field)));
        assertEquals(122, fields.size());
        assertEquals(1, spec.children.stream().filter(c -> c.form.isRestricted()).count());

        List<String> scripts = fields.stream().map(DesignComponent::getCalculationScript)
                .filter(s -> s != null).collect(Collectors.toList());
        assertEquals(1, scripts.size());
        assertEquals("{{s1_weight}} / (({{s1_height}}/100) * ({{s1_height}}/100))", scripts.get(0));
        assertEquals("[s1_weight:WEIGHT, s1_height:HEIGHT]", fields.stream()
                .filter(f -> f.getEncounterTarget() != null)
                .map(f -> f.getCode() + ":" + f.getEncounterTarget())
                .collect(Collectors.toList()).toString());
        assertEquals(102, fields.stream().filter(f -> f.getMaxLength() != null).count());
        // longer text would not fit the short text column
        assertTrue(fields.stream()
                .filter(f -> f.getComponentPresentationType() == ComponentPresentationType.Input_text)
                .allMatch(f -> f.getMaxLength() == null || f.getMaxLength() <= 255));
    }

    @Test
    public void ignoresUnknownKeys() {
        ClinicalFormImportService.FormSpec spec = ClinicalFormImportService.parse(
                "{\"code\":\"A\",\"name\":\"A\",\"note\":1,\"fields\":[{\"code\":\"x\",\"name\":\"X\","
                + "\"type\":\"TEXT\",\"other\":true}]}");
        assertEquals(1, spec.fields.size());
    }

    @Test
    public void refusesWhatItCannotImport() {
        String[] bad = {
            "not json",
            "{\"name\":\"A\"}",
            "{\"code\":\"A\",\"name\":\"A\",\"fields\":[{\"code\":\"x\",\"name\":\"X\",\"type\":\"PICTURE\"}]}",
            "{\"code\":\"A\",\"name\":\"A\",\"fields\":[{\"name\":\"X\",\"type\":\"TEXT\"}]}",
            "{\"code\":\"A\",\"name\":\"A\",\"fields\":[{\"code\":\"x\",\"name\":\"X\",\"type\":\"CHOOSE_ONE\"}]}",
            "{\"code\":\"A\",\"name\":\"A\",\"fields\":[{\"code\":\"x\",\"name\":\"X\",\"type\":\"NUMBER\","
            + "\"script\":\"java.lang.System.exit(0)\"}]}",
            "{\"code\":\"A\",\"name\":\"A\",\"children\":[{\"code\":\"a\",\"name\":\"B\"}]}",
            "{\"code\":\"A\",\"name\":\"A\",\"fields\":[{\"code\":\"x\",\"name\":\"X\",\"type\":\"TEXT\",\"script\":\"1+1\"}]}",
            "{\"code\":\"A\",\"name\":\"A\",\"fields\":[{\"code\":\"x\",\"name\":\"X\",\"type\":\"TEXT\","
            + "\"encounterTarget\":\"WEIGHT\"}]}",
            "{\"code\":\"A\",\"name\":\"A\",\"fields\":[{\"code\":\"x\",\"name\":\"X\",\"type\":\"NUMBER\","
            + "\"repeatGroup\":\"G\",\"encounterTarget\":\"WEIGHT\"}]}",
            "{\"code\":\"A\",\"name\":\"A\",\"fields\":[{\"code\":\"x\",\"name\":\"X\",\"type\":\"NUMBER\","
            + "\"min\":5,\"max\":1}]}"
        };
        for (String json : bad) {
            assertThrows(IllegalArgumentException.class, () -> ClinicalFormImportService.parse(json), json);
        }
    }
}
