package com.divudi.bean.lab;

import com.divudi.core.data.InvestigationItemType;
import com.divudi.core.entity.Item;
import com.divudi.core.entity.lab.Investigation;
import com.divudi.core.entity.lab.InvestigationItem;
import com.divudi.core.entity.lab.Machine;
import com.divudi.core.entity.lab.PatientInvestigation;
import com.divudi.core.entity.lab.PatientReport;
import com.divudi.core.entity.lab.PatientReportItemValue;
import com.divudi.core.entity.lab.PatientSample;
import com.divudi.core.entity.lab.PatientSampleComponant;
import com.divudi.core.facade.PatientReportFacade;
import com.divudi.core.facade.PatientSampleComponantFacade;
import com.divudi.core.facade.PatientSampleFacade;
import com.divudi.service.lab.AnalyzerResultReceivingService;
import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/**
 * The Dimension part of the mwapi page saves each result in one locked
 * transaction, and a text result has no numeric value.
 */
public class PatientInvestigationControllerDimensionTest {

    private final List<String> log = new ArrayList<>();
    private final List<PatientInvestigation> investigations = new ArrayList<>();
    private final List<PatientReport> reports = new ArrayList<>();
    private final List<PatientSampleComponant> components = new ArrayList<>();
    private final PatientSample sample = new PatientSample();
    private PatientInvestigationController controller;
    private int lockCalls;

    private static void set(Object target, String name, Object value) throws Exception {
        Field f;
        try {
            f = target.getClass().getDeclaredField(name);
        } catch (NoSuchFieldException e) {
            // the lock service is set only when the controller has the field
            if ("analyzerResultReceivingService".equals(name)) {
                return;
            }
            throw e;
        }
        f.setAccessible(true);
        f.set(target, value);
    }

    @BeforeEach
    void setUp() throws Exception {
        sample.setId(100L);
        controller = new PatientInvestigationController();
        set(controller, "patientSampleFacade", new PatientSampleFacade() {
            @Override
            public PatientSample findFirstByJpql(String jpql, Map<String, Object> parameters) {
                return sample;
            }
        });
        set(controller, "patientSampleComponantFacade", new PatientSampleComponantFacade() {
            @Override
            public List<PatientSampleComponant> findByJpql(String jpql, Map<String, Object> parameters) {
                return components;
            }
        });
        set(controller, "prFacade", new PatientReportFacade() {
            @Override
            public void edit(PatientReport entity) {
                log.add("edit report");
            }
        });
        controller.setPatientReportController(new PatientReportController() {
            @Override
            public PatientReport createNewPatientReport(PatientInvestigation pi, Investigation ix) {
                log.add("create report");
                PatientReport r = new PatientReport();
                r.setId(900L + pi.getId());
                r.setPatientInvestigation(pi);
                r.setItem(ix);
                for (InvestigationItem ii : ix.getReportItems()) {
                    PatientReportItemValue v = new PatientReportItemValue();
                    v.setInvestigationItem(ii);
                    r.getPatientReportItemValues().add(v);
                }
                reports.add(r);
                return r;
            }
        });
        set(controller, "analyzerResultReceivingService", new AnalyzerResultReceivingService() {
            @Override
            protected List<PatientInvestigation> lockInOrder(List<Long> orderedIds) {
                lockCalls++;
                log.add("lock " + orderedIds);
                List<PatientInvestigation> l = new ArrayList<>();
                for (Long id : orderedIds) {
                    for (PatientInvestigation pi : investigations) {
                        if (id.equals(pi.getId())) {
                            l.add(pi);
                        }
                    }
                }
                return l;
            }

            @Override
            protected PatientReport fetchUnapprovedReport(PatientInvestigation pi, Item item) {
                for (PatientReport r : reports) {
                    if (pi.equals(r.getPatientInvestigation())) {
                        return r;
                    }
                }
                return null;
            }
        });
    }

    private PatientInvestigation investigation(long id, String machineName, String code) {
        Investigation ix = new Investigation();
        ix.setId(1000L + id);
        if (machineName != null) {
            Machine m = new Machine();
            m.setName(machineName);
            ix.setMachine(m);
        }
        Item test = new Item();
        test.setCode(code);
        InvestigationItem ii = new InvestigationItem();
        ii.setId(2000L + id);
        ii.setIxItemType(InvestigationItemType.Value);
        ii.setTest(test);
        ii.setResultCode(code);
        ix.getReportItems().add(ii);
        PatientInvestigation pi = new PatientInvestigation();
        pi.setId(id);
        pi.setInvestigation(ix);
        PatientSampleComponant psc = new PatientSampleComponant();
        psc.setPatientSample(sample);
        psc.setPatientInvestigation(pi);
        components.add(psc);
        investigations.add(pi);
        return pi;
    }

    @Test
    public void numberIsSavedWithItsNumericValue() {
        investigation(1L, "Dimension RxL", "GLU");
        assertTrue(controller.addResultsToReportsForDimension("100", "GLU", "98.4", "mg/dL", ""));
        PatientReportItemValue v = reports.get(0).getPatientReportItemValues().get(0);
        assertEquals("98.4", v.getStrValue());
        assertEquals(98.4, v.getDoubleValue());
    }

