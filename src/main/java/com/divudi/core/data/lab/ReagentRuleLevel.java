package com.divudi.core.data.lab;

/**
 * The level of the rule that gave a reagent usage line, most specific first.
 */
public enum ReagentRuleLevel {
    ANALYZER_TEST("Analyzer and test code"),
    ANALYZER_RUN("Analyzer, each run"),
    INVESTIGATION("Investigation");

    private final String label;

    ReagentRuleLevel(String label) {
        this.label = label;
    }

    public String getLabel() {
        return label;
    }
}
