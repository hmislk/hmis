package com.divudi.bean.lab;

import com.divudi.bean.PagePrivilegeStubs;
import com.divudi.bean.RecordingFacesContext;
import com.divudi.core.data.InvestigationItemType;
import com.divudi.core.entity.Bill;
import com.divudi.core.entity.BillItem;
import com.divudi.core.entity.Patient;
import com.divudi.core.entity.Person;
import com.divudi.core.entity.lab.Investigation;
import com.divudi.core.entity.lab.InvestigationItem;
import com.divudi.core.entity.lab.PatientInvestigation;
import com.divudi.core.entity.lab.PatientReport;
import com.divudi.core.entity.lab.PatientReportItemValue;
import com.divudi.core.facade.PatientReportItemValueFacade;
import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Date;
import java.util.List;
import java.util.Map;
import java.util.Set;
import javax.persistence.TemporalType;
import org.joda.time.LocalDate;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/**
 * The Lab Analytics pages Test Results - Single (#27299) and Test Results
 * (#27300).
 */
public class PatientInvestigationControllerResultPagesTest {

    private final RecordingFacesContext faces = new RecordingFacesContext();
    private final List<String> queries = new ArrayList<>();
    private final PatientReportItemValue row = new PatientReportItemValue();
    private Map<String, Object> parameters;
    private TemporalType temporalType;
    private PatientInvestigationController controller;

    @BeforeEach
    void setUp() throws Exception {
        faces.install();
        controller = new PatientInvestigationController();
        controller.webUserController = PagePrivilegeStubs.loggedInWith(Set.of("LabAnalyticsTestResults", "LabAnalyticsTestResultsSingle"));
        set(controller, "patientReportItemValueFacade", new PatientReportItemValueFacade() {
            @Override
            public List<PatientReportItemValue> findByJpql(String jpql, Map<String, Object> m, TemporalType tt) {
                queries.add(jpql);
                parameters = m;
                temporalType = tt;
                return new ArrayList<>(Collections.singletonList(row));
            }
        });
    }

    @AfterEach
    void tearDown() {
        faces.uninstall();
    }

    private static void set(Object target, String name, Object value) throws Exception {
        Field f = target.getClass().getDeclaredField(name);
        f.setAccessible(true);
        f.set(target, value);
    }

    private static Date day(int year, int month, int day) {
        return new LocalDate(year, month, day).toDate();
    }

    private static InvestigationItem item(Long id, InvestigationItemType type) {
        InvestigationItem ii = new InvestigationItem();
        ii.setId(id);
        ii.setIxItemType(type);
        return ii;
    }

    private static Patient patient(Date dob) {
        Person person = new Person();
        person.setDob(dob);
        Patient p = new Patient();
        p.setPerson(person);
        return p;
    }

    private static PatientReportItemValue result(Patient p, Date billDate, Date reportCreatedAt) {
        PatientInvestigation pi = new PatientInvestigation();
        if (billDate != null) {
            Bill bill = new Bill();
            bill.setBillDate(billDate);
            BillItem bi = new BillItem();
            bi.setBill(bill);
            pi.setBillItem(bi);
        }
        PatientReport r = new PatientReport();
        r.setPatientInvestigation(pi);
        r.setCreatedAt(reportCreatedAt);
        PatientReportItemValue v = new PatientReportItemValue();
        v.setPatientReport(r);
        v.setPatient(p);
        return v;
    }

    @Test
    void eachPageNeedsItsOwnPrivilege() {
        controller.setCurrentInvestigationItem(item(7L, InvestigationItemType.Value));
        controller.setFromDate(day(2026, 1, 1));
        controller.setToDate(day(2026, 1, 31));
        controller.webUserController = PagePrivilegeStubs.loggedInWith(Set.of("LabAnalyticsTestResults"));
        controller.listPatientReportItemValuesForASingleSelectedTest();
        assertTrue(controller.getSelectedTestResults().isEmpty());
        controller.webUserController = PagePrivilegeStubs.loggedInWith(Set.of("LabAnalyticsTestResultsSingle"));
        controller.fillPatientReportItemValues();
        assertTrue(controller.getPatientReportItemValues().isEmpty());
        assertTrue(queries.isEmpty());
        assertEquals(Arrays.asList("You have no privilege for this page.", "You have no privilege for this page."), faces.messages);
    }

