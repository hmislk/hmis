/*
 * Open Hospital Management Information System
 *
 * Dr M H B Ariyaratne
 * Acting Consultant (Health Informatics)
 * (94) 71 5812399
 * (94) 71 5812399
 */
package com.divudi.bean.common;

import com.divudi.core.entity.DoctorSpeciality;
import com.divudi.core.entity.Speciality;
import com.divudi.core.entity.Staff;
import com.divudi.core.facade.SpecialityFacade;
import com.divudi.core.facade.StaffFacade;
import java.io.Serializable;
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
import org.primefaces.model.DualListModel;
import com.divudi.core.util.JsfUtil;

/**
 *
 * @author Dr. M. H. B. Ariyaratne, MBBS, MSc, MD(Health Informatics) Acting
 * Consultant (Health Informatics)
 */
@Named
@SessionScoped
public class SpecialityController implements Serializable {

    @Inject
    SessionController sessionController;
    @EJB
    private SpecialityFacade ejbFacade;
    @EJB
    StaffFacade staffFacade;
    List<Speciality> selectedItems;
    private Speciality current;
    private List<Speciality> items = null;
    String selectText = "";

    DualListModel<Speciality> specialities;

    public String convertSpecialities() {
        List<Speciality> speNoDoc = specialities.getSource();
        List<Speciality> speDoc = specialities.getTarget();
        Map m;
        String jpql = "";

        for (Speciality s : speDoc) {
            if (!(s instanceof DoctorSpeciality)) {
                DoctorSpeciality ds = new DoctorSpeciality();
                ds.setCode(s.getCode());
                ds.setCreatedAt(new Date());
                ds.setCreater(getSessionController().getLoggedUser());
                ds.setDblValue(s.getDblValue());
                ds.setDescription(s.getDescription());
                ds.setName(s.getName());
                ds.setOrderNo(s.getOrderNo());
                ds.setParentCategory(s.getParentCategory());
                getFacade().create(ds);

                s.setRetired(true);
                s.setRetireComments("As a conversion");
                s.setRetiredAt(new Date());
                s.setRetirer(getSessionController().getLoggedUser());
                getFacade().edit(s);

                jpql = "select s from Staff s where s.speciality=:sp";
                m = new HashMap();
                m.put("sp", s);
                List<Staff> ss = getStaffFacade().findByJpql(jpql, m);
                for (Staff st : ss) {
                    st.setSpeciality(ds);
                    getStaffFacade().edit(st);
                }
            }
        }

        for (Speciality s : speNoDoc) {
            if ((s instanceof DoctorSpeciality)) {
                Speciality ds = new Speciality();
                ds.setCode(s.getCode());
                ds.setCreatedAt(new Date());
                ds.setCreater(getSessionController().getLoggedUser());
                ds.setDblValue(s.getDblValue());
                ds.setDescription(s.getDescription());
                ds.setName(s.getName());
                ds.setOrderNo(s.getOrderNo());
                ds.setParentCategory(s.getParentCategory());
                getFacade().create(ds);

                s.setRetired(true);
                s.setRetireComments("As a conversion");
                s.setRetiredAt(new Date());
                s.setRetirer(getSessionController().getLoggedUser());
                getFacade().edit(s);

                jpql = "select s from Staff s where s.speciality=:sp";
                m = new HashMap();
                m.put("sp", s);
                List<Staff> ss = getStaffFacade().findByJpql(jpql, m);
                for (Staff st : ss) {
                    st.setSpeciality(ds);
                    getStaffFacade().edit(st);
                }
            }
        }

        return toConvertSpecialities();
    }

    public String toConvertSpecialities() {
        List<Speciality> speNoDoc;
        List<Speciality> speDoc;
        String sql;
        Map m = new HashMap();
        m.put("sc", DoctorSpeciality.class);
        sql = "select s from Speciality s where s.retired=false and type(s) <>:sc order by s.name";
        speNoDoc = getFacade().findByJpql(sql, m);

        sql = "select s from Speciality s where s.retired=false and  type(s) =:sc order by s.name";
        speDoc = getFacade().findByJpql(sql, m);

        specialities = new DualListModel<>(speNoDoc, speDoc);

        return "admin_staff_convert_specialities";
    }

