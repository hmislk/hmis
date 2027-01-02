package com.divudi.core.util.forms;

import com.divudi.core.data.web.ComponentPresentationType;
import com.divudi.core.entity.web.CaptureComponent;
import com.divudi.core.entity.web.DesignComponent;
import com.divudi.core.entity.web.DesignComponentChoice;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import org.json.JSONArray;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

public class ClinicalFormRulesTest {

    private static CaptureComponent component(ComponentPresentationType type, String name) {
        CaptureComponent cc = new CaptureComponent();
        cc.setComponentPresentationType(type);
        cc.setName(name);
        return cc;
    }

    private static CaptureComponent medicine(String name, int row) {
        CaptureComponent cc = component(ComponentPresentationType.Input_text, "Medicine");
        cc.setShortTextValue(name);
        cc.setRepeatGroup("Medicines");
        cc.setRowIndex(row);
        cc.setRequired(true);
        return cc;
    }

    private static List<String> validate(CaptureComponent... components) {
        return ClinicalFormRules.validate(Arrays.asList(components), Collections.emptyList());
    }

    @Test
    public void requiredIsCheckedByType() {
        ComponentPresentationType[] types = {ComponentPresentationType.Input_text,
            ComponentPresentationType.Input_text_Area, ComponentPresentationType.Input_Number,
            ComponentPresentationType.Calendar, ComponentPresentationType.SelectManyButton};
        for (ComponentPresentationType type : types) {
            CaptureComponent cc = component(type, "Field");
            cc.setRequired(true);
            assertEquals(Collections.singletonList("Field is required."), validate(cc), type.name());
        }
        CaptureComponent box = component(ComponentPresentationType.SelectBooleanCheckBox, "Box");
        box.setRequired(true);
        assertTrue(validate(box).isEmpty());
    }

    @Test
    public void numbersAreCheckedAgainstTheirLimits() {
        CaptureComponent cc = component(ComponentPresentationType.Input_Number, "Weight");
        cc.setMinValue(0.3);
        cc.setMaxValue(300d);
        cc.setDoubleValue(0.1);
        assertEquals(Collections.singletonList("Weight must be at least 0.3."), validate(cc));
        cc.setDoubleValue(301d);
        assertEquals(Collections.singletonList("Weight must be at most 300."), validate(cc));
        cc.setDoubleValue(70d);
        assertTrue(validate(cc).isEmpty());
    }

    @Test
    public void textLengthIsLimited() {
        CaptureComponent cc = component(ComponentPresentationType.Input_text, "Note");
        cc.setMaxLength(3);
        cc.setShortTextValue("abcd");
        assertEquals(Collections.singletonList("Note can have at most 3 characters."), validate(cc));
        cc.setMaxLength(null);
        cc.setShortTextValue(String.join("", Collections.nCopies(256, "a")));
        assertEquals(1, validate(cc).size());
    }

    @Test
    public void emptyRepeatRowsAreSkippedAndRenumbered() {
        CaptureComponent first = medicine(null, 0);
        CaptureComponent second = medicine("A", 1);
        List<CaptureComponent> components = new ArrayList<>(Arrays.asList(first, second));
        assertTrue(ClinicalFormRules.validate(components, Collections.emptyList()).isEmpty());
        List<CaptureComponent> empty = ClinicalFormRules.emptyRepeatRows(components);
        assertEquals(1, empty.size());
        assertTrue(empty.get(0) == first);

        List<CaptureComponent> kept = new ArrayList<>(Collections.singletonList(second));
        ClinicalFormRules.renumberRows(kept);
        assertEquals(0, second.getRowIndex());
    }

    @Test
    public void aRowWithOnlyACalculatedValueIsEmpty() {
        CaptureComponent name = medicine(null, 0);
        CaptureComponent total = medicine(null, 0);
        total.setCalculationScript("1 + 1");
        total.setDoubleValue(2d);
        assertEquals(2, ClinicalFormRules.emptyRepeatRows(Arrays.asList(name, total)).size());
    }

