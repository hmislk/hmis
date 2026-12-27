package com.divudi.ws.lims;

import com.divudi.bean.common.DepartmentController;
import com.divudi.bean.common.DepartmentMachineController;
import com.divudi.bean.lab.MachineController;
import com.divudi.bean.lab.ReportFormatController;
import com.divudi.core.data.InvestigationItemType;
import com.divudi.core.data.Sex;
import com.divudi.core.data.lab.PatientInvestigationStatus;
import com.divudi.core.entity.Bill;
import com.divudi.core.entity.BillItem;
import com.divudi.core.entity.Department;
import com.divudi.core.entity.Institution;
import com.divudi.core.entity.Item;
import com.divudi.core.entity.Patient;
import com.divudi.core.entity.Person;
import com.divudi.core.entity.WebUser;
import com.divudi.core.entity.lab.DepartmentMachine;
import com.divudi.core.entity.lab.Investigation;
import com.divudi.core.entity.lab.InvestigationItem;
import com.divudi.core.entity.lab.Machine;
import com.divudi.core.entity.lab.PatientInvestigation;
import com.divudi.core.entity.lab.PatientReport;
import com.divudi.core.entity.lab.PatientReportItemValue;
import com.divudi.core.entity.lab.ReportFormat;
import com.divudi.core.entity.lab.PatientSample;
import com.divudi.core.entity.lab.PatientSampleComponant;
import com.divudi.core.facade.BillFacade;
import com.divudi.core.facade.ItemFacade;
import com.divudi.core.facade.PatientFacade;
import com.divudi.core.facade.PatientInvestigationFacade;
import com.divudi.core.facade.PatientReportFacade;
import com.divudi.core.facade.PatientReportItemValueFacade;
import com.divudi.core.facade.PatientSampleComponantFacade;
import com.divudi.core.facade.PatientSampleFacade;
import com.divudi.ejb.PatientReportBean;
import com.divudi.service.ApiUserAuthenticationService;
import com.divudi.service.lab.AnalyzerResultReceivingService;
import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Map;

/**
 * Fakes for the tests of the result receiving code. The facades keep what the
 * code saves in memory, and write each save to one shared log, so a test can
 * check the order of the calls. No database and no container.
 */
final class ResultTestKit {

    final List<String> log = new ArrayList<>();
    final List<PatientReport> storedReports = new ArrayList<>();
    final List<PatientInvestigation> editedInvestigations = new ArrayList<>();
    final List<Bill> editedBills = new ArrayList<>();
    final List<PatientReportItemValue> editedValues = new ArrayList<>();
    final List<Investigation> children = new ArrayList<>();
    long nextReportId = 500;

    final LimsMiddlewareController lims = new LimsMiddlewareController();
    final WebUser user = new WebUser();
    final Department department = new Department();
    final Institution institution = new Institution();
    final Patient patient = new Patient();
    final PatientSample sample = new PatientSample();
    final List<PatientSampleComponant> components = new ArrayList<>();
    final List<PatientInvestigation> investigations = new ArrayList<>();
    final FakeService service = new FakeService();
    boolean approvedExists;
    final ApiUserAuthenticationService auth = new ApiUserAuthenticationService() {
        @Override
        public WebUser authenticateMachine(String userName, String password, String clientIp) {
            return "mwsim".equals(userName) && "secret".equals(password) ? user : null;
        }
    };

    ResultTestKit() {
        department.setId(3L);
        department.setName("MWSIM lab");
        institution.setId(2L);
        institution.setName("MWSIM hospital");
        department.setInstitution(institution);
        user.setId(11L);
        user.setName("mwsim");
        user.setDepartment(department);
        user.setInstitution(institution);
        Person person = new Person();
        person.setName("MWSIM Patient");
        person.setSex(Sex.Male);
        person.setDob(new Date(0L));
        patient.setId(40L);
        patient.setPerson(person);
        sample.setId(100L);

        set(lims, "patientSampleFacade", new PatientSampleFacade() {
            @Override
            public PatientSample find(Object id) {
                return sample.getId().equals(id) ? sample : null;
            }

            @Override
            public PatientSample findFirstByJpql(String jpql, Map<String, Object> parameters) {
                return null;
            }
        });
        set(lims, "patientSampleComponantFacade", new PatientSampleComponantFacade() {
            @Override
            public List<PatientSampleComponant> findByJpql(String jpql, Map<String, Object> parameters) {
                return components;
            }
        });
        set(lims, "patientInvestigationFacade", new PatientInvestigationFacade() {
            @Override
            public void edit(PatientInvestigation entity) {
                log.add("edit investigation " + entity.getId());
                editedInvestigations.add(entity);
            }
        });
        set(lims, "billFacade", new BillFacade() {
            @Override
            public void edit(Bill entity) {
                log.add("edit bill");
                editedBills.add(entity);
            }
        });
        set(lims, "prFacade", new PatientReportFacade() {
            @Override
            public void create(PatientReport entity) {
                log.add("create report");
                entity.setId(nextReportId++);
                storedReports.add(entity);
            }

            @Override
            public void edit(PatientReport entity) {
                log.add("edit report " + entity.getId());
            }

            @Override
            public PatientReport findFirstByJpql(String jpql, Map<String, Object> parameters) {
                return newestUnapproved((PatientInvestigation) parameters.get("pi"), null);
            }
        });
        set(lims, "patientReportItemValueFacade", new PatientReportItemValueFacade() {
            @Override
            public void create(PatientReportItemValue entity) {
                log.add("create value");
                editedValues.add(entity);
            }

            @Override
            public void edit(PatientReportItemValue entity) {
                log.add("edit value");
                editedValues.add(entity);
            }
        });
        set(lims, "itemFacade", new ItemFacade() {
            @Override
            public List<Item> findByJpql(String jpql, Map<String, Object> parameters) {
                return new ArrayList<Item>(children);
            }
        });
        set(lims, "patientFacade", new PatientFacade() {
            @Override
            public Patient findWithoutCache(Object id) {
                return patient;
            }
        });
        set(lims, "reportFormatController", new ReportFormatController() {
            @Override
            public ReportFormat getValidReportFormat() {
                return new ReportFormat();
            }
        });
        set(lims, "prBean", new PatientReportBean() {
            @Override
            public void addPatientReportItemValuesForReport(PatientReport r) {
                log.add("default values");
                Investigation ix = (Investigation) r.getItem();
                for (InvestigationItem ii : ix.getReportItems()) {
                    if (ii.getIxItemType() == InvestigationItemType.Value
                            || ii.getIxItemType() == InvestigationItemType.ReportImage) {
                        PatientReportItemValue v = new PatientReportItemValue();
                        v.setInvestigationItem(ii);
                        v.setPatientReport(r);
                        r.getPatientReportItemValues().add(v);
                    }
                }
            }
        });
        set(lims, "apiUserAuthenticationService", auth);
        // the lock service is set only when the receiving code has the field
        set(lims, "resultService", service, true);
    }

