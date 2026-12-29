/*
 * Open Hospital Management Information System
 *
 * Dr M H B Ariyaratne
 * Acting Consultant (Health Informatics)
 * (94) 71 5812399
 * (94) 71 5812399
 */
package com.divudi.bean.hr;

import com.divudi.bean.common.RequestController;
import com.divudi.core.util.JsfUtil;
import com.divudi.bean.lab.PatientReportController;
import com.divudi.core.entity.Staff;
import com.divudi.core.entity.lab.PatientReport;
import com.divudi.core.facade.StaffFacade;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.Serializable;
import javax.ejb.EJB;
import javax.enterprise.context.RequestScoped;
import javax.faces.context.FacesContext;
import javax.inject.Inject;
import javax.inject.Named;
import org.apache.commons.io.IOUtils;
import org.primefaces.model.DefaultStreamedContent;
import org.primefaces.model.StreamedContent;
import org.primefaces.model.file.UploadedFile;

/**
 *
 * @author Dr. M. H. B. Ariyaratne, MBBS, MSc, MD(Health Informatics) Acting
 * Consultant (Health Informatics)
 */
@Named
@RequestScoped
public class StaffImageController implements Serializable {

    @EJB
    StaffFacade staffFacade;

    @Inject
    StaffController staffController;
    @Inject

    private PatientReportController patientReportController;
    StreamedContent scCircular;
    StreamedContent scCircularById;
    private UploadedFile file;
    private Long staffIdOfPage;
    private static final long serialVersionUID = 1L;
    private String viewImageType;

    public StaffFacade getStaffFacade() {
        return staffFacade;
    }

    public void setStaffFacade(StaffFacade staffFacade) {
        this.staffFacade = staffFacade;
    }

    public StaffController getStaffController() {
        return staffController;
    }

    public void setStaffController(StaffController staffController) {
        this.staffController = staffController;
    }

    public UploadedFile getFile() {
        return file;
    }

    public void setFile(UploadedFile file) {
        this.file = file;
    }

    public String uploadSignature() {
        if (file == null || "".equals(file.getFileName())) {
            JsfUtil.addErrorMessage("Please select an image");
            return "";
        }
        Staff staff = getStaffController().getCurrent();
        if (staff.getId() == null || staff.getId() == 0) {
            JsfUtil.addErrorMessage("Please select staff member");
            return "";
        }
        byte[] image;
        try (InputStream in = file.getInputStream()) {
            image = IOUtils.toByteArray(in);
        } catch (IOException e) {
            JsfUtil.addErrorMessage("The signature was not saved. Please select the file again.");
            return "";
        }
        String type = file.getContentType();
        if (image.length == 0 || type == null || !type.startsWith("image/")) {
            JsfUtil.addErrorMessage("The signature was not saved. The file is empty or is not an image.");
            return "";
        }
        staff.setFileName(file.getFileName());
        staff.setFileType(type);
        staff.setBaImage(image);
        getStaffFacade().edit(staff);
        JsfUtil.addSuccessMessage("Signature saved for " + nameOf(staff) + ".");
        return "";
    }

    public void removeSignature() {
        Staff staff = getStaffController().getCurrent();
        if (staff.getId() == null) {
            JsfUtil.addErrorMessage("Please select staff member");
            return;
        }
        if (!staff.getId().equals(staffIdOfPage)) {
            JsfUtil.addErrorMessage("Nothing was removed. This page was opened for another staff member. This page now shows "
                    + nameOf(staff) + ".");
            return;
        }
        staff.setRetireComments(null);
        staff.setFileName(null);
        staff.setFileType(null);
        staff.setBaImage(null);
        getStaffFacade().edit(staff);
        JsfUtil.addSuccessMessage("Signature removed for " + nameOf(staff) + ".");
    }

    private static String nameOf(Staff staff) {
        return staff.getPerson() == null ? "" : staff.getPerson().getNameWithTitle();
    }