    @Test
    public void snapshotsTheChoices() {
        DesignComponentChoice a = new DesignComponentChoice();
        a.setValue("Y");
        a.setLabel("Yes");
        DesignComponentChoice b = new DesignComponentChoice();
        b.setValue("N");
        b.setLabel("No\tnever");
        DesignComponent field = new DesignComponent();
        field.setName("Smoker");
        CaptureComponent cc = ClinicalFormRules.newComponent(field, Arrays.asList(a, b));
        assertEquals("Y\tYes\nN\tNo never", cc.getChoicesSnapshot());
        assertEquals("[Y, N]", ClinicalFormRules.parseChoicesSnapshot(cc.getChoicesSnapshot()).keySet().toString());
        assertNull(cc.getRowIndex());
    }

    @Test
    public void writesTheAnswersAsJson() {
        CaptureComponent cc = component(ComponentPresentationType.Input_text, "Say \"x\"");
        cc.setCode("x");
        cc.setShortTextValue("line1\nline2");
        JSONArray json = new JSONArray(ClinicalFormRules.answersJson(Collections.singletonList(cc), "seen"));
        assertEquals("line1\nline2", json.getJSONObject(0).getString("value"));
        assertTrue(json.getJSONObject(0).isNull("rowIndex"));
        assertEquals("Comments", json.getJSONObject(1).getString("name"));
    }

    @Test
    public void aTriStateNoIsAnAnswer() {
        CaptureComponent no = component(ComponentPresentationType.TriStateCheckBox, "Allergy");
        no.setRepeatGroup("Checks");
        no.setRowIndex(0);
        no.setBooleanValue(false);
        assertTrue(ClinicalFormRules.emptyRepeatRows(Collections.singletonList(no)).isEmpty());

        CaptureComponent unanswered = component(ComponentPresentationType.TriStateCheckBox, "Allergy");
        unanswered.setRepeatGroup("Checks");
        unanswered.setRowIndex(0);
        assertEquals(1, ClinicalFormRules.emptyRepeatRows(Collections.singletonList(unanswered)).size());

        // An unticked ordinary check box is still no answer
        CaptureComponent box = component(ComponentPresentationType.SelectBooleanCheckBox, "Seen");
        box.setRepeatGroup("Checks");
        box.setRowIndex(0);
        box.setBooleanValue(false);
        assertEquals(1, ClinicalFormRules.emptyRepeatRows(Collections.singletonList(box)).size());
    }

    @Test
    public void aChildOfARestrictedFormIsRestricted() {
        DesignComponent parent = new DesignComponent();
        DesignComponent child = new DesignComponent();
        child.setParent(parent);
        assertTrue(!ClinicalFormRules.isRestrictedForm(child));
        assertTrue(!ClinicalFormRules.isRestrictedForm(null));
        parent.setRestricted(true);
        assertTrue(ClinicalFormRules.isRestrictedForm(parent));
        assertTrue(ClinicalFormRules.isRestrictedForm(child));
    }

    @Test
    public void anOldComponentKeepsItsStoredRowNumber() {
        DesignComponent field = new DesignComponent();
        field.setComponentPresentationType(ComponentPresentationType.Input_text);
        field.setName("Medicine");
        field.setRepeatGroup("Medicines");
        CaptureComponent stored = medicine("Creon", 1);
        stored.setDesignComponent(field);
        stored.setRequired(null);
        ClinicalFormRules.fillMissingSnapshot(stored, Collections.emptyList());
        assertEquals(Integer.valueOf(1), stored.getRowIndex());
        assertEquals(Boolean.FALSE, stored.getRequired());

        CaptureComponent old = component(ComponentPresentationType.Input_text, "Medicine");
        old.setDesignComponent(field);
        ClinicalFormRules.fillMissingSnapshot(old, Collections.emptyList());
        assertEquals(Integer.valueOf(0), old.getRowIndex());
    }
}