    public List<Speciality> completeSpeciality(String qry) {
        Map<String, Object> likeParams = new HashMap<>();
        likeParams.put("txt", "%" + qry.toUpperCase() + "%");
        selectedItems = getFacade().findByJpql("select c from Speciality c where c.retired=false and (c.name) like :txt order by c.name", likeParams);
        return selectedItems;
    }

    /**
     * Speciality names for text filters that search by name (e.g. the
     * Speciality filter of Inward Payments Due Search).
     */
    public List<String> completeSpecialityNames(String qry) {
        Map<String, Object> m = new HashMap<>();
        m.put("q", "%" + (qry == null ? "" : qry.trim().toUpperCase()) + "%");
        return getFacade().findStringListByJpql("select distinct c.name from Speciality c"
                + " where c.retired=false and (c.name) like :q order by c.name", m);
    }

    public List<Speciality> completeDoctorSpeciality(String qry) {
        Map m = new HashMap();
        m.put("class", DoctorSpeciality.class);
        m.put("qry", "%" + qry.toUpperCase() + "%");
        selectedItems = getFacade().findByJpql("select c from Speciality c where c.retired=false and type(c)=:class and (c.name) like :qry order by c.name", m);
        return selectedItems;
    }

    public List<Speciality> completeDoctorSpeciality() {
        return completeDoctorSpeciality("");
    }

    public Speciality findSpeciality(String name, boolean createNewIfNotExists) {
        String j;
        j = "select s "
                + " from Speciality s "
                + " where s.retired=:ret "
                + " and s.name=:name";
        Map m = new HashMap();
        m.put("ret", false);
        m.put("name", name);
        Speciality ds = getFacade().findFirstByJpql(j, m);
        if (ds == null && createNewIfNotExists) {
            ds = new Speciality();
            ds.setName(name);
            ds.setCreatedAt(new Date());
            ds.setCreater(sessionController.getLoggedUser());
            getFacade().create(ds);
        }
        return ds;
    }

    // Original method modified to accept a Long directly
    public Speciality findSpeciality(Long id) {
        if (id == null) {
            return null;
        }
        String jpql = "select s from Speciality s where s.retired=:ret and s.id=:id";
        Map<String, Object> params = new HashMap<>();
        params.put("ret", false);
        params.put("id", id);
        return getFacade().findFirstByJpql(jpql, params);
    }

    // Overloaded method to handle String input
    public Speciality findSpeciality(String idString) {
        if (idString == null || idString.trim().isEmpty()) {
            return null;
        }
        try {
            Long id = Long.parseLong(idString);
            return findSpeciality(id);
        } catch (NumberFormatException e) {
            return null;
        }
    }

    // Overloaded method to handle Integer input
    public Speciality findSpeciality(Integer id) {
        if (id == null) {
            return null;
        }
        return findSpeciality(Long.valueOf(id));
    }

    public List<Speciality> getSelectedItems() {
        if (selectText.trim().equals("")) {
            selectedItems = getFacade().findByJpql("select c from Speciality c where c.retired=false order by c.name");
        } else {
            Map<String, Object> likeParams = new HashMap<>();
            likeParams.put("txt", "%" + getSelectText().toUpperCase() + "%");
            selectedItems = getFacade().findByJpql("select c from Speciality c where c.retired=false and (c.name) like :txt order by c.name", likeParams);
        }

        return selectedItems;
    }

    public void prepareAdd() {
        current = new Speciality();
    }

    public void setSelectedItems(List<Speciality> selectedItems) {
        this.selectedItems = selectedItems;
    }

    public String getSelectText() {
        return selectText;
    }

    public void recreateModel() {
        items = null;
    }

