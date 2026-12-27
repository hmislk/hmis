/*
 * Open Hospital Management Information System
 *
 * Dr M H B Ariyaratne
 * Acting Consultant (Health Informatics)
 * (94) 71 5812399
 * (94) 71 5812399
 */
package com.divudi.bean.common;

import com.divudi.core.util.JsfUtil;
import com.divudi.core.data.Title;
import com.divudi.core.entity.Doctor;
import com.divudi.core.entity.Person;
import com.divudi.core.entity.Speciality;
import com.divudi.core.facade.DoctorFacade;
import com.divudi.core.facade.PersonFacade;
import com.divudi.service.AuditService;
import com.divudi.service.PersonService;
import java.io.Serializable;
import java.util.ArrayList;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import javax.ejb.EJB;
import javax.enterprise.context.SessionScoped;
import javax.faces.application.FacesMessage;
import javax.faces.component.UIComponent;
import javax.faces.context.FacesContext;
import javax.faces.convert.Converter;
import javax.faces.convert.ConverterException;
import javax.faces.convert.FacesConverter;
import javax.inject.Inject;
import javax.inject.Named;
import javax.servlet.http.HttpServletResponse;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;

/**
 *
 * @author Dr. M. H. B. Ariyaratne, MBBS, MSc, MD(Health Informatics) Acting
 * Consultant (Health Informatics)
 */
@Named
@SessionScoped
public class DoctorController implements Serializable {

    private static final long serialVersionUID = 1L;
    @Inject
    SessionController sessionController;
    @Inject
    SpecialityController specialityController;
    @EJB
    private DoctorFacade ejbFacade;
    @EJB
    private PersonFacade personFacade;
    @EJB
    private PersonService personService;
    @EJB
    private AuditService auditService;
    
    List<Doctor> selectedItems;
    private Doctor current;
    private List<Doctor> items = null;
    String selectText = "";
    List<Doctor> doctors;
    Speciality speciality;
    
    private Map<String, Object> initialPerson;


    public Doctor getDoctorsByName(String name) {
        String jpql = "select d "
                + " from Doctor d "
                + " where d.retired=:ret "
                + " and d.person.name=:name";
        Map m = new HashMap();
        m.put("ret", false);
        m.put("name", name);
        return getFacade().findFirstByJpql(jpql, m);
    }

    public List<Doctor> listDoctors(Speciality speciality) {
        List<Doctor> suggestions;
        String sql;
        sql = " select p "
                + " from Doctor p "
                + " where p.retired=false "
                + " order by p.person.name";
        HashMap hm = new HashMap();
        if (speciality != null) {
            sql += " and p.speciality=:spe ";
            hm.put("spe", speciality);
        }
        suggestions = getFacade().findByJpql(sql, hm);
        return suggestions;
    }

    public List<Doctor> completeDoctor(String query) {
        List<Doctor> suggestions;
        String sql;
        if (query == null) {
            suggestions = new ArrayList<>();
        } else {
            sql = " select p from Doctor p "
                    + " where p.retired=false "
                    + " and ((p.person.name) like :q or (p.code) like :q) "
                    + " order by p.person.name";
            HashMap hm = new HashMap();
            hm.put("q", "%" + query.toUpperCase() + "%");
            suggestions = getFacade().findByJpql(sql, hm,30);
        }
        return suggestions;
    }



    public void listDoctors() {
        Date startTime = new Date();

        String temSql;
        temSql = "SELECT d FROM Doctor d where d.retired=false ";
        doctors = getFacade().findByJpql(temSql);

    }

    public List<Doctor> getSelectedItems() {
        if (selectedItems == null) {
            selectedItems = new ArrayList<>();
        }
        return selectedItems;
    }

    public void changeStaff() {
        initialPerson = new HashMap<>();
        if (current.getPerson() != null) {            
            personService.personToAuditMap(initialPerson, current.getPerson());
        }
    }
    
