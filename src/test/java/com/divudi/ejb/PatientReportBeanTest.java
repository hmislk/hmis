package com.divudi.ejb;

import com.divudi.core.data.InvestigationItemType;
import com.divudi.core.data.InvestigationItemValueType;
import com.divudi.core.entity.lab.Antibiotic;
import com.divudi.core.entity.lab.Investigation;
import com.divudi.core.entity.lab.InvestigationItem;
import com.divudi.core.facade.InvestigationFacade;
import com.divudi.core.facade.InvestigationItemFacade;
import java.util.ArrayList;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Unit tests verifying that PatientReportBean builds antibiotic report values
 * without mutating the shared investigation master format (#25331).
 */
public class PatientReportBeanTest {

    private PatientReportBean patientReportBean;
    private StubInvestigationItemFacade stubIiFacade;
    private StubInvestigationFacade stubIxFacade;

    static class StubInvestigationItemFacade extends InvestigationItemFacade {
        InvestigationItem existingItem;
        InvestigationItem sharedItem;
        InvestigationItem createdItem;
        int createCount = 0;
        String sharedJpql;
        Map<String, Object> sharedParameters;

        @Override
        public InvestigationItem findFirstByJpql(String jpql, Map<String, Object> parameters) {
            if (!jpql.contains("ii.item is null")) {
                return existingItem;
            }
            sharedJpql = jpql;
            sharedParameters = parameters;
            // Like the database: the name filters only when the query uses it
            boolean otherName = sharedItem != null && jpql.contains("ii.name=:n")
                    && !parameters.get("n").equals(sharedItem.getName());
            return otherName ? null : sharedItem;
        }

        @Override
        public void create(InvestigationItem entity) {
            this.createdItem = entity;
            this.createCount++;
        }
    }

    static class StubInvestigationFacade extends InvestigationFacade {
        int editCount = 0;

        @Override
        public void edit(Investigation entity) {
            this.editCount++;
        }
    }

    @BeforeEach
    void setUp() {
        patientReportBean = new PatientReportBean();
        stubIiFacade = new StubInvestigationItemFacade();
        stubIxFacade = new StubInvestigationFacade();
        patientReportBean.iiFacade = stubIiFacade;
        patientReportBean.setIxFacade(stubIxFacade);
    }

    @Test
    void investigationItemForAntibiotic_whenNotFound_createsWithoutMutatingInvestigationMaster() {
        Antibiotic a = new Antibiotic();
        a.setName("Amoxicillin");

        Investigation ix = new Investigation();
        ix.setName("Culture and Sensitivity");

        InvestigationItem result = patientReportBean.investigationItemForAntibiotic(a, ix);

        assertNotNull(result);
        assertEquals("Amoxicillin", result.getName());
        // ReportItem.item cascades persist: a linked investigation could be inserted again
        assertNull(result.getItem(), "A new item must not be linked to the investigation");
        assertEquals(InvestigationItemType.Antibiotic, result.getIxItemType());
        assertEquals(InvestigationItemValueType.Varchar, result.getIxItemValueType());
        assertEquals("90%", result.getCssTop());
        assertEquals(1, stubIiFacade.createCount);
        assertSame(result, stubIiFacade.createdItem);

        // Crucial for #25331: must NOT mutate shared investigation master reportItems
        assertTrue(ix.getReportItems().isEmpty(), "Investigation reportItems must not be modified during report generation");
        assertEquals(0, stubIxFacade.editCount, "Investigation master must not be edited during report generation");
    }

    @Test
    void investigationItemForAntibiotic_whenFound_returnsExistingAndDoesNotCreateOrMutate() {
        Antibiotic a = new Antibiotic();
        a.setName("Ciprofloxacin");

        Investigation ix = new Investigation();
        ix.setName("Blood Culture");

        InvestigationItem existing = new InvestigationItem();
        existing.setName("Ciprofloxacin");
        existing.setItem(ix);
        stubIiFacade.existingItem = existing;

        InvestigationItem result = patientReportBean.investigationItemForAntibiotic(a, ix);

        assertSame(existing, result);
        assertEquals(0, stubIiFacade.createCount);
        assertEquals(0, stubIxFacade.editCount);
        assertTrue(ix.getReportItems().isEmpty());
    }

    @Test
    void investigationItemForAntibiotic_usesSharedItemWhenInvestigationHasNone() {
        Antibiotic a = new Antibiotic();
        a.setName("Amikacin");
        stubIiFacade.sharedItem = new InvestigationItem();
        stubIiFacade.sharedItem.setName("Amikacin");

        assertSame(stubIiFacade.sharedItem,
                patientReportBean.investigationItemForAntibiotic(a, new Investigation()));
        assertEquals(0, stubIiFacade.createCount);
        assertTrue(stubIiFacade.sharedJpql.contains("ii.name=:n"));
        assertTrue(stubIiFacade.sharedJpql.contains("ii.ixItemType=:iit"));
        assertTrue(stubIiFacade.sharedJpql.contains("ii.retired=false"));
        assertEquals("Amikacin", stubIiFacade.sharedParameters.get("n"));
        assertEquals(InvestigationItemType.Antibiotic, stubIiFacade.sharedParameters.get("iit"));
    }

    @Test
    void investigationItemForAntibiotic_doesNotUseSharedItemOfAnotherAntibiotic() {
        Antibiotic a = new Antibiotic();
        a.setName("Amikacin");
        stubIiFacade.sharedItem = new InvestigationItem();
        stubIiFacade.sharedItem.setName("Vancomycin");

        InvestigationItem result = patientReportBean.investigationItemForAntibiotic(a, new Investigation());

        assertEquals("Amikacin", result.getName());
        assertEquals(1, stubIiFacade.createCount);
    }

    @Test
    void investigationItemForOrganismComment_whenNotFound_createsItemWithoutInvestigation() {
        Investigation ix = new Investigation();

        InvestigationItem result = patientReportBean.investigationItemForOrganismComment(ix);

        assertEquals("Comment", result.getName());
        assertNull(result.getItem(), "A new item must not be linked to the investigation");
        assertEquals(InvestigationItemType.OrganismComment, result.getIxItemType());
        assertEquals(InvestigationItemValueType.Memo, result.getIxItemValueType());
        assertEquals(1, stubIiFacade.createCount);
        assertTrue(ix.getReportItems().isEmpty());
        assertEquals(0, stubIxFacade.editCount);
    }

    @Test
    void investigationItemForOrganismComment_usesInvestigationItemBeforeSharedItem() {
        stubIiFacade.existingItem = new InvestigationItem();
        stubIiFacade.sharedItem = new InvestigationItem();

        assertSame(stubIiFacade.existingItem,
                patientReportBean.investigationItemForOrganismComment(new Investigation()));
        assertEquals(0, stubIiFacade.createCount);
    }
}
