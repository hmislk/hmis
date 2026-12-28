package com.divudi.bean.clinical;

import com.divudi.core.entity.clinical.ClinicalFindingValue;
import java.io.InputStream;
import org.junit.jupiter.api.Test;
import org.primefaces.model.StreamedContent;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The Word document download on the OPD visit page must give the full file
 * each time the stream is read, not an empty stream on the second read.
 */
public class PatientEncounterWordDownloadTest {

    @Test
    void eachReadGivesTheFullDocument() throws Exception {
        ClinicalFindingValue doc = new ClinicalFindingValue();
        doc.setStringValue("Referral Letter");
        doc.setLobValue("<p>Dear Doctor,</p><p>Please see this patient.</p>");

        PatientEncounterController controller = new PatientEncounterController();
        controller.setEncounterReferral(doc);

        StreamedContent content = controller.downloadAsWordDocument();
        assertNotNull(content);

        byte[] first;
        try (InputStream in = content.getStream().get()) {
            first = in.readAllBytes();
        }
        byte[] second;
        try (InputStream in = content.getStream().get()) {
            second = in.readAllBytes();
        }

        assertTrue(first.length > 0, "first read must not be empty");
        assertArrayEquals(first, second, "second read must give the same document");
    }
}
