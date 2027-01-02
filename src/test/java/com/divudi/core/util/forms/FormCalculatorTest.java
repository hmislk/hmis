package com.divudi.core.util.forms;

import com.divudi.core.entity.web.CaptureComponent;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

public class FormCalculatorTest {

    private static final String BMI = "{{weight}} / (({{height}}/100) * ({{height}}/100))";

    private static CaptureComponent field(String code, Double value) {
        CaptureComponent cc = new CaptureComponent();
        cc.setCode(code);
        cc.setName(code);
        cc.setDoubleValue(value);
        return cc;
    }

    private static CaptureComponent calculated(String code, String script, Integer decimals) {
        CaptureComponent cc = field(code, null);
        cc.setCalculationScript(script);
        cc.setDecimalPlaces(decimals);
        return cc;
    }

    private static CaptureComponent inRow(CaptureComponent cc, String group, int row) {
        cc.setRepeatGroup(group);
        cc.setRowIndex(row);
        return cc;
    }

    private static Map<String, Double> variables(Object... pairs) {
        Map<String, Double> m = new HashMap<>();
        for (int i = 0; i < pairs.length; i += 2) {
            m.put((String) pairs[i], (Double) pairs[i + 1]);
        }
        return m;
    }

    @Test
    public void usesNashorn() {
        assertTrue(FormCalculator.engineName().contains("Nashorn"), FormCalculator.engineName());
    }

    @Test
    public void calculatesBmiRoundedHalfUp() {
        CaptureComponent bmi = calculated("bmi", BMI, 1);
        List<FormCalculator.CalculationError> errors = FormCalculator.calculateAll(
                Arrays.asList(field("weight", 70d), field("height", 175d), bmi));
        assertTrue(errors.isEmpty());
        assertEquals(22.9, bmi.getDoubleValue());
    }

    @Test
    public void defaultsToTwoDecimalPlaces() {
        CaptureComponent third = calculated("third", "x / 3", null);
        FormCalculator.calculateAll(Arrays.asList(field("x", 2d), third));
        assertEquals(0.67, third.getDoubleValue());
    }

    @Test
    public void calculatesAChainWhateverTheOrder() {
        CaptureComponent c = calculated("c", "b + 1", 0);
        CaptureComponent b = calculated("b", "a * 2", 0);
        FormCalculator.calculateAll(Arrays.asList(c, b, field("a", 5d)));
        assertEquals(10d, b.getDoubleValue());
        assertEquals(11d, c.getDoubleValue());
    }

    @Test
    public void acceptsMathFunctionsAndCodesThatAreNotIdentifiers() {
        assertEquals(5d, FormCalculator.evaluate("Math.sqrt({{a-1}} * {{a-1}} + 16)", variables("a-1", 3d)));
        assertEquals(1d, FormCalculator.evaluate("a > 2 ? 1 : 0", variables("a", 3d)));
    }

    @Test
    public void missingInputGivesNoValueAndNoError() {
        CaptureComponent bmi = calculated("bmi", BMI, 1);
        bmi.setDoubleValue(99d);
        List<FormCalculator.CalculationError> errors = FormCalculator.calculateAll(
                Arrays.asList(field("weight", 70d), field("height", null), bmi));
        assertTrue(errors.isEmpty());
        assertNull(bmi.getDoubleValue());
    }

    @Test
    public void divisionByZeroGivesNoValue() {
        assertNull(FormCalculator.evaluate("a / b", variables("a", 1d, "b", 0d)));
        assertNull(FormCalculator.evaluate("a / a", variables("a", 0d)));
    }

    @Test
    public void reportsABadScriptOnlyWhenItsInputsHaveValues() {
        CaptureComponent bad = calculated("r", "(a +", 0);
        assertEquals(1, FormCalculator.calculateAll(Arrays.asList(field("a", 1d), bad)).size());
        assertTrue(FormCalculator.calculateAll(Arrays.asList(field("a", null), bad)).isEmpty());
        assertThrows(FormCalculator.FormulaException.class,
                () -> FormCalculator.evaluate("nothing + 1", variables("a", 1d)));
    }

    @Test
    public void refusesScriptsThatTryToLeaveArithmetic() {
        String[] hostile = {
            "java.lang.System.exit(0)",
            "Java.type('java.lang.System').exit(0)",
            "Java.type(\"java.lang.Runtime\").getRuntime()",
            "Packages.java.lang.System.exit(0)",
            "load('http://example.invalid/x.js')",
            "quit()",
            "exit(0)",
            "eval(a)",
            "this.engine.factory.scriptEngine.eval(a)",
            "[].constructor.constructor(a)()",
            "a.constructor",
            "Math.constructor(a)()",
            "Math['constructor']",
            "(function(){ while (true) {} })()",
            "while (true) {}",
            "a = 5",
            "a; a",
            "`${a}`",
            "\\u006Aava.lang.System.exit(0)",
            "{{a}}.getClass()"
        };
        for (String script : hostile) {
            assertThrows(FormCalculator.FormulaException.class,
                    () -> FormCalculator.evaluate(script, variables("a", 1d)), script);
        }
    }

    @Test
    public void refusesAVeryLongScript() {
        StringBuilder sb = new StringBuilder("1");
        while (sb.length() <= FormCalculator.MAX_SCRIPT_LENGTH) {
            sb.append("+1");
        }
        assertThrows(FormCalculator.FormulaException.class,
                () -> FormCalculator.evaluate(sb.toString(), variables()));
    }

    @Test
    public void calculatesEachRepeatRowFromItsOwnFields() {
        List<CaptureComponent> components = new ArrayList<>();
        components.add(field("factor", 10d));
        CaptureComponent total0 = inRow(calculated("total", "dose * times * factor", 0), "Medicines", 0);
        CaptureComponent total1 = inRow(calculated("total", "dose * times * factor", 0), "Medicines", 1);
        components.add(inRow(field("dose", 1d), "Medicines", 0));
        components.add(inRow(field("times", 2d), "Medicines", 0));
        components.add(total0);
        components.add(inRow(field("dose", 3d), "Medicines", 1));
        components.add(inRow(field("times", 4d), "Medicines", 1));
        components.add(total1);
        assertTrue(FormCalculator.calculateAll(components).isEmpty());
        assertEquals(20d, total0.getDoubleValue());
        assertEquals(120d, total1.getDoubleValue());
    }
}