    @Test
    void listsTheApprovedResultsOfTheSelectedTest() {
        Date from = day(2026, 1, 1);
        Date to = day(2026, 1, 31);
        controller.setCurrentInvestigationItem(item(7L, InvestigationItemType.Value));
        controller.setFromDate(from);
        controller.setToDate(to);

        controller.listPatientReportItemValuesForASingleSelectedTest();

        assertEquals(Collections.singletonList(row), controller.getSelectedTestResults());
        assertEquals(1, queries.size());
        String jpql = queries.get(0);
        assertTrue(jpql.contains("v.patientReport.approved=:app"), jpql);
        assertTrue(jpql.contains("v.investigationItem.id = :iiId"), jpql);
        assertTrue(jpql.contains("v.patientReport.approveAt >= :fd"), jpql);
        assertTrue(jpql.contains("v.patientReport.approveAt <= :td"), jpql);
        assertEquals(true, parameters.get("app"));
        assertEquals(7L, parameters.get("iiId"));
        assertEquals(from, parameters.get("fd"));
        assertEquals(to, parameters.get("td"));
        assertEquals(InvestigationItemType.Value, parameters.get("vtv"));
        assertEquals(InvestigationItemType.Calculation, parameters.get("vtc"));
        assertEquals(TemporalType.TIMESTAMP, temporalType);
        assertTrue(faces.messages.isEmpty());
        assertNull(controller.getPatientReportItemValues(), "the list of the other page does not change");
    }

    @Test
    void theIdRangeOfTheOtherPageDoesNotLimitTheSelectedTest() {
        controller.setFromId(10L);
        controller.setToId(20L);
        controller.setCurrentInvestigationItem(item(7L, InvestigationItemType.Value));
        controller.setFromDate(day(2026, 1, 1));
        controller.setToDate(day(2026, 1, 31));

        controller.listPatientReportItemValuesForASingleSelectedTest();

        assertFalse(parameters.containsKey("fromId"));
        assertFalse(parameters.containsKey("toId"));
    }

    @Test
    void noSelectedTestGivesAMessageAndNoQueryAndClearsTheOldRows() {
        controller.setCurrentInvestigationItem(item(7L, InvestigationItemType.Value));
        controller.setFromDate(day(2026, 1, 1));
        controller.setToDate(day(2026, 1, 31));
        controller.listPatientReportItemValuesForASingleSelectedTest();
        queries.clear();

        controller.setCurrentInvestigationItem(null);
        controller.listPatientReportItemValuesForASingleSelectedTest();

        assertTrue(queries.isEmpty());
        assertEquals(1, faces.messages.size());
        assertTrue(controller.getSelectedTestResults().isEmpty());
    }

    @Test
    void aMissingDateGivesAMessageAndNoQuery() {
        controller.setCurrentInvestigationItem(item(7L, InvestigationItemType.Value));
        controller.setFromDate(null);
        controller.setToDate(day(2026, 1, 31));
        controller.listPatientReportItemValuesForASingleSelectedTest();
        controller.setFromDate(day(2026, 1, 1));
        controller.setToDate(null);
        controller.listPatientReportItemValuesForASingleSelectedTest();

        assertTrue(queries.isEmpty());
        assertEquals(2, faces.messages.size());
    }

    @Test
    void testResultsPageStillListsAllTests() {
        controller.fillPatientReportItemValues(10L, 20L, day(2026, 1, 1), day(2026, 1, 31));

        assertEquals(Collections.singletonList(row), controller.getPatientReportItemValues());
        assertFalse(queries.get(0).contains(":iiId"));
        assertFalse(parameters.containsKey("iiId"));
        assertEquals(10L, parameters.get("fromId"));
        assertEquals(20L, parameters.get("toId"));
        assertEquals(TemporalType.TIMESTAMP, temporalType);
    }