    /** Remove sends the id of the staff member. */
    public Long getStaffIdOfPage() {
        return getStaffController().getCurrent().getId();
    }

    public void setStaffIdOfPage(Long staffIdOfPage) {
        this.staffIdOfPage = staffIdOfPage;
    }

    public StreamedContent getSignatureById() {
        //System.err.println("Get Sigature By Id");
        FacesContext context = FacesContext.getCurrentInstance();
        if (context.getRenderResponse()) {
            //System.err.println("Contex Response");
            // So, we're rendering the view. Return a stub StreamedContent so that it will generate right URL.
            return new DefaultStreamedContent();
        } else {
            // So, browser is requesting the image. Get ID value from actual request param.
            String id = context.getExternalContext().getRequestParameterMap().get("id");
            //System.err.println("Staff Id " + id);
            Long l;
            try {
                l = Long.valueOf(id);
            } catch (NumberFormatException e) {
                l = 0l;
            }
            Staff temImg = getStaffFacade().find(l);
            if (temImg != null) {
                //System.err.println("Img 1 " + temImg);
                byte[] imgArr = null;
                try {
                    imgArr = temImg.getBaImage();
                } catch (Exception e) {
                    //System.err.println("Try  " + e.getMessage());
                    return new DefaultStreamedContent();
                }

                InputStream targetStream = new ByteArrayInputStream(temImg.getBaImage());
                StreamedContent str = DefaultStreamedContent.builder().contentType(temImg.getFileType()).name(temImg.getFileName()).stream(() -> targetStream).build();

                //System.err.println("Stream " + str);
                return str;
            } else {
                return new DefaultStreamedContent();
            }
        }
    }

    public StreamedContent getSignatureFromStaffController() {
        FacesContext context = FacesContext.getCurrentInstance();
        if (context.getRenderResponse()) {
            //System.err.println("Contex Response");
            // So, we're rendering the view. Return a stub StreamedContent so that it will generate right URL.
            return new DefaultStreamedContent();
        } else {
            Staff temImg = getStaffController().getCurrent();
            if (temImg != null && temImg.getBaImage() != null) {
                byte[] imgArr = null;
                try {
                    imgArr = temImg.getBaImage();
                } catch (Exception e) {
                    return new DefaultStreamedContent();
                }

                InputStream targetStream = new ByteArrayInputStream(temImg.getBaImage());
                StreamedContent str = DefaultStreamedContent.builder().contentType(temImg.getFileType()).name(temImg.getFileName()).stream(() -> targetStream).build();

                //System.err.println("Stream " + str);
                return str;
            } else {
                return new DefaultStreamedContent();
            }
        }
    }
    
    public StreamedContent getSignatureFromPatientReport() {
        FacesContext context = FacesContext.getCurrentInstance();
        if (context.getRenderResponse()) {
            //System.err.println("Contex Response");
            // So, we're rendering the view. Return a stub StreamedContent so that it will generate right URL.
            return new DefaultStreamedContent();
        } else {
            if (patientReportController == null) {
            }
            if (patientReportController.getCurrentPatientReport() == null) {
            }
            if (patientReportController.getCurrentPatientReport().getApproveUser() == null) {
            }
            if (patientReportController.getCurrentPatientReport().getApproveUser().getStaff() == null) {
            }
            Staff temImg = patientReportController.getCurrentPatientReport().getApproveUser().getStaff();
            if (temImg != null) {
                temImg = staffFacade.findWithoutCache(temImg.getId());
                byte[] imgArr = null;
                try {
                    imgArr = temImg.getBaImage();
                } catch (Exception e) {
                    return new DefaultStreamedContent();
                }
                InputStream targetStream = new ByteArrayInputStream(temImg.getBaImage());
                StreamedContent str = DefaultStreamedContent.builder().contentType(temImg.getFileType()).name(temImg.getFileName()).stream(() -> targetStream).build();
                return str;
            } else {
                return new DefaultStreamedContent();
            }
        }
    }
    
