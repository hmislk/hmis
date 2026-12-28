package com.divudi.bean.common;

import com.divudi.core.entity.Patient;
import java.io.IOException;
import javax.inject.Inject;
import javax.servlet.ServletException;
import javax.servlet.annotation.WebServlet;
import javax.servlet.http.HttpServlet;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;

/**
 *
 * @author Dr M H B Ariyaratne <buddhika.ari at gmail.com>
 */
@WebServlet("/image/*")
public class ImageServlet extends HttpServlet {

    @Inject
    PatientController patientController;

    @Inject
    SessionController sessionController;

    @Inject
    TwoFactorAuthController twoFactorAuthController;

    // <editor-fold defaultstate="collapsed" desc="HttpServlet methods. Click on the + sign on the left to edit the code.">
    /**
     * Handles the HTTP <code>GET</code> method.
     *
     * @param request servlet request
     * @param response servlet response
     * @throws ServletException if a servlet-specific error occurs
     * @throws IOException if an I/O error occurs
     */
    @Override
    protected void doGet(HttpServletRequest request, HttpServletResponse response) throws ServletException, IOException {
        response.setHeader("Cache-Control", "no-store");
        String pathInfo = request.getPathInfo();
        if (pathInfo == null || !isWebLogin(request)) {
            response.sendError(HttpServletResponse.SC_NOT_FOUND);
            return;
        }
        String patientId = pathInfo.substring(1); // Extract patient ID from URL
        Patient patient = patientController.findPatientById(patientId);

        if (patient != null && patient.getBaImage() != null) {
            response.setContentType(patient.getFileType());
            response.setContentLength(patient.getBaImage().length);
            response.getOutputStream().write(patient.getBaImage());
        } else {
            response.sendError(HttpServletResponse.SC_NOT_FOUND); // Handle missing image
        }
    }

    private boolean isWebLogin(HttpServletRequest request) {
        return request.getSession(false) != null
                && sessionController.isLogged()
                && sessionController.getLoggedUser() != null
                && !twoFactorAuthController.isSetupRequiredNow();
    }

    /**
     * Handles the HTTP <code>POST</code> method. Images are served by GET only.
     *
     * @param request servlet request
     * @param response servlet response
     * @throws ServletException if a servlet-specific error occurs
     * @throws IOException if an I/O error occurs
     */
    @Override
    protected void doPost(HttpServletRequest request, HttpServletResponse response)
            throws ServletException, IOException {
        response.sendError(HttpServletResponse.SC_NOT_FOUND);
    }

    /**
     * Returns a short description of the servlet.
     *
     * @return a String containing servlet description
     */
    @Override
    public String getServletInfo() {
        return "Short description";
    }// </editor-fold>

}