    public String navigateToDoctorsIncludingConsultants() {
        fillDoctorsIncludingConsultants();
        return "/admin/staff/doctors_including_consultants?faces-redirect=true";
    }

    public String navigateToDoctorsExcludingConsultants() {
        fillDoctorsExcludingConsultants();
        return "/admin/staff/doctors_excluding_consultants?faces-redirect=true";
    }

    private void fillDoctorsIncludingConsultants() {
        String j;
        j = "select c "
                + " from Doctor c "
                + " where c.retired=:ret"
                + " order by c.person.name";
        Map m = new HashMap();
        m.put("ret", false);
        selectedItems = getFacade().findByJpql(j, m);
    }

    public void reloadDoctorsIncludingConsultants() {
        fillDoctorsIncludingConsultants();
    }

    public void reloadDoctorsExcludingConsultants() {
        fillDoctorsExcludingConsultants();
    }

    private void fillDoctorsExcludingConsultants() {
        String j;
        j = "select c "
                + "from Doctor c "
                + "where c.retired = :ret "
                + "and TYPE(c) != Consultant "
                + "order by c.person.name";
        Map<String, Object> m = new HashMap<>();
        m.put("ret", false);
        selectedItems = getFacade().findByJpql(j, m);
    }

    public List<Doctor> fillDoctorsIncludingConsultantsWithSpeciality(Speciality speciality) {
        String j;
        Map m = new HashMap();
        j = "select c "
                + " from Doctor c "
                + " where c.retired=:ret";
        if(speciality != null){
           j += " and c.speciality=:sp";
           m.put("sp", speciality);
        }
        j += " order by c.person.name";

        m.put("ret", false);
       List<Doctor> docList = getFacade().findByJpql(j, m);

       return docList;
    }
    
    // used in specialty/doctor wise income report
    public List<Doctor> fillDoctorsAndConsultants() {
        String j;
        j = "select c "
                + " from Doctor c "
                + " where c.retired=:ret"
                + " order by c.person.name";
        Map m = new HashMap();
        m.put("ret", false);
        List<Doctor> docList = getFacade().findByJpql(j, m);
        return docList;
    }

    public void prepareAdd() {
        current = new Doctor();
        specialityController.recreateModel();
    }

    // Method to generate the Excel file and initiate the download
    public void downloadAsExcel() {
        getItems();
        try {
            // Create a new Excel workbook
            Workbook workbook = new XSSFWorkbook();
            Sheet sheet = workbook.createSheet("Doctor Data");

            // Create a header row
            Row headerRow = sheet.createRow(0);
            headerRow.createCell(0).setCellValue("Name");
            headerRow.createCell(1).setCellValue("Phone");
            headerRow.createCell(2).setCellValue("Fax");
            headerRow.createCell(3).setCellValue("Mobile");
            headerRow.createCell(4).setCellValue("Address");
            headerRow.createCell(5).setCellValue("Code");
            headerRow.createCell(6).setCellValue("Speciality");
            headerRow.createCell(7).setCellValue("Registration");
            headerRow.createCell(8).setCellValue("Qualification");
            headerRow.createCell(9).setCellValue("Refering Charge");

            // Add more columns as needed
            // Populate the data rows
            int rowNum = 1;
            for (Doctor doctor : items) {
                Row row = sheet.createRow(rowNum++);
                Person person = doctor.getPerson();
                String name = person != null ? person.getNameWithTitle() : doctor.getName();
                row.createCell(0).setCellValue(name);
                row.createCell(1).setCellValue(person != null ? person.getPhone() : null);
                row.createCell(2).setCellValue(person != null ? person.getFax() : null);
                row.createCell(3).setCellValue(person != null ? person.getMobile() : null);
                row.createCell(4).setCellValue(person != null ? person.getAddress() : null);
                row.createCell(5).setCellValue(doctor.getCode());
                row.createCell(6).setCellValue(doctor.getSpeciality() != null ? doctor.getSpeciality().getName() : null);
                row.createCell(7).setCellValue(doctor.getRegistration());
                row.createCell(8).setCellValue(doctor.getQualification());
                row.createCell(9).setCellValue(doctor.getCharge());
            }

            // Set the response headers to initiate the download
            FacesContext context = FacesContext.getCurrentInstance();
            HttpServletResponse response = (HttpServletResponse) context.getExternalContext().getResponse();
            response.setContentType("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet");
            response.setHeader("Content-Disposition", "attachment; filename=\"doctor_data.xlsx\"");

            // Write the workbook to the response output stream
            workbook.write(response.getOutputStream());
            workbook.close();
            context.responseComplete();
        } catch (Exception e) {
            // Handle any exceptions
            e.printStackTrace();
        }
    }

