package com.divudi.bean.channel;

import com.divudi.bean.common.SessionController;
import com.divudi.core.data.OnlineBookingStatus;
import com.divudi.core.data.Title;
import com.divudi.core.data.reports.Report;
import com.divudi.core.entity.Institution;
import com.divudi.core.entity.UserPreference;
import com.divudi.core.entity.WebUser;
import com.divudi.core.facade.BillFacade;
import com.itextpdf.kernel.pdf.PdfDocument;
import com.itextpdf.kernel.pdf.PdfReader;
import com.itextpdf.kernel.pdf.canvas.parser.PdfTextExtractor;
import java.io.ByteArrayInputStream;
import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Date;
import java.util.List;
import java.util.Map;
import javax.persistence.TemporalType;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Regression test for #26941: Online Bookings Report must expose selected
 * agents (or "All agents" when none selected) for screen, print, and PDF headers.
 */
class OnlineBookingReportAgentHeaderTest {

    private ChannelReportTemplateController controller;
    private List<ChannelReportTemplateController.OnlineBookingDetialRow> stubRows;

    @BeforeEach
    void setUp() throws Exception {
        stubRows = new ArrayList<>();
        controller = new ChannelReportTemplateController();

        UserPreference preference = new UserPreference();
        preference.setLongDateFormat("dd MMM yyyy");
        preference.setLongDateTimeFormat("dd MMM yyyy hh:mm a");

        Institution hospital = new Institution();
        hospital.setName("Test Hospital");

        WebUser user = new WebUser();
        user.setName("Tester");
        user.setInstitution(hospital);

        controller.sessionController = new SessionController() {
            @Override
            public UserPreference getApplicationPreference() {
                return preference;
            }

            @Override
            public WebUser getLoggedUser() {
                return user;
            }
        };

        BillFacade stubBillFacade = new BillFacade() {
            @Override
            public List<?> findLightsByJpql(String jpql, Map<String, Object> parameters, TemporalType tt) {
                return new ArrayList<>(stubRows);
            }
        };
        Field billFacadeField = ChannelReportTemplateController.class.getDeclaredField("billFacade");
        billFacadeField.setAccessible(true);
        billFacadeField.set(controller, stubBillFacade);

        controller.setFromDate(new Date());
        controller.setToDate(new Date());
    }

    private ChannelReportTemplateController.OnlineBookingDetialRow sampleRow(String agentName) {
        Date now = new Date();
        return new ChannelReportTemplateController.OnlineBookingDetialRow(
                1L,
                "OB-001",
                now,
                "Morning Session",
                "Dr. Silva",
                Title.Dr,
                "Cardiology",
                "Pat One",
                "0771234567",
                agentName,
                false,
                false,
                false,
                OnlineBookingStatus.COMPLETED,
                1500.0,
                now);
    }

    private static String extractPdfText(byte[] pdfBytes) throws Exception {
        StringBuilder sb = new StringBuilder();
        try (PdfDocument pdfDoc = new PdfDocument(new PdfReader(new ByteArrayInputStream(pdfBytes)))) {
            for (int page = 1; page <= pdfDoc.getNumberOfPages(); page++) {
                sb.append(PdfTextExtractor.getTextFromPage(pdfDoc.getPage(page))).append('\n');
            }
        }
        return sb.toString();
    }

    @Test
    @DisplayName("Defaults to 'All agents' before and after Process when no agents are selected (#26941)")
    void selectedAgentsHeader_noSelection_showsAllAgentsInScreenPrintAndPdf() throws Exception {
        assertEquals("All agents", controller.getSelectedOnlineBookingAgentNamesText());

        stubRows.add(sampleRow("eChannelling"));
        controller.setSelectedOnlineBookingAgents(Collections.emptyList());
        controller.generateOnlineSessionBookingsReport();

        assertEquals("All agents", controller.getSelectedOnlineBookingAgentNamesText());
        assertEquals("All agents", controller.getFiltersForOnlineBookingCountReports().get("Agents"));

        Report.OnlineBookingCountReport report = controller.getOnlineBookingCountReport();
        String pdfText = extractPdfText(report.createPdfBytes());
        assertTrue(pdfText.contains("Agents"), "PDF filter info table must include Agents label");
        assertTrue(pdfText.contains("All agents"), "PDF filter info table must display 'All agents' when none selected");
    }

    @Test
    @DisplayName("Shows comma-separated selected agent names and snapshots selection across Process calls (#26941)")
    void selectedAgentsHeader_multipleSelected_showsSelectedNamesAndSnapshotsAtProcess() throws Exception {
        Institution agent1 = new Institution();
        agent1.setId(10L);
        agent1.setName("eChannelling");

        Institution agent2 = new Institution();
        agent2.setId(20L);
        agent2.setName("Doc990");

        stubRows.add(sampleRow("eChannelling"));
        controller.setSelectedOnlineBookingAgents(new ArrayList<>(Arrays.asList(agent1, agent2)));
        controller.generateOnlineSessionBookingsReport();

        // Changing selection before printing/exporting must keep the last processed snapshot
        controller.setSelectedOnlineBookingAgents(Collections.emptyList());

        assertEquals("eChannelling, Doc990", controller.getSelectedOnlineBookingAgentNamesText());
        assertEquals("eChannelling, Doc990", controller.getFiltersForOnlineBookingCountReports().get("Agents"));

        Report.OnlineBookingCountReport report = controller.getOnlineBookingCountReport();
        String pdfText = extractPdfText(report.createPdfBytes());
        assertTrue(pdfText.contains("eChannelling, Doc990"),
                "PDF header filter table must include processed selected agents");

        // Re-running Process with no agents selected and 0 rows clears prior snapshot cleanly
        stubRows.clear();
        controller.generateOnlineSessionBookingsReport();
        assertEquals("All agents", controller.getSelectedOnlineBookingAgentNamesText());
        assertEquals("All agents", controller.getOnlineBookingCountReport().getSearchCriteria().get("Agents"));
    }

    @Test
    @DisplayName("Excludes whitespace-only agent names and falls back to 'All agents' when no non-blank names remain (#26941)")
    void selectedAgentsHeader_whitespaceOnlyAndMixedNames_handlesBlankNamesCleanly() throws Exception {
        Institution blankAgent = new Institution();
        blankAgent.setId(30L);
        blankAgent.setName("   ");

        stubRows.add(sampleRow("eChannelling"));
        controller.setSelectedOnlineBookingAgents(Collections.singletonList(blankAgent));
        controller.generateOnlineSessionBookingsReport();

        assertEquals("All agents", controller.getSelectedOnlineBookingAgentNamesText());
        assertEquals("All agents", controller.getFiltersForOnlineBookingCountReports().get("Agents"));

        Institution validAgent = new Institution();
        validAgent.setId(40L);
        validAgent.setName("eChannelling");

        controller.setSelectedOnlineBookingAgents(Arrays.asList(blankAgent, validAgent));
        controller.generateOnlineSessionBookingsReport();

        assertEquals("eChannelling", controller.getSelectedOnlineBookingAgentNamesText());
        assertEquals("eChannelling", controller.getFiltersForOnlineBookingCountReports().get("Agents"));

        String pdfText = extractPdfText(controller.getOnlineBookingCountReport().createPdfBytes());
        assertTrue(pdfText.contains("eChannelling"));
        assertFalse(pdfText.contains(", eChannelling"),
                "Blank agent name must not introduce a leading comma separator in PDF output");
    }
}
