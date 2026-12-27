package com.divudi.bean.lab;

import com.divudi.core.data.InvestigationReportType;
import com.divudi.core.entity.lab.Investigation;
import com.divudi.core.entity.lab.PatientReport;
import java.io.File;
import java.util.ArrayList;
import java.util.List;
import javax.el.ELProcessor;
import javax.xml.parsers.DocumentBuilderFactory;
import org.junit.jupiter.api.Test;
import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.Node;

import static org.junit.jupiter.api.Assertions.*;

/**
 * What the lab report request pages show for each approval state of the
 * report. The test walks the page, evaluates the rendered conditions that
 * depend on the report and looks at the part that stays visible.
 */
public class ReportRequestPagesTest {

    private static final String FACELETS = "http://xmlns.jcp.org/jsf/facelets";
    private static final String JSF_CORE = "http://xmlns.jcp.org/jsf/core";
    private static final String NOTE = "http://xmlns.jcp.org/jsf/composite/template";
    private static final String REPORT = "http://xmlns.jcp.org/jsf/composite/ezcomp";

    @Test
    void ixShowsTheApprovedReport() throws Exception {
        assertReportShown("ix.xhtml");
    }

    @Test
    void reportShowsTheApprovedReport() throws Exception {
        Visible v = assertReportShown("report.xhtml");
        assertTrue(v.reads.contains("value=Patient Report"), "title");
        assertTrue(v.reads.contains("value=Print Report"), "print button");
    }

    @Test
    void report1ShowsTheApprovedReport() throws Exception {
        assertReportShown("report1.xhtml");
    }

    @Test
    void ixShowsOnlyTheNoteWhenApprovalIsCancelled() throws Exception {
        assertOnlyNoteShown("ix.xhtml", false);
    }

    @Test
    void reportShowsOnlyTheNoteWhenApprovalIsCancelled() throws Exception {
        assertOnlyNoteShown("report.xhtml", false);
    }

    @Test
    void report1ShowsOnlyTheNoteWhenApprovalIsCancelled() throws Exception {
        assertOnlyNoteShown("report1.xhtml", false);
    }

    @Test
    void ixShowsOnlyTheNoteWhenApprovalIsNotSet() throws Exception {
        assertOnlyNoteShown("ix.xhtml", null);
    }

    @Test
    void reportShowsOnlyTheNoteWhenApprovalIsNotSet() throws Exception {
        assertOnlyNoteShown("report.xhtml", null);
    }

    @Test
    void report1ShowsOnlyTheNoteWhenApprovalIsNotSet() throws Exception {
        assertOnlyNoteShown("report1.xhtml", null);
    }

    @Test
    void pagesShowNoNoteAndNoReportWhenNoReportIsFound() throws Exception {
        for (String page : new String[]{"ix.xhtml", "report.xhtml", "report1.xhtml"}) {
            Visible v = visible(page, null);
            assertEquals(0, v.reports, page);
            // ix.xhtml has its own message component, the other two write the message in the page
            assertFalse(v.notes.contains("pending_approval_note"), page);
            assertTrue(v.notes.contains("invalid_report_link") || v.text.toString().contains("No Such Report Found"), page);
            assertEquals("[]", v.expressions.toString(), page);
        }
    }

    private static Visible assertReportShown(String page) throws Exception {
        Visible v = null;
        for (InvestigationReportType type : InvestigationReportType.values()) {
            v = visible(page, report(true, type));
            assertTrue(v.reports > 0, page + " " + type);
            assertEquals("[]", v.notes.toString(), page + " " + type);
        }
        return v;
    }

    private static void assertOnlyNoteShown(String page, Boolean approved) throws Exception {
        for (InvestigationReportType type : InvestigationReportType.values()) {
            Visible v = visible(page, report(approved, type));
            String state = page + " " + type;
            assertEquals("[pending_approval_note]", v.notes.toString(), state);
            assertEquals(0, v.reports, state);
            assertEquals("[]", v.expressions.toString(), state);
            assertEquals("", v.text.toString().trim(), state);
            assertFalse(v.reads.contains("value=Patient Report"), state);
            assertFalse(v.reads.contains("value=Print Report"), state);
        }
    }