    public void delete() {

        if (current != null) {
            current.setRetired(true);
            current.setRetiredAt(new Date());
            current.setRetirer(getSessionController().getLoggedUser());
            getFacade().edit(current);
            JsfUtil.addSuccessMessage("Deleted Successfully");
        } else {
            JsfUtil.addErrorMessage("Nothing to Delete");
        }
        recreateModel();
        //  getItems();
        current = null;
        getCurrent();
        fillDoctorsExcludingConsultants();
    }

    public void setSelectedItems(List<Doctor> selectedItems) {
        this.selectedItems = selectedItems;
    }

    public String getSelectText() {
        return selectText;
    }

    private void recreateModel() {
        items = null;
    }

    public Title[] getTitle() {
        return Title.values();
    }

    public void save(Doctor doc) {
        if (doc == null) {
            return;
        }
        if (doc.getPerson() == null) {
            return;
        }
        if (doc.getPerson().getName().trim().equals("")) {
            return;
        }
        if (doc.getSpeciality() == null) {
            return;
        }
        if (doc.getPerson().getId() == null || doc.getPerson().getId() == 0) {
            getPersonFacade().create(doc.getPerson());
        } else {
            getPersonFacade().edit(doc.getPerson());
        }
        if (doc.getId() != null && doc.getId() > 0) {
            getFacade().edit(doc);
        } else {
            doc.setCreatedAt(new Date());
            doc.setCreater(getSessionController().getLoggedUser());
            getFacade().create(doc);
        }
    }

    public void saveSelected() {
        if (current == null) {
            JsfUtil.addErrorMessage("Nothing to save");
            return;
        }
        if (current.getPerson() == null) {
            JsfUtil.addErrorMessage("Nothing to save");
            return;
        }
        if (current.getPerson().getName().trim().equals("")) {
            JsfUtil.addErrorMessage("Please enter a doctor name");
            return;
        }
        if (current.getSpeciality() == null) {
            JsfUtil.addErrorMessage("Please Select Speciality for Doctor");
            return;
        }
        
        // Prepare editedPersonMap for audit logging
        Map<String, Object> editedPerson = new HashMap<>();
        personService.personToAuditMap(editedPerson, current.getPerson());
        
        if (current.getPerson().getId() == null || current.getPerson().getId() == 0) {
            getPersonFacade().createAndFlush(current.getPerson());

            // Refresh the map now that the Person has been assigned an ID
            personService.personToAuditMap(editedPerson, current.getPerson());

            // Person created, log the creation event
            auditService.logAudit(null, editedPerson, sessionController.getLoggedUser(), "Person", "createPerson", current.getPerson().getId());
        } else {
            getPersonFacade().edit(current.getPerson());
            
            // Person edited, log the creation event
            auditService.logAudit(initialPerson, editedPerson, sessionController.getLoggedUser(), "Person", "updatePerson", current.getPerson().getId());
        }
        if (getCurrent().getId() != null && getCurrent().getId() > 0) {
            getFacade().edit(current);
            JsfUtil.addSuccessMessage("Updated Successfully.");
        } else {
            current.setCreatedAt(new Date());
            current.setCreater(getSessionController().getLoggedUser());
            getFacade().create(current);
            JsfUtil.addSuccessMessage("Saved Successfully");
        }
        current = new Doctor();
        recreateModel();
        initialPerson = null;
        
        // getItems();
        fillDoctorsExcludingConsultants();
    }

