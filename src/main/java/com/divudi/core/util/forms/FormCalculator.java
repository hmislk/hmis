package com.divudi.core.util.forms;

import com.divudi.core.entity.web.CaptureComponent;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import javax.script.Bindings;
import javax.script.ScriptEngine;
import javax.script.ScriptEngineManager;

/**
 * Calculates the fields of a clinical form that have a calculation script.
 * <p>
 * A script is one arithmetic JavaScript expression. It is tokenised and only
 * numbers, operators, brackets, the codes of the form's fields and a fixed set
 * of Math members reach the engine; strings, member access, square brackets,
 * assignments and statements are refused. So a script cannot reach Java. The
 * Nashorn engine is also created with --no-java.
 */
public final class FormCalculator {

    static final int MAX_SCRIPT_LENGTH = 2000;
    private static final int MAX_PASSES = 5;
    private static final int DEFAULT_DECIMAL_PLACES = 2;
    private static final int MAX_DECIMAL_PLACES = 10;

    private static final Pattern TOKEN = Pattern.compile(
            "\\s+"
            + "|\\{\\{\\s*([^{}]+?)\\s*\\}\\}"
            + "|((?:\\d+(?:\\.\\d*)?|\\.\\d+)(?:[eE][+-]?\\d+)?)"
            + "|([A-Za-z_][A-Za-z0-9_]*)"
            + "|(===|!==|==|!=|<=|>=|&&|\\|\\||[-+*/%<>!?:(),])");
    private static final Pattern MATH_MEMBER = Pattern.compile("\\s*\\.\\s*([A-Za-z0-9_]+)");
    private static final Pattern WORD = Pattern.compile("\\{\\{\\s*([^{}]+?)\\s*\\}\\}|([A-Za-z_][A-Za-z0-9_]*)");
    private static final Set<String> MATH_MEMBERS = new HashSet<>(Arrays.asList(
            "abs", "ceil", "floor", "round", "max", "min", "pow", "sqrt", "exp", "log",
            "sin", "cos", "tan", "asin", "acos", "atan", "atan2",
            "PI", "E", "LN2", "LN10", "LOG2E", "LOG10E", "SQRT2", "SQRT1_2"));

    private FormCalculator() {
    }

    /** A script that is refused or cannot be run. */
    public static class FormulaException extends RuntimeException {

        private static final long serialVersionUID = 1L;

        public FormulaException(String message) {
            super(message);
        }
    }

    /** A calculated component whose script failed although its inputs had values. */
    public static class CalculationError {

        private final CaptureComponent component;
        private final String message;

        CalculationError(CaptureComponent component, String message) {
            this.component = component;
            this.message = message;
        }

        public CaptureComponent getComponent() {
            return component;
        }

        public String getMessage() {
            return message;
        }
    }

    private static final class Parsed {

        private final String script;
        /** field code to the engine variable that stands for it */
        private final Map<String, String> variables;

        private Parsed(String script, Map<String, String> variables) {
            this.script = script;
            this.variables = variables;
        }
    }

    private static Parsed parse(String script, Set<String> codes) {
        if (script == null || script.trim().isEmpty()) {
            throw new FormulaException("The script is empty.");
        }
        if (script.length() > MAX_SCRIPT_LENGTH) {
            throw new FormulaException("The script is longer than " + MAX_SCRIPT_LENGTH + " characters.");
        }
        StringBuilder out = new StringBuilder();
        Map<String, String> variables = new HashMap<>();
        Matcher m = TOKEN.matcher(script);
        int position = 0;
        while (position < script.length()) {
            m.region(position, script.length());
            if (!m.lookingAt()) {
                throw new FormulaException("\"" + script.charAt(position) + "\" is not allowed in a calculation.");
            }
            position = m.end();
            String braced = m.group(1);
            String word = m.group(3);
            if (braced != null) {
                appendVariable(braced, codes, variables, out);
            } else if (word != null) {
                if (word.equals("Math")) {
                    Matcher member = MATH_MEMBER.matcher(script);
                    member.region(position, script.length());
                    if (!member.lookingAt() || !MATH_MEMBERS.contains(member.group(1))) {
                        throw new FormulaException("Only the standard Math functions are allowed after \"Math\".");
                    }
                    out.append("Math.").append(member.group(1));
                    position = member.end();
                } else if (word.equals("true") || word.equals("false") || word.equals("null")) {
                    out.append(word);
                } else {
                    appendVariable(word, codes, variables, out);
                }
            } else if (m.group(2) != null) {
                out.append(m.group(2));
            } else if (m.group(4) != null) {
                out.append(m.group(4));
            }
            // tokens are separated so that they can never join into another token
            out.append(' ');
        }
        return new Parsed(out.toString(), variables);
    }

    private static void appendVariable(String code, Set<String> codes, Map<String, String> variables, StringBuilder out) {
        if (!codes.contains(code)) {
            throw new FormulaException("\"" + code + "\" is not a field code of this form.");
        }
        out.append(variables.computeIfAbsent(code, k -> "v" + variables.size() + "_"));
    }

    /**
     * Checks that a script is acceptable for a form with these field codes.
     *
     * @throws FormulaException when it is not
     */
    public static void check(String script, Set<String> codes) {
        Parsed parsed = parse(script, codes);
        Map<String, Double> ones = new HashMap<>();
        for (String code : parsed.variables.keySet()) {
            ones.put(code, 1d);
        }
        run(parsed, ones);
    }