    // Method to generate the Excel file and initiate the download
    public void downloadAsExcel() {
        getItems();
        try {
            // Create a new Excel workbook
            Workbook workbook = new XSSFWorkbook();
            Sheet sheet = workbook.createSheet("All Speciality Data");

            // Create a header row
            Row headerRow = sheet.createRow(0);
            headerRow.createCell(0).setCellValue("Speciality Name");
            headerRow.createCell(1).setCellValue("Income Name");
            // Add more columns as needed

            // Populate the data rows
            int rowNum = 1;
            for (Speciality speciality : items) {
                Row row = sheet.createRow(rowNum++);
                row.createCell(0).setCellValue(speciality.getName());
                row.createCell(1).setCellValue(speciality.getDescription());
            }

            // Set the response headers to initiate the download
            FacesContext context = FacesContext.getCurrentInstance();
            HttpServletResponse response = (HttpServletResponse) context.getExternalContext().getResponse();
            response.setContentType("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet");
            response.setHeader("Content-Disposition", "attachment; filename=\"all_speciality_data.xlsx\"");

            // Write the workbook to the response output stream
            workbook.write(response.getOutputStream());
            workbook.close();
            context.responseComplete();
        } catch (Exception e) {
            // Handle any exceptions
            e.printStackTrace();
        }
    }

    public void saveSelected() {

        if (getCurrent().getId() != null && getCurrent().getId() > 0) {
            getFacade().edit(current);
            JsfUtil.addSuccessMessage("Updated Successfully.");
        } else {
            current.setCreatedAt(new Date());
            current.setCreater(getSessionController().getLoggedUser());
            getFacade().create(current);
            JsfUtil.addSuccessMessage("Saved Successfully");
        }
        recreateModel();
        getItems();
    }

    public void setSelectText(String selectText) {
        this.selectText = selectText;
    }

    public SpecialityFacade getEjbFacade() {
        return ejbFacade;
    }

    public void setEjbFacade(SpecialityFacade ejbFacade) {
        this.ejbFacade = ejbFacade;
    }

    public SessionController getSessionController() {
        return sessionController;
    }

    public void setSessionController(SessionController sessionController) {
        this.sessionController = sessionController;
    }

    public SpecialityController() {
    }

    public Speciality getCurrent() {
        if (current == null) {
            current = new Speciality();
        }
        return current;
    }

    public void setCurrent(Speciality current) {
        this.current = current;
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
        getItems();
        current = null;
        getCurrent();
    }

    private SpecialityFacade getFacade() {
        return ejbFacade;
    }

    public List<Speciality> getItems() {
        if (items == null) {
            String temSql;
            temSql = "SELECT i FROM Speciality i where i.retired=false order by i.name";
            //////// // System.out.println("Sql for SpacilityController.getItems is " + temSql);
            items = getFacade().findByJpql(temSql);
        }
        return items;
    }

    public DualListModel<Speciality> getSpecialities() {
        return specialities;
    }

    public void setSpecialities(DualListModel<Speciality> specialities) {
        this.specialities = specialities;
    }

    public StaffFacade getStaffFacade() {
        return staffFacade;
    }

    @FacesConverter(forClass = Speciality.class)
    public static class SpecialityControllerConverter implements Converter {

        static final String NOT_SELECTED_MESSAGE = "Please select a speciality from the list.";

        @Override
        public Object getAsObject(FacesContext facesContext, UIComponent component, String value) {
            if (value == null || value.length() == 0) {
                return null;
            }

            // A speciality typed in an autocomplete but not picked from the list arrives
            // here as the typed text, not as an id. Report it as a conversion error, so
            // the page shows a message and the action does not run.
            if (!isNumeric(value)) {
                throw new ConverterException(new FacesMessage(FacesMessage.SEVERITY_ERROR, NOT_SELECTED_MESSAGE, null));
            }

            SpecialityController controller = (SpecialityController) facesContext.getApplication().getELResolver()
                    .getValue(facesContext.getELContext(), null, "specialityController");
            return controller.getEjbFacade().find(getKey(value));
        }

        java.lang.Long getKey(String value) {
            return Long.valueOf(value);
        }

        String getStringKey(java.lang.Long value) {
            return value.toString();
        }

        @Override
        public String getAsString(FacesContext facesContext, UIComponent component, Object object) {
            if (object == null) {
                return null;
            }
            if (object instanceof Speciality) {
                Speciality o = (Speciality) object;
                return getStringKey(o.getId());
            } else {
                throw new IllegalArgumentException("Object " + object + " is of type "
                        + object.getClass().getName() + "; expected type: " + Speciality.class.getName());
            }
        }

        private boolean isNumeric(String str) {
            try {
                Long.parseLong(str);
                return true;
            } catch (NumberFormatException e) {
                return false;
            }
        }
    }

}