    private static PatientReport report(Boolean approved, InvestigationReportType type) {
        Investigation item = new Investigation();
        item.setReportType(type);
        PatientReport r = new PatientReport();
        r.setItem(item);
        r.setApproved(approved);
        r.setPatientReportItemValues(new ArrayList<>());
        return r;
    }

    private static Visible visible(String page, PatientReport report) throws Exception {
        DocumentBuilderFactory f = DocumentBuilderFactory.newInstance();
        f.setNamespaceAware(true);
        f.setFeature("http://apache.org/xml/features/nonvalidating/load-external-dtd", false);
        Document d = f.newDocumentBuilder().parse(new File("src/main/webapp/requests/" + page));

        // Beside the composition, the page has only the parameters and the load action
        Element composition = (Element) d.getElementsByTagNameNS(FACELETS, "composition").item(0);
        assertEquals(1, d.getElementsByTagNameNS(FACELETS, "define").getLength(), page);
        assertEquals(1, d.getElementsByTagNameNS(JSF_CORE, "metadata").getLength(), page);
        Element metadata = (Element) d.getElementsByTagNameNS(JSF_CORE, "metadata").item(0);
        assertFalse(metadata.getTextContent().contains("#{"), page);
        for (Node n = metadata.getFirstChild(); n != null; n = n.getNextSibling()) {
            if (n instanceof Element) {
                Element e = (Element) n;
                String use = e.getAttribute("value") + e.getAttribute("action");
                assertTrue(use.matches("#\\{patientReportController\\.(encrypted\\w+|prepare\\w+\\(\\))}"), page + " " + use);
            }
        }

        ELProcessor el = new ELProcessor();
        el.defineBean("patientReportController", new Holder(report));
        Visible v = new Visible();
        walk(composition, el, v);
        return v;
    }

    private static void walk(Element e, ELProcessor el, Visible v) {
        String rendered = e.getAttribute("rendered");
        // A condition on other data (a loop variable, a setting) counts as shown
        if (rendered.contains("currentPatientReport")
                && !(boolean) el.getValue(rendered.substring(2, rendered.length() - 1), boolean.class)) {
            return;
        }
        String ns = String.valueOf(e.getNamespaceURI());
        if (ns.equals(NOTE)) {
            assertTrue(new File("src/main/webapp/resources/template/" + e.getLocalName() + ".xhtml").isFile(), e.getLocalName());
            v.notes.add(e.getLocalName());
        } else if (ns.startsWith(REPORT)) {
            v.reports++;
        }
        for (int i = 0; i < e.getAttributes().getLength(); i++) {
            Node a = e.getAttributes().item(i);
            v.reads.add(a.getNodeName() + "=" + a.getNodeValue());
            if (!a.getNodeName().equals("rendered") && a.getNodeValue().contains("#{")) {
                v.expressions.add(a.getNodeValue());
            }
        }
        for (Node n = e.getFirstChild(); n != null; n = n.getNextSibling()) {
            if (n instanceof Element) {
                walk((Element) n, el, v);
            } else if (n.getNodeType() == Node.TEXT_NODE || n.getNodeType() == Node.CDATA_SECTION_NODE) {
                v.text.append(n.getNodeValue());
                if (n.getNodeValue().contains("#{")) {
                    v.expressions.add(n.getNodeValue().trim());
                }
            }
        }
    }

    private static class Visible {

        final List<String> notes = new ArrayList<>();
        final List<String> reads = new ArrayList<>();
        final List<String> expressions = new ArrayList<>();
        final StringBuilder text = new StringBuilder();
        int reports;
    }

    public static class Holder {

        private final PatientReport currentPatientReport;

        public Holder(PatientReport currentPatientReport) {
            this.currentPatientReport = currentPatientReport;
        }

        public PatientReport getCurrentPatientReport() {
            return currentPatientReport;
        }
    }
}
