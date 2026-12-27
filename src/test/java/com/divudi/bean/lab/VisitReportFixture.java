package com.divudi.bean.lab;

import com.divudi.bean.RecordingFacesContext;
import com.divudi.bean.common.ConfigOptionApplicationController;
import com.divudi.bean.common.SessionController;
import com.divudi.bean.common.TransferController;
import com.divudi.bean.common.WebUserController;
import com.divudi.bean.hr.StaffController;
import com.divudi.core.data.InvestigationReportType;
import com.divudi.core.data.Sex;
import com.divudi.core.entity.AppEmail;
import com.divudi.core.entity.Bill;
import com.divudi.core.entity.BillItem;
import com.divudi.core.entity.Category;
import com.divudi.core.entity.Department;
import com.divudi.core.entity.Institution;
import com.divudi.core.entity.Patient;
import com.divudi.core.entity.PatientEncounter;
import com.divudi.core.entity.Person;
import com.divudi.core.entity.Sms;
import com.divudi.core.entity.WebUser;
import com.divudi.core.entity.lab.Investigation;
import com.divudi.core.entity.lab.PatientInvestigation;
import com.divudi.core.entity.lab.PatientReport;
import com.divudi.core.entity.lab.PatientReportItemValue;
import com.divudi.core.entity.lab.PatientSampleComponant;
import com.divudi.core.entity.lab.ReportFormat;
import com.divudi.core.facade.EmailFacade;
import com.divudi.core.facade.PatientFacade;
import com.divudi.core.facade.PatientInvestigationFacade;
import com.divudi.core.facade.PatientReportFacade;
import com.divudi.core.facade.PatientReportItemValueFacade;
import com.divudi.core.facade.SmsFacade;
import com.divudi.ejb.PatientReportBean;
import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.Date;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import javax.persistence.TemporalType;
import org.joda.time.LocalDate;

/**
 * A {@link PatientReportController} with fakes in place of the database, for
 * tests of investigations with and without a bill.
 */
public class VisitReportFixture {

    public final RecordingFacesContext faces = new RecordingFacesContext();
    public final List<PatientInvestigation> savedInvestigations = new ArrayList<>();
    public final List<PatientReport> savedReports = new ArrayList<>();
    /** Report id to the investigation in the report row, as last written. */
    public final Map<Long, PatientInvestigation> storedLinks = new HashMap<>();
    /** Ids of reports that were written again after the values were made. */
    public final Set<Long> editedReports = new HashSet<>();
    public final List<Sms> smses = new ArrayList<>();
    public final List<AppEmail> emails = new ArrayList<>();
    public final Set<String> optionsOn = new HashSet<>();
    public final Patient patient = new Patient();
    public final SessionController session;
    public final PatientReportController controller;
    public final PatientReportFacade reportFacade;
    public final PatientInvestigationFacade investigationFacade;
    public final PatientFacade patientFacade;
    /** The patients in the database, by id. */
    public final Map<Long, Patient> storedPatients = new HashMap<>();
    /** Ids of findings, investigations and reports that an edit wrote as retired. */
    public final Set<Long> retiredByEdit = new HashSet<>();
    /** Value rows of the open report: id, text, number, long text. */
    public final List<Object[]> storedValues = new ArrayList<>();
    /** Makes the edit that retires an investigation fail. */
    public boolean retireFails;
    /** Makes the step that adds the report values fail. */
    public boolean valuesFail;
    private long nextId = 1000L;