    @Inject
    RequestController requestController;

    public StreamedContent getSignatureFromRequestApproval() {
        FacesContext context = FacesContext.getCurrentInstance();
        if (context.getRenderResponse()) {
            //System.err.println("Contex Response");
            // So, we're rendering the view. Return a stub StreamedContent so that it will generate right URL.
            return new DefaultStreamedContent();
        } else {
            if (requestController == null || requestController.getCurrentRequest() == null || requestController.getCurrentRequest().getApprovedBy() == null || requestController.getCurrentRequest().getApprovedBy().getStaff() == null) {
                return new DefaultStreamedContent();
            }
            
            Staff temImg = requestController.getCurrentRequest().getApprovedBy().getStaff();
            if (temImg != null) {
                temImg = staffController.findStaffById(temImg.getId());
                byte[] imgArr = null;
                try {
                    imgArr = temImg.getBaImage();
                } catch (Exception e) {
                    return new DefaultStreamedContent();
                }
                InputStream targetStream = new ByteArrayInputStream(temImg.getBaImage());
                StreamedContent str = DefaultStreamedContent.builder().contentType(temImg.getFileType()).name(temImg.getFileName()).stream(() -> targetStream).build();
                return str;
            } else {
                return new DefaultStreamedContent();
            }
        }
    }

    public StreamedContent getSignatureForPatientReport(PatientReport paramPatientReport) {
        if (paramPatientReport == null) {
            return null;
        }
        if (paramPatientReport.getApproveUser() == null) {
        }
        if (paramPatientReport.getApproveUser().getStaff() == null) {
        }
        if (patientReportController == null) {
        }
        if (patientReportController.getCurrentPatientReport() == null) {
        }
        Staff temImg = paramPatientReport.getApproveUser().getStaff();
        if (temImg != null) {
            temImg = staffController.findStaffById(temImg.getId());
            byte[] imgArr = null;
            try {
                imgArr = temImg.getBaImage();
            } catch (Exception e) {
                return new DefaultStreamedContent();
            }
            InputStream targetStream = new ByteArrayInputStream(temImg.getBaImage());
            StreamedContent str = DefaultStreamedContent.builder().contentType(temImg.getFileType()).name(temImg.getFileName()).stream(() -> targetStream).build();
            return str;
        } else {
            return new DefaultStreamedContent();
        }

    }

    public StreamedContent displaySignature(Long stfId) {
        FacesContext context = FacesContext.getCurrentInstance();
        if (context.getRenderResponse()) {
            return new DefaultStreamedContent();
        }
        if (stfId == null) {
            return new DefaultStreamedContent();
        }

        Staff temStaff = getStaffFacade().findFirstByJpql("select s from Staff s where s.baImage != null and s.id = " + stfId);

        //////System.out.println("Printing");
        if (temStaff == null) {
            return new DefaultStreamedContent();
        } else if (temStaff.getId() != null && temStaff.getBaImage() != null) {
            //////System.out.println(temStaff.getFileType());
            //////System.out.println(temStaff.getFileName());
//            return new DefaultStreamedContent(new ByteArrayInputStream(temStaff.getBaImage()), temStaff.getFileType(), temStaff.getFileName());

            InputStream targetStream = new ByteArrayInputStream(temStaff.getBaImage());
            StreamedContent str = DefaultStreamedContent.builder().contentType(temStaff.getFileType()).name(temStaff.getFileName()).stream(() -> targetStream).build();
            return str;
        } else {
            return new DefaultStreamedContent();
        }
    }

    public PatientReportController getPatientReportController() {
        return patientReportController;
    }

    public String getViewImageType() {
        return viewImageType;
    }

    public void setViewImageType(String viewImageType) {
        this.viewImageType = viewImageType;
    }
}