    @Test
    public void textResultHasNoNumericValue() {
        investigation(1L, "Dimension RxL", "HIV");
        assertTrue(controller.addResultsToReportsForDimension("100", "HIV", "Positive", "", ""));
        PatientReportItemValue v = reports.get(0).getPatientReportItemValues().get(0);
        assertEquals("Positive", v.getStrValue());
        assertNull(v.getDoubleValue());
    }

    @Test
    public void oneResultLocksItsDimensionInvestigationsOnceInAscendingOrderBeforeAnyReportIsMade() {
        investigation(9L, "Dimension RxL", "GLU");
        investigation(4L, "Dimension RxL", "GLU");
        investigation(6L, "Other analyzer", "GLU");
        assertTrue(controller.addResultsToReportsForDimension("100", "GLU", "98.4", "", ""));
        assertEquals(1, lockCalls);
        assertEquals("lock [4, 9]", log.get(0));
        assertEquals(2, reports.size());
    }

    @Test
    public void secondResultGoesIntoTheReportOfTheFirstOne() {
        investigation(1L, "Dimension RxL", "GLU");
        controller.addResultsToReportsForDimension("100", "GLU", "98.4", "", "");
        controller.addResultsToReportsForDimension("100", "GLU", "101", "", "");
        assertEquals(1, reports.size());
        assertEquals(101.0, reports.get(0).getPatientReportItemValues().get(0).getDoubleValue());
        assertEquals(2, lockCalls);
    }

    @Test
    public void sampleWithNoDimensionInvestigationTakesNoLockAndGivesFalse() {
        investigation(1L, "Other analyzer", "GLU");
        assertFalse(controller.addResultsToReportsForDimension("100", "GLU", "98.4", "", ""));
        assertEquals(0, lockCalls);
        assertTrue(reports.isEmpty());
    }

    @Test
    public void failureInsideTheLockedWorkIsThrownAsTheOriginalFailure() throws Exception {
        investigation(1L, "Dimension RxL", "GLU");
        set(controller, "prFacade", new PatientReportFacade() {
            @Override
            public void edit(PatientReport entity) {
                throw new NullPointerException();
            }
        });
        NullPointerException e = assertThrows(NullPointerException.class,
                () -> controller.addResultsToReportsForDimension("100", "GLU", "98.4", "", ""));
        assertNull(e.getMessage());
    }

    @Test
    public void resultThatIsNotSavedIsLoggedAndTheAnswerIsFalse() {
        investigation(1L, "Other analyzer", "GLU");
        java.util.logging.Logger logger = java.util.logging.Logger.getLogger(com.divudi.core.util.UnsavedResultLog.LOGGER_NAME);
        List<String> lines = new ArrayList<>();
        java.util.logging.Handler h = new java.util.logging.Handler() {
            @Override
            public void publish(java.util.logging.LogRecord r) {
                lines.add(r.getMessage());
            }

            @Override
            public void flush() {
            }

            @Override
            public void close() {
            }
        };
        logger.addHandler(h);
        try {
            assertFalse(controller.addResultsToReportsForDimension("100", "GLU", "98.4", "", ""));
        } finally {
            logger.removeHandler(h);
        }
        assertEquals(1, lines.size());
        assertTrue(lines.get(0).contains("source=mwapi Dimension"));
        assertTrue(lines.get(0).contains("sample=100"));
    }

    @Test
    public void anotherItemWithNoCodeDoesNotStopTheResult() {
        PatientInvestigation pi = investigation(1L, "Dimension RxL", "GLU");
        InvestigationItem noCode = new InvestigationItem();
        noCode.setId(2999L);
        noCode.setIxItemType(InvestigationItemType.Value);
        noCode.setTest(new Item());
        pi.getInvestigation().getReportItems().add(0, noCode);
        assertTrue(controller.addResultsToReportsForDimension("100", "GLU", "98.4", "", ""));
        assertNull(reports.get(0).getPatientReportItemValues().get(0).getStrValue());
        assertEquals(98.4, reports.get(0).getPatientReportItemValues().get(1).getDoubleValue());
    }

    @Test
    public void resultThatEndsInAnExceptionIsLoggedAndTheSameExceptionIsThrown() throws Exception {
        investigation(1L, "Dimension RxL", "GLU");
        NullPointerException fault = new NullPointerException();
        set(controller, "prFacade", new PatientReportFacade() {
            @Override
            public void edit(PatientReport entity) {
                throw fault;
            }
        });
        java.util.logging.Logger logger = java.util.logging.Logger.getLogger(com.divudi.core.util.UnsavedResultLog.LOGGER_NAME);
        List<String> lines = new ArrayList<>();
        java.util.logging.Handler h = new java.util.logging.Handler() {
            @Override
            public void publish(java.util.logging.LogRecord r) {
                lines.add(r.getMessage());
            }

            @Override
            public void flush() {
            }

            @Override
            public void close() {
            }
        };
        logger.addHandler(h);
        try {
            assertSame(fault, assertThrows(NullPointerException.class,
                    () -> controller.addResultsToReportsForDimension("100", "GLU", "98.4", "", "")));
        } finally {
            logger.removeHandler(h);
        }
        assertEquals(1, lines.size());
        assertTrue(lines.get(0).contains("sample=100, test=GLU, value=98.4"));
    }
}