    public VisitReportFixture() throws Exception {
        Person person = new Person();
        person.setId(6L);
        person.setName("Test Person");
        person.setSex(Sex.Female);
        person.setDob(date(2000, 1, 10));
        patient.setId(5L);
        patient.setPerson(person);
        storedPatients.put(patient.getId(), patient);
        patientFacade = new PatientFacade() {
            @Override
            public Patient findWithoutCache(Object id) {
                return storedPatients.get((Long) id);
            }
        };

        final WebUser user = new WebUser();
        user.setId(7L);
        user.setDepartment(new Department());
        user.setInstitution(new Institution());
        session = new SessionController() {
            @Override
            public WebUser getLoggedUser() {
                return user;
            }

            @Override
            public Department getDepartment() {
                return user.getDepartment();
            }

            @Override
            public Institution getInstitution() {
                return user.getInstitution();
            }
        };

        reportFacade = new PatientReportFacade() {
            @Override
            public void create(PatientReport r) {
                r.setId(nextId++);
                savedReports.add(r);
                storedLinks.put(r.getId(), r.getPatientInvestigation());
            }

            @Override
            public void edit(PatientReport r) {
                storedLinks.put(r.getId(), r.getPatientInvestigation());
                editedReports.add(r.getId());
                if (r.isRetired()) {
                    retiredByEdit.add(r.getId());
                }
            }

            @Override
            public List<PatientReport> findByJpql(String jpql, Map<String, Object> parameters) {
                List<PatientReport> found = new ArrayList<>();
                for (PatientReport r : savedReports) {
                    if (!r.isRetired() && storedLinks.get(r.getId()) == parameters.get("pi")) {
                        found.add(r);
                    }
                }
                return found;
            }

            @Override
            public PatientReport findFirstByJpql(String jpql, Map<String, Object> parameters) {
                return null;
            }

            @Override
            public PatientReport findWithoutCache(Object id) {
                for (PatientReport r : savedReports) {
                    if (r.getId().equals(id)) {
                        return r;
                    }
                }
                return null;
            }
        };
        investigationFacade = new PatientInvestigationFacade() {
            @Override
            public void create(PatientInvestigation pi) {
                pi.setId(nextId++);
                savedInvestigations.add(pi);
            }

            @Override
            public void edit(PatientInvestigation pi) {
                if (pi.isRetired()) {
                    if (retireFails) {
                        throw new IllegalStateException("retire failed");
                    }
                    retiredByEdit.add(pi.getId());
                }
            }

            @Override
            public PatientInvestigation findWithoutCache(Object id) {
                for (PatientInvestigation pi : savedInvestigations) {
                    if (pi.getId().equals(id)) {
                        return pi;
                    }
                }
                return null;
            }
        };

        controller = new PatientReportController() {
            @Override
            public String generateQrCodeLink(PatientReport r) {
                return "link";
            }

            @Override
            public String generateQrCodeDetails(PatientReport r) {
                // the text of a billed test needs a web request
                return r.getPatientInvestigation().getBillItem() == null ? super.generateQrCodeDetails(r) : "details";
            }

            @Override
            public String smsBody(PatientReport r) {
                return "sms";
            }

            @Override
            public String emailBody(PatientReport r) {
                return "email";
            }

            @Override
            public String emailSubject(PatientReport r) {
                return "subject";
            }
        };
        set("ejbFacade", reportFacade);
        set("piFacade", investigationFacade);
        set("sessionController", session);
        set("patientFacade", patientFacade);
        set("pirivFacade", new PatientReportItemValueFacade() {
            @Override
            public List<Object[]> findObjectsArrayByJpql(String jpql, Map<String, Object> parameters, TemporalType tt) {
                return new ArrayList<>(storedValues);
            }

            @Override
            public void edit(PatientReportItemValue v) {
            }
        });
        set("smsFacade", new SmsFacade() {
            @Override
            public void create(Sms e) {
                smses.add(e);
            }

            @Override
            public List<Sms> findByJpql(String jpql, Map<String, Object> parameters, TemporalType tt) {
                return new ArrayList<>();
            }
        });
        set("emailFacade", new EmailFacade() {
            @Override
            public void create(AppEmail e) {
                emails.add(e);
            }
        });
        set("prBean", new PatientReportBean() {
            private void addValues() {
                if (valuesFail) {
                    throw new IllegalStateException("values failed");
                }
            }

            @Override
            public void addPatientReportItemValuesForReport(PatientReport r) {
                addValues();
            }

            @Override
            public void addPatientReportItemValuesForTemplateReport(PatientReport r) {
                addValues();
            }

            @Override
            public void addMicrobiologyNonAntibioticReportItemValuesForReport(PatientReport r) {
                addValues();
            }
        });
        set("commonReportItemController", new CommonReportItemController() {
            @Override
            public void setCategory(Category category) {
            }
        });
        set("reportFormatController", new ReportFormatController() {
            @Override
            public ReportFormat getValidReportFormat() {
                return new ReportFormat();
            }
        });
        set("patientInvestigationController", new PatientInvestigationController() {
            @Override
            public List<PatientSampleComponant> getPatientSampleComponentsByInvestigation(PatientInvestigation pi) {
                return new ArrayList<>();
            }
        });
        set("configOptionApplicationController", new ConfigOptionApplicationController() {
            @Override
            public Boolean getBooleanValueByKey(String key, boolean defaultValue) {
                return optionsOn.contains(key);
            }

            @Override
            public String getLongTextValueByKey(String key, String defaultValue) {
                return defaultValue;
            }
        });
        set("webUserController", new WebUserController() {
            @Override
            public boolean hasPrivilege(String privilege) {
                return true;
            }
        });
        set("staffController", new StaffController());
        set("transferController", new TransferController());
        set("laboratoryManagementController", new LaboratoryManagementController() {
            @Override
            public void addReportPrintHistory(Long reportID) {
            }
        });
    }

    /** Sets a field of the report controller. */
    public final void set(String name, Object value) throws Exception {
        set(PatientReportController.class, controller, name, value);
    }

    public static void set(Class<?> type, Object target, String name, Object value) throws Exception {
        Field f = type.getDeclaredField(name);
        f.setAccessible(true);
        f.set(target, value);
    }

    public static Date date(int year, int month, int day) {
        return new LocalDate(year, month, day).toDate();
    }

    public static Investigation investigation(InvestigationReportType type) {
        Investigation ix = new Investigation();
        ix.setId(50L);
        ix.setName("Test Investigation");
        ix.setReportType(type);
        return ix;
    }

    /** A saved investigation as the visit page makes it: no bill item. */
    public PatientInvestigation visitInvestigation(InvestigationReportType type, Date encounterDate) {
        PatientInvestigation pi = new PatientInvestigation();
        pi.setInvestigation(investigation(type));
        pi.setPatient(patient);
        pi.setCreatedAt(date(2024, 1, 11));
        if (encounterDate != null) {
            PatientEncounter visit = new PatientEncounter();
            visit.setId(20L);
            visit.setPatient(patient);
            visit.setEncounterDate(encounterDate);
            pi.setEncounter(visit);
        }
        investigationFacade.create(pi);
        return pi;
    }

    public PatientInvestigation billedInvestigation(InvestigationReportType type, Date billedAt) {
        PatientInvestigation pi = visitInvestigation(type, date(2015, 1, 11));
        Bill bill = new Bill();
        bill.setId(30L);
        bill.setPatient(patient);
        bill.setCreatedAt(billedAt);
        BillItem bi = new BillItem();
        bi.setId(31L);
        bi.setItem(pi.getInvestigation());
        bi.setBill(bill);
        pi.setBillItem(bi);
        return pi;
    }
}
