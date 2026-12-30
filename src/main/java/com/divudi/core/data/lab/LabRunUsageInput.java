package com.divudi.core.data.lab;

import java.io.Serializable;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.List;

/**
 * What the reagent usage calculation must know about one run: one aspiration of
 * an analyzer, or one manual test. The caller leaves out everything that does not
 * count: duplicate messages, ignored results, retired runs and plain edits.
 */
public class LabRunUsageInput implements Serializable {

    private static final long serialVersionUID = 1L;

    private final Long machineId;
    private final InvestigationConsumptionUsageType runType;
    private final List<Long> investigationIds;
    private final List<Result> results;

    /**
     * @param machineId the analyzer, or null for a manual method
     * @param runType the type of the run, or null when the run is not classified
     * (it then uses no reagent)
     * @param investigationIds one investigation ID for each patient investigation
     * of the run. Two patient investigations of the same investigation give the
     * same ID two times. Empty for a control or an unknown sample.
     * @param results one entry for each result of the run
     */
    public LabRunUsageInput(Long machineId, InvestigationConsumptionUsageType runType,
            Collection<Long> investigationIds, Collection<Result> results) {
        this.machineId = machineId;
        this.runType = runType;
        this.investigationIds = copy(investigationIds);
        this.results = copy(results);
    }

    private static <T> List<T> copy(Collection<T> values) {
        return values == null ? Collections.<T>emptyList() : Collections.unmodifiableList(new ArrayList<>(values));
    }

    public Long getMachineId() {
        return machineId;
    }

    public InvestigationConsumptionUsageType getRunType() {
        return runType;
    }

    public List<Long> getInvestigationIds() {
        return investigationIds;
    }

    public List<Result> getResults() {
        return results;
    }

    /**
     * One result of the run.
     */
    public static class Result implements Serializable {

        private static final long serialVersionUID = 1L;

        private final String testCode;
        private final int repeatNo;
        private List<Long> investigationIds = Collections.emptyList();

        /**
         * @param testCode the test code as received
         * @param repeatNo 0 for the first run of the test, more for a repeat
         */
        public Result(String testCode, int repeatNo) {
            this.testCode = testCode;
            this.repeatNo = repeatNo;
        }

        /**
         * @param testCode the test code as received
         * @param repeatNo 0 for the first run of the test, more for a repeat
         * @param investigationIds the investigations of the run that use this
         * result. One result can serve two investigations, and it is still one
         * entry. Empty when the result matches no investigation.
         */
        public Result(String testCode, int repeatNo, Collection<Long> investigationIds) {
            this(testCode, repeatNo);
            this.investigationIds = copy(investigationIds);
        }

        public String getTestCode() {
            return testCode;
        }

        public int getRepeatNo() {
            return repeatNo;
        }

        public List<Long> getInvestigationIds() {
            return investigationIds;
        }
    }
}
