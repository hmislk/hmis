package com.divudi.bean.lab;

import com.divudi.bean.common.SessionController;
import com.divudi.core.data.InvestigationItemType;
import com.divudi.core.data.lab.AnalyzerMessageStatus;
import com.divudi.core.entity.Item;
import com.divudi.core.entity.WebUser;
import com.divudi.core.entity.lab.AnalyzerMessage;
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
import com.divudi.service.lab.MessageStoreKit;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/**
 * The raw message row of the mwapi page (issue 27236): Dimension results,
 * calibration and unknown messages are saved; polls and queries are not.
 */
public class PatientInvestigationControllerMessageRecordTest {

    private final List<PatientInvestigation> investigations = new ArrayList<>();
    private final List<PatientReport> reports = new ArrayList<>();
    private final List<PatientSampleComponant> components = new ArrayList<>();
    private final PatientSample sample = new PatientSample();
    private final WebUser user = new WebUser();
    private MessageStoreKit store;
    private PatientInvestigationController controller;
    private boolean loginOk = true;

    /** Field separator of the Dimension messages. */
    private static final char FS = 28;

    private static String bytes(String... fields) {
        StringBuilder text = new StringBuilder();
        for (String f : fields) {
            text.append(f).append(FS);
        }
        StringBuilder out = new StringBuilder();
        for (byte b : text.toString().getBytes(java.nio.charset.StandardCharsets.US_ASCII)) {
            out.append(b).append(' ');
        }
        return out.toString().trim();
    }

    private static String resultMessage(String sampleId, String code, String value) {
        return bytes("R", "0", "P1", sampleId, "a", "b", "c", "d", "e", "f", "1", code, value, "mg/dL", "");
    }