    /**
     * Evaluates a script. Returns null, without an error, when a field it uses
     * has no value, or when the result is not a finite number.
     *
     * @param variables every field code of the form to its value (value may be null)
     * @throws FormulaException when the script is refused or fails
     */
    public static Double evaluate(String script, Map<String, Double> variables) {
        Parsed parsed = parse(script, variables.keySet());
        for (String code : parsed.variables.keySet()) {
            if (variables.get(code) == null) {
                return null;
            }
        }
        return run(parsed, variables);
    }

    private static Double run(Parsed parsed, Map<String, Double> variables) {
        Object result;
        try {
            ScriptEngine engine = EngineHolder.ENGINE;
            Bindings bindings = engine.createBindings();
            parsed.variables.forEach((code, name) -> bindings.put(name, variables.get(code)));
            result = engine.eval(parsed.script, bindings);
        } catch (Exception | StackOverflowError e) {
            throw new FormulaException("The script cannot be calculated. Check its brackets and operators.");
        }
        double value;
        if (result instanceof Number) {
            value = ((Number) result).doubleValue();
        } else if (result instanceof Boolean) {
            value = (Boolean) result ? 1 : 0;
        } else if (result == null) {
            return null;
        } else {
            throw new FormulaException("The script does not give a number.");
        }
        return Double.isNaN(value) || Double.isInfinite(value) ? null : value;
    }

    /**
     * Fills doubleValue of every component that has a calculation script. A
     * script inside a repeat group sees the fields of its own row first, then
     * the fields that do not repeat.
     */
    public static List<CalculationError> calculateAll(List<CaptureComponent> components) {
        List<CaptureComponent> calculated = new ArrayList<>();
        Set<String> allCodes = new HashSet<>();
        for (CaptureComponent cc : components) {
            if (cc.getCode() != null && !cc.getCode().trim().isEmpty()) {
                allCodes.add(cc.getCode().trim());
            }
            if (ClinicalFormRules.isCalculated(cc)) {
                cc.setDoubleValue(null);
                calculated.add(cc);
            }
        }
        List<CalculationError> errors = new ArrayList<>();
        for (int pass = 0; pass < MAX_PASSES; pass++) {
            boolean changed = false;
            errors = new ArrayList<>();
            for (CaptureComponent cc : calculated) {
                Double value = null;
                try {
                    value = round(evaluate(cc.getCalculationScript(), scopeFor(cc, components, allCodes)),
                            cc.getDecimalPlaces());
                } catch (FormulaException e) {
                    if (inputsHaveValues(cc, components, allCodes)) {
                        errors.add(new CalculationError(cc, e.getMessage()));
                    }
                }
                if (!Objects.equals(value, cc.getDoubleValue())) {
                    cc.setDoubleValue(value);
                    changed = true;
                }
            }
            if (!changed) {
                break;
            }
        }
        return errors;
    }

    private static boolean inputsHaveValues(CaptureComponent cc, List<CaptureComponent> components, Set<String> allCodes) {
        Map<String, Double> scope = scopeFor(cc, components, allCodes);
        Matcher m = WORD.matcher(cc.getCalculationScript());
        while (m.find()) {
            String code = m.group(1) != null ? m.group(1) : m.group(2);
            if (scope.containsKey(code) && scope.get(code) == null) {
                return false;
            }
        }
        return true;
    }

    private static Map<String, Double> scopeFor(CaptureComponent target, List<CaptureComponent> components,
            Set<String> allCodes) {
        Map<String, Double> scope = new HashMap<>();
        for (String code : allCodes) {
            scope.put(code, null);
        }
        Set<String> found = new HashSet<>();
        String group = ClinicalFormRules.groupOf(target);
        if (group != null) {
            for (CaptureComponent cc : components) {
                if (group.equals(ClinicalFormRules.groupOf(cc))
                        && Objects.equals(cc.getRowIndex(), target.getRowIndex())) {
                    put(scope, found, cc);
                }
            }
        }
        for (CaptureComponent cc : components) {
            if (ClinicalFormRules.groupOf(cc) == null) {
                put(scope, found, cc);
            }
        }
        return scope;
    }

    private static void put(Map<String, Double> scope, Set<String> found, CaptureComponent cc) {
        String code = cc.getCode() == null ? "" : cc.getCode().trim();
        if (!code.isEmpty() && found.add(code)) {
            scope.put(code, ClinicalFormRules.numericValue(cc));
        }
    }

    static Double round(Double value, Integer decimalPlaces) {
        if (value == null) {
            return null;
        }
        int places = decimalPlaces == null ? DEFAULT_DECIMAL_PLACES
                : Math.max(0, Math.min(MAX_DECIMAL_PLACES, decimalPlaces));
        return BigDecimal.valueOf(value).setScale(places, RoundingMode.HALF_UP).doubleValue();
    }

    static String engineName() {
        return EngineHolder.ENGINE.getFactory().getEngineName();
    }

    /**
     * The Nashorn factory is loaded through the platform class loader: the
     * application server's class loaders do not always show JDK packages to a
     * web application.
     */
    private static final class EngineHolder {

        private static final ScriptEngine ENGINE = create();

        private static ScriptEngine create() {
            try {
                Class<?> factoryClass = ClassLoader.getPlatformClassLoader()
                        .loadClass("jdk.nashorn.api.scripting.NashornScriptEngineFactory");
                Object factory = factoryClass.getConstructor().newInstance();
                return (ScriptEngine) factoryClass.getMethod("getScriptEngine", String[].class)
                        .invoke(factory, (Object) new String[]{"--no-java", "--no-syntax-extensions"});
            } catch (ReflectiveOperationException e) {
                // The token check above already keeps scripts away from Java
                ScriptEngine fallback = new ScriptEngineManager().getEngineByName("JavaScript");
                if (fallback == null) {
                    throw new IllegalStateException("No JavaScript engine is available", e);
                }
                return fallback;
            }
        }
    }
}
