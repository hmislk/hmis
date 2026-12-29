package com.divudi.bean.common;

import com.divudi.bean.RecordingFacesContext;
import com.divudi.core.entity.Institution;
import com.divudi.core.entity.lab.PatientInvestigation;
import com.divudi.core.facade.PatientInvestigationFacade;
import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import javax.persistence.TemporalType;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The search of Courier > Patient Sample Status. The database layer refuses a query when a parameter is set that the
 * query does not have (#27395).
 */
class SearchControllerCourierSampleStatusTest {

    private static final Pattern PARAMETER = Pattern.compile(":(\\w+)");

    private RecordingFacesContext context;
    private RecordingFacade facade;
    private SessionController session;
    private SearchController controller;

    private static class RecordingFacade extends PatientInvestigationFacade {

        private String jpql;
        private Map<String, Object> parameters;

        @Override
        public List<PatientInvestigation> findByJpql(String jpql, Map<String, Object> parameters, TemporalType tt, int maxRecords) {
            this.jpql = jpql;
            this.parameters = parameters;
            return new ArrayList<>();
        }
    }

    @BeforeEach
    void setUp() throws Exception {
        context = new RecordingFacesContext();
        context.install();
        facade = new RecordingFacade();
        session = new SessionController();
        controller = new SearchController();
        set("patientInvestigationFacade", facade);
        set("sessionController", session);
    }

    @AfterEach
    void tearDown() {
        context.uninstall();
    }

    private void set(String name, Object value) throws Exception {
        Field field = SearchController.class.getDeclaredField(name);
        field.setAccessible(true);
        field.set(controller, value);
    }

    private void assertEveryParameterIsInTheQuery() {
        Set<String> inQuery = new TreeSet<>();
        Matcher matcher = PARAMETER.matcher(facade.jpql);
        while (matcher.find()) {
            inQuery.add(matcher.group(1));
        }
        assertEquals(inQuery, new TreeSet<>(facade.parameters.keySet()));
    }

    @Test
    void searchOfAllCollectingCentresSetsOnlyParametersOfTheQuery() {
        List<Institution> centres = Collections.singletonList(new Institution());
        session.setLoggableCollectingCentres(centres);
        controller.fillCollectingCentreCourierPatientInvestigations();
        assertEveryParameterIsInTheQuery();
        assertEquals(centres, facade.parameters.get("ccs"));
    }

    @Test
    void searchWithEveryBoxFilledSetsOnlyParametersOfTheQuery() {
        Institution centre = new Institution();
        controller.setInstitution(centre);
        controller.getSearchKeyword().setPatientName("a");
        controller.getSearchKeyword().setBillNo("b");
        controller.getSearchKeyword().setPatientPhone("c");
        controller.getSearchKeyword().setItemName("d");
        controller.fillCollectingCentreCourierPatientInvestigations();
        assertEveryParameterIsInTheQuery();
        assertEquals(7, facade.parameters.size());
        assertEquals(centre, facade.parameters.get("cc"));
    }

    @Test
    void userWithNoCollectingCentreGetsAMessageAndAnEmptyList() {
        for (List<Institution> none : Arrays.<List<Institution>>asList(null, new ArrayList<>())) {
            context.messages.clear();
            session.setLoggableCollectingCentres(none);
            controller.fillCollectingCentreCourierPatientInvestigations();
            assertNull(facade.jpql);
            assertTrue(controller.getPatientInvestigations().isEmpty());
            assertFalse(context.messages.isEmpty());
        }
    }
}