    @BeforeEach
    void setUp() {
        sample.setId(100L);
        user.setId(11L);
        store = new MessageStoreKit();
        controller = new PatientInvestigationController();
        MessageStoreKit.set(controller, "analyzerMessageRecorder", store.recorder);
        MessageStoreKit.set(controller, "sessionController", new SessionController() {
            @Override
            public boolean loginForRequests(String temUserName, String temPassword) {
                return loginOk;
            }

            @Override
            public WebUser getLoggedUser() {
                return user;
            }
        });
        MessageStoreKit.set(controller, "patientSampleFacade", new PatientSampleFacade() {
            @Override
            public PatientSample findFirstByJpql(String jpql, Map<String, Object> parameters) {
                Object id = parameters.get("id");
                return Long.valueOf(100L).equals(id) ? sample : null;
            }

            @Override
            public PatientSample find(Object id) {
                return Long.valueOf(100L).equals(id) ? sample : null;
            }
        });
        MessageStoreKit.set(controller, "patientSampleComponantFacade", new PatientSampleComponantFacade() {
            @Override
            public List<PatientSampleComponant> findByJpql(String jpql, Map<String, Object> parameters) {
                return components;
            }
        });
        MessageStoreKit.set(controller, "prFacade", new PatientReportFacade() {
            @Override
            public void edit(PatientReport entity) {
            }
        });
        controller.setPatientReportController(new PatientReportController() {
            @Override
            public PatientReport createNewPatientReport(PatientInvestigation pi, Investigation ix) {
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
        try {
            MessageStoreKit.set(controller, "analyzerResultReceivingService", new AnalyzerResultReceivingService() {
                @Override
                protected List<PatientInvestigation> lockInOrder(List<Long> orderedIds) {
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
        } catch (IllegalArgumentException e) {
            fail("the controller has no lock service field");
        }
    }

    private void dimensionInvestigation() {
        Investigation ix = new Investigation();
        ix.setId(1001L);
        Machine m = new Machine();
        m.setName("Dimension RxL");
        ix.setMachine(m);
        Item test = new Item();
        test.setCode("GLU");
        InvestigationItem ii = new InvestigationItem();
        ii.setId(2001L);
        ii.setIxItemType(InvestigationItemType.Value);
        ii.setTest(test);
        ii.setResultCode("GLU");
        ix.getReportItems().add(ii);
        PatientInvestigation pi = new PatientInvestigation();
        pi.setId(1L);
        pi.setInvestigation(ix);
        PatientSampleComponant psc = new PatientSampleComponant();
        psc.setPatientSample(sample);
        psc.setPatientInvestigation(pi);
        components.add(psc);
        investigations.add(pi);
    }

    private String send(String machine, String message) {
        controller.setUsername("mwsim");
        controller.setPassword("secret");
        controller.setMachine(machine);
        controller.setMsg(message);
        controller.msgFromMiddleware();
        return controller.getApiResponse();
    }

    @Test
    public void dimensionResultIsSavedAsOneProcessedRowWithTheMessageAndNoLogin() {
        dimensionInvestigation();
        String msg = resultMessage("100", "GLU", "98.4");
        String answer = send("Dimension", msg);
        assertTrue(answer.startsWith("#{success=true|toAnalyzer="), answer);
        AnalyzerMessage m = store.only();
        assertEquals("mwapi/Dimension", m.getEndpoint());
        assertEquals("ResultMessage", m.getMessageType());
        assertSame(user, m.getWebUser());
        assertEquals(AnalyzerMessageStatus.PROCESSED, m.getStatus());
        assertEquals(1, m.getResultCount());
        assertEquals(1, m.getSavedCount());
        assertEquals(msg, m.getMessage());
        assertFalse(m.getMessage().contains("secret"));
        assertEquals("98.4", reports.get(0).getPatientReportItemValues().get(0).getStrValue());
    }

    @Test
    public void dimensionResultForUnknownSampleIsFailedAndTheSameMessageAgainIsADuplicate() {
        String answer = send("Dimension", resultMessage("555", "GLU", "98.4"));
        assertTrue(answer.startsWith("#{success=true|toAnalyzer="), answer);
        assertEquals(AnalyzerMessageStatus.FAILED, store.statusOf(0));
        assertEquals("Not saved: 1 of 1", store.rows.get(0).getErrorText());

        dimensionInvestigation();
        send("Dimension", resultMessage("100", "GLU", "98.4"));
        send("Dimension", resultMessage("100", "GLU", "98.4"));
        assertEquals(AnalyzerMessageStatus.PROCESSED, store.statusOf(1));
        assertEquals(AnalyzerMessageStatus.DUPLICATE, store.statusOf(2));
        assertSame(store.rows.get(1), store.rows.get(2).getDuplicateOf());
    }

    @Test
    public void pollQueryAndRequestAcceptanceAreNotSaved() {
        send("Dimension", bytes("P", "1", "1", "1"));
        send("Dimension", bytes("I", "555"));
        send("Dimension", bytes("M", "A", "x", "y", "z", "w"));
        send("Dimension", bytes("I", "1", "2", "3"));
        send("Dimension", bytes("M", "A", "x"));
        send("Dimension", bytes("N", "1"));
        assertTrue(store.rows.isEmpty());
    }

    @Test
    public void calibrationIsProcessedWithNoResultAndOtherTypesAreFailed() {
        send("Dimension", bytes("C", "1", "2"));
        assertEquals(AnalyzerMessageStatus.PROCESSED, store.statusOf(0));
        assertEquals(0, store.rows.get(0).getResultCount());
        assertNull(store.rows.get(0).getErrorText());
        send("Dimension", bytes("D", "1", "2"));
        assertEquals(AnalyzerMessageStatus.FAILED, store.statusOf(1));
        assertEquals("Unknown message type", store.rows.get(1).getErrorText());
    }

    @Test
    public void malformedDimensionMessageMakesAFailedRowWithTheSizeAndTheSameFault() {
        String msg = bytes("R", "0", "P1", "100", "a", "b", "c", "d", "e", "f", "many");
        assertThrows(NumberFormatException.class, () -> send("Dimension", msg));
        AnalyzerMessage m = store.only();
        assertEquals("mwapi/Dimension", m.getEndpoint());
        assertEquals(AnalyzerMessageStatus.FAILED, m.getStatus());
        assertNull(m.getMessage());
        assertEquals("Body could not be read; size " + msg.length(), m.getErrorText());
    }

    @Test
    public void wrongLoginMakesNoRowAndAnotherMachineMakesNoRow() {
        loginOk = false;
        assertEquals("#{success=false|msg=Wrong username/password}", send("Dimension", resultMessage("100", "GLU", "1")));
        loginOk = true;
        send("Other", resultMessage("100", "GLU", "1"));
        assertTrue(store.rows.isEmpty());
    }

    @Test
    public void aFailingRowSaveDoesNotChangeTheAnswerOrTheResult() {
        dimensionInvestigation();
        String expected = send("Dimension", resultMessage("100", "GLU", "98.4"));
        store.rows.clear();
        reports.clear();
        store.failCreate = true;
        String answer = send("Dimension", resultMessage("100", "GLU", "98.4"));
        assertEquals(expected, answer);
        assertEquals("98.4", reports.get(0).getPatientReportItemValues().get(0).getStrValue());
        assertTrue(store.rows.isEmpty());
    }

    @Test
    public void sysmexMessageThatIsNotAReportIsFailedWithAReason() {
        assertEquals("#{success=false|msg=Wrong Data Communication}", send("SysMex", "2 65 66 3"));
        AnalyzerMessage m = store.only();
        assertEquals("mwapi/SysMex", m.getEndpoint());
        assertEquals(AnalyzerMessageStatus.FAILED, m.getStatus());
        assertEquals("Wrong data communication", m.getErrorText());
        assertEquals("2 65 66 3", m.getMessage());
    }

    private PatientInvestigation sysmexInvestigation(long id, boolean withBill) {
        Machine m = new Machine();
        m.setName("Sysmex XS");
        Item test = new Item();
        test.setCode("WBC");
        InvestigationItem ii = new InvestigationItem();
        ii.setId(3000L + id);
        ii.setIxItemType(InvestigationItemType.Value);
        ii.setTest(test);
        Investigation ix = new Investigation();
        ix.setId(1000L + id);
        ix.setName("MWSIM count");
        ix.setMachine(m);
        ix.getReportItems().add(ii);
        PatientInvestigation pi = new PatientInvestigation();
        pi.setId(id);
        pi.setInvestigation(ix);
        if (withBill) {
            com.divudi.core.entity.Patient patient = new com.divudi.core.entity.Patient();
            patient.setPerson(new com.divudi.core.entity.Person());
            com.divudi.core.entity.Bill bill = new com.divudi.core.entity.Bill();
            bill.setPatient(patient);
            com.divudi.core.entity.BillItem billItem = new com.divudi.core.entity.BillItem();
            billItem.setBill(bill);
            pi.setBillItem(billItem);
        }
        PatientSampleComponant psc = new PatientSampleComponant();
        psc.setPatientSample(sample);
        psc.setPatientInvestigation(pi);
        components.add(psc);
        investigations.add(pi);
        return pi;
    }

    private AnalyzerMessage sysmexReport() {
        MessageStoreKit.set(controller, "itemForItemController", new com.divudi.bean.common.ItemForItemController() {
            @Override
            public List<Item> getItemsForParentItem(Item i) {
                return new ArrayList<>();
            }
        });
        com.divudi.service.lab.AnalyzerMessageDraft d = new com.divudi.service.lab.AnalyzerMessageDraft();
        d.endpoint = "mwapi/SysMex";
        d.user = user;
        d.body = "x";
        d.resultCount = 1;
        store.recorder.begin(d);
        com.divudi.core.data.lab.SysMexAdf2 adf2 = new com.divudi.core.data.lab.SysMexAdf2() {
            @Override
            public long getSampleId() {
                return 100L;
            }

            @Override
            public String getWbc() {
                return "7.5";
            }
        };
        try {
            controller.extractDataFromSysMexAdf2(adf2);
        } catch (RuntimeException e) {
            store.recorder.fault(e);
        }
        store.recorder.finish();
        return store.only();
    }

    @Test
    public void sysmexReportSavedBeforeAFaultInTheNextReportIsPartial() {
        sysmexInvestigation(1L, true);
        // the second report has no bill: a fault after the first report was saved
        sysmexInvestigation(2L, false);
        AnalyzerMessage m = sysmexReport();
        assertEquals(AnalyzerMessageStatus.PARTIAL, m.getStatus());
        assertEquals(1, m.getSavedCount());
    }

    @Test
    public void sysmexMessageWithTwoSavedReportsCountsAsOneSavedResult() {
        sysmexInvestigation(1L, true);
        sysmexInvestigation(2L, true);
        AnalyzerMessage m = sysmexReport();
        assertEquals(AnalyzerMessageStatus.PROCESSED, m.getStatus());
        assertEquals(1, m.getSavedCount());
    }
}