    PatientReport newestUnapproved(PatientInvestigation pi, Item item) {
        PatientReport found = null;
        for (PatientReport r : storedReports) {
            if (pi.equals(r.getPatientInvestigation()) && !r.isRetired()
                    && !Boolean.TRUE.equals(r.getApproved())
                    && (item == null || item.equals(r.getItem()))) {
                found = r;
            }
        }
        return found;
    }

    /**
     * Replaces the database reads of the lock service.
     */
    class FakeService extends AnalyzerResultReceivingService {

        int lockCalls;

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
            return newestUnapproved(pi, item);
        }

        @Override
        protected PatientReport fetchUnsavedReport(PatientInvestigation pi) {
            PatientReport found = null;
            for (PatientReport r : storedReports) {
                if (pi.equals(r.getPatientInvestigation()) && !r.isRetired()
                        && !Boolean.TRUE.equals(r.getDataEntered())) {
                    found = r;
                }
            }
            return found;
        }

        @Override
        protected boolean fetchHasApprovedReport(PatientInvestigation pi) {
            return approvedExists;
        }
    }

    /**
     * One investigation of the sample, with one report item for the test code.
     */
    PatientInvestigation addInvestigation(long id, String name, String... codes) {
        Investigation ix = new Investigation();
        ix.setId(1000L + id);
        ix.setName(name);
        for (String code : codes) {
            Item test = new Item();
            test.setCode(code);
            InvestigationItem ii = new InvestigationItem();
            ii.setId(2000L + id * 10 + ix.getReportItems().size());
            ii.setIxItemType(InvestigationItemType.Value);
            ii.setTest(test);
            ii.setResultCode(code);
            ii.setItem(ix);
            ix.getReportItems().add(ii);
        }
        PatientInvestigation pi = new PatientInvestigation();
        pi.setId(id);
        pi.setInvestigation(ix);
        pi.setPatient(patient);
        pi.setStatus(PatientInvestigationStatus.SAMPLE_ACCEPTED);
        Bill bill = new Bill();
        bill.setStatus(PatientInvestigationStatus.SAMPLE_ACCEPTED);
        bill.setPatient(patient);
        bill.setCreatedAt(new Date());
        BillItem bi = new BillItem();
        bi.setBill(bill);
        pi.setBillItem(bi);
        PatientSampleComponant psc = new PatientSampleComponant();
        psc.setPatientSample(sample);
        psc.setPatientInvestigation(pi);
        components.add(psc);
        investigations.add(pi);
        return pi;
    }

    PatientReport existingReport(PatientInvestigation pi) {
        PatientReport r = new PatientReport();
        r.setId(nextReportId++);
        r.setPatientInvestigation(pi);
        r.setItem(pi.getInvestigation());
        for (InvestigationItem ii : pi.getInvestigation().getReportItems()) {
            PatientReportItemValue v = new PatientReportItemValue();
            v.setInvestigationItem(ii);
            v.setPatientReport(r);
            r.getPatientReportItemValues().add(v);
        }
        storedReports.add(r);
        return r;
    }

    static PatientReportItemValue valueOf(PatientReport r, String code) {
        for (PatientReportItemValue v : r.getPatientReportItemValues()) {
            if (code.equals(v.getInvestigationItem().getResultCode())) {
                return v;
            }
        }
        return null;
    }

    /**
     * Sets a field of an object by name, also a private one.
     */
    static void set(Object target, String name, Object value) {
        set(target, name, value, false);
    }

    static void set(Object target, String name, Object value, boolean onlyWhenPresent) {
        Class<?> c = target.getClass();
        while (c != null) {
            try {
                Field f = c.getDeclaredField(name);
                f.setAccessible(true);
                f.set(target, value);
                return;
            } catch (NoSuchFieldException e) {
                c = c.getSuperclass();
            } catch (IllegalAccessException e) {
                throw new IllegalStateException(e);
            }
        }
        if (!onlyWhenPresent) {
            throw new IllegalArgumentException("No field " + name);
        }
    }
}