    public void setSelectText(String selectText) {
        this.selectText = selectText;
    }

    public DoctorFacade getEjbFacade() {
        return ejbFacade;
    }

    public void setEjbFacade(DoctorFacade ejbFacade) {
        this.ejbFacade = ejbFacade;
    }

    public SessionController getSessionController() {
        return sessionController;
    }

    public void setSessionController(SessionController sessionController) {
        this.sessionController = sessionController;
    }

    public DoctorController() {
    }

    public Doctor getCurrent() {
        if (current == null) {
            Person p = new Person();
            current = new Doctor();
            current.setPerson(p);
        }
        return current;
    }

    public void setCurrent(Doctor current) {
        this.current = current;
    }

    public List<Doctor> getDoctors() {
        return doctors;
    }

    public void setDoctors(List<Doctor> doctors) {
        this.doctors = doctors;
    }

    private DoctorFacade getFacade() {
        return ejbFacade;
    }

    public List<Doctor> getItems() {
        if (items == null) {
            String temSql;
            temSql = "SELECT i FROM Doctor i where i.retired=false ";
            items = getFacade().findByJpql(temSql);
        }
        return items;
    }

    public PersonFacade getPersonFacade() {
        return personFacade;
    }

    public void setPersonFacade(PersonFacade personFacade) {
        this.personFacade = personFacade;
    }

    public Speciality getSpeciality() {
        return speciality;
    }

    public void setSpeciality(Speciality speciality) {
        this.speciality = speciality;
    }

    public Doctor findDoctor(Long id) {
        return getFacade().find(id);
    }

    public Doctor findDoctor(Person person) {
        String jpql = "select d "
                + " from Staff d "
                + " where d.person = :person "
                + " and d.retired = :ret";

        Map<String, Object> m = new HashMap<>();
        m.put("person", person);
        m.put("ret", false);

        return getFacade().findFirstByJpql(jpql, m);
    }

    /**
     *
     */
    @FacesConverter(forClass = Doctor.class)
    public static class DoctorControllerConverter implements Converter {

        static final String NOT_SELECTED_MESSAGE = "Please select a doctor from the list.";

        @Override
        public Object getAsObject(FacesContext facesContext, UIComponent component, String value) {
            if (value == null || value.isEmpty()) {
                return null;
            }
            // A doctor name typed in an autocomplete but not picked from the list arrives
            // here as the typed text, not as an id. Report it as a conversion error, so
            // the page shows a message and the action does not run (#26562).
            Long key;
            try {
                key = getKey(value);
            } catch (NumberFormatException e) {
                throw new ConverterException(new FacesMessage(FacesMessage.SEVERITY_ERROR, NOT_SELECTED_MESSAGE, null));
            }
            DoctorController controller = (DoctorController) facesContext.getApplication().getELResolver().
                    getValue(facesContext.getELContext(), null, "doctorController");
            return controller.getEjbFacade().find(key);
        }

        java.lang.Long getKey(String value) {
            java.lang.Long key;
            key = Long.valueOf(value);
            return key;
        }

        String getStringKey(java.lang.Long value) {
            return String.valueOf(value);
        }

        @Override
        public String getAsString(FacesContext facesContext, UIComponent component, Object object) {
            if (object == null) {
                return null;
            }
            if (object instanceof Doctor) {
                Doctor o = (Doctor) object;
                return getStringKey(o.getId());
            } else {
                throw new IllegalArgumentException("object " + object + " is of type "
                        + object.getClass().getName() + "; expected type: " + Doctor.class.getName());
            }
        }
    }
}