    @Test
    void ageIsTheAgeAtTheBillDate() {
        PatientReportItemValue v = result(patient(day(2000, 1, 1)), day(2020, 6, 15), day(2025, 6, 15));
        assertEquals("20 Years.", controller.ageOfResult(v));
        assertEquals(7471L, controller.ageInDaysOfResult(v));
    }

    @Test
    void ageIsTheAgeAtTheReportDateWhenThereIsNoBill() {
        PatientReportItemValue v = result(patient(day(2026, 1, 1)), null, day(2026, 1, 11));
        assertEquals("10 Days.", controller.ageOfResult(v));
        assertEquals(10L, controller.ageInDaysOfResult(v));

        v.getPatientReport().getPatientInvestigation().setBillItem(new BillItem());
        assertEquals("10 Days.", controller.ageOfResult(v));
    }

    @Test
    void eachRowOfTheSamePatientHasItsOwnAge() {
        Patient p = patient(day(2026, 1, 1));
        PatientReportItemValue first = result(p, day(2026, 1, 6), null);
        PatientReportItemValue second = result(p, day(2026, 1, 21), null);
        assertEquals("5 Days.", controller.ageOfResult(first));
        assertEquals("20 Days.", controller.ageOfResult(second));
        assertEquals(5L, controller.ageInDaysOfResult(first));
        assertEquals(20L, controller.ageInDaysOfResult(second));
    }

    @Test
    void noDateOfBirthGivesNoDays() {
        PatientReportItemValue v = result(patient(null), day(2026, 1, 6), null);
        assertEquals("Date of birth NOT recorded.", controller.ageOfResult(v));
        assertNull(controller.ageInDaysOfResult(v));
    }

    @Test
    void missingLinksGiveAnEmptyAge() {
        PatientReportItemValue noDates = result(patient(day(2026, 1, 1)), null, null);
        PatientReportItemValue noPatient = result(null, day(2026, 1, 6), null);
        for (PatientReportItemValue v : Arrays.asList(null, new PatientReportItemValue(), noDates, noPatient)) {
            assertEquals("", controller.ageOfResult(v));
            assertNull(controller.ageInDaysOfResult(v));
        }
        assertNull(controller.patientOfResult(null));
        assertNull(controller.patientOfResult(noPatient));
    }

    @Test
    void rowWithoutPatientUsesThePatientOfThePatientInvestigation() {
        Patient p = patient(day(2026, 1, 1));
        PatientReportItemValue v = result(null, day(2026, 1, 6), null);
        v.getPatientReport().getPatientInvestigation().setPatient(p);
        assertSame(p, controller.patientOfResult(v));
        assertEquals("5 Days.", controller.ageOfResult(v));
    }

    @Test
    void onlyItemsThatCanHaveAResultAreOffered() throws Exception {
        Investigation ix = new Investigation();
        ix.setId(1L);
        List<InvestigationItem> all = new ArrayList<>();
        long id = 10;
        for (InvestigationItemType type : InvestigationItemType.values()) {
            InvestigationItem ii = item(id++, type);
            ii.setItem(ix);
            all.add(ii);
        }
        InvestigationItemController items = new InvestigationItemController();
        set(items, "currentInvestigation", ix);
        items.setUserChangableItems(all);

        List<InvestigationItemType> types = new ArrayList<>();
        for (InvestigationItem ii : items.getItemsWithResult()) {
            types.add(ii.getIxItemType());
        }
        assertEquals(2, types.size());
        assertTrue(types.contains(InvestigationItemType.Value));
        assertTrue(types.contains(InvestigationItemType.Calculation));
        assertEquals(InvestigationItemType.values().length, items.getUserChangableItems().size());
    }

    @Test
    void noInvestigationOffersNoItems() {
        assertTrue(new InvestigationItemController().getItemsWithResult().isEmpty());
    }
}
