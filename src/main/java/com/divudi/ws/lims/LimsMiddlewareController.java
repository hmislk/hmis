/*
 * Open Hospital Management Information System
 * Dr M H B Ariyaratne
 * buddhika.ari@gmail.com
 */
package com.divudi.ws.lims;

import com.divudi.bean.common.SecurityController;
import com.divudi.core.entity.WebUser;
import com.divudi.core.facade.BillFacade;
import com.divudi.core.facade.ItemFacade;
import com.divudi.core.facade.PatientInvestigationFacade;
import com.divudi.core.facade.PatientSampleComponantFacade;
import com.divudi.core.facade.PatientSampleFacade;
import com.divudi.core.facade.WebUserFacade;
import java.util.HashMap;
import java.util.Map;
import com.divudi.core.data.LoginRequest;
import com.divudi.core.util.ResultNumber;
import com.divudi.core.util.UnsavedResultLog;
import com.divudi.service.ApiUserAuthenticationService;
import com.divudi.service.lab.AnalyzerMessageDraft;
import com.divudi.service.lab.AnalyzerMessageRecorder;
import com.divudi.service.lab.AnalyzerResultReceivingService;
import com.divudi.service.lab.AnalyzerResultSaveException;
import javax.ejb.EJB;
import javax.enterprise.context.RequestScoped;
import javax.ws.rs.Consumes;
import javax.ws.rs.POST;
import javax.ws.rs.Path;
import javax.ws.rs.Produces;
import javax.ws.rs.core.MediaType;
import javax.servlet.http.HttpServletRequest;
import javax.ws.rs.core.Response;
import org.json.JSONObject;
import ca.uhn.hl7v2.model.*;
import com.divudi.core.util.HL7Utils;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import javax.ws.rs.HeaderParam;
import ca.uhn.hl7v2.*;
import com.divudi.core.data.InvestigationItemType;
import com.divudi.core.data.lab.Priority;
import com.divudi.core.entity.lab.InvestigationItem;
import com.divudi.core.entity.lab.PatientSample;
import com.divudi.core.entity.lab.PatientSampleComponant;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashSet;
import java.util.Set;
import ca.uhn.hl7v2.parser.Parser;
import com.divudi.bean.common.DepartmentController;
import com.divudi.bean.common.DepartmentMachineController;
import com.divudi.bean.lab.MachineController;
import com.divudi.bean.lab.ReportFormatController;
import com.divudi.core.data.ReportType;
import com.divudi.core.data.lab.PatientInvestigationStatus;
import com.divudi.core.data.lab.SysMex;
import com.divudi.core.data.lab.SysMexTypeA;
import com.divudi.ejb.PatientReportBean;
import com.divudi.core.entity.Bill;
import com.divudi.core.entity.Department;
import com.divudi.core.entity.Institution;
import com.divudi.core.entity.Item;
import com.divudi.core.entity.Patient;
import com.divudi.core.entity.lab.DepartmentMachine;
import com.divudi.core.entity.lab.Investigation;
import com.divudi.core.entity.lab.InvestigationItemValueFlag;
import com.divudi.core.entity.lab.Machine;
import com.divudi.core.entity.lab.PatientInvestigation;
import com.divudi.core.entity.lab.PatientReport;
import com.divudi.core.entity.lab.PatientReportItemValue;
import com.divudi.core.entity.lab.ReportFormat;
import com.divudi.core.facade.InvestigationItemValueFlagFacade;
import com.divudi.core.facade.PatientFacade;
import com.divudi.core.facade.PatientReportFacade;
import com.divudi.core.facade.PatientReportItemValueFacade;
import java.io.IOException;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Calendar;
import java.util.Date;
import java.util.List;
import java.util.StringTokenizer;
import java.util.TimeZone;
import java.util.logging.Level;
import java.util.logging.Logger;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import javax.inject.Inject;
import javax.ws.rs.GET;

/**
 * REST Web Service
 *
 * @author Dr M H B Ariyaratne
 */
@Path("limsmw")
@RequestScoped
public class LimsMiddlewareController {
// to be taken as correct on 2024 09 04 08 31
    //FOR UNIT TESTING

    @EJB
    PatientSampleComponantFacade patientSampleComponantFacade;
    @EJB
    PatientSampleFacade patientSampleFacade;
    @EJB
    PatientInvestigationFacade patientInvestigationFacade;
    @EJB
    private BillFacade billFacade;
    @EJB
    PatientReportFacade prFacade;
    @EJB
    WebUserFacade webUserFacade;
    @EJB
    private ApiUserAuthenticationService apiUserAuthenticationService;
    @Inject
    private HttpServletRequest servletRequest;
    @EJB
    ItemFacade itemFacade;
    @EJB
    AnalyzerResultReceivingService resultService;

    @EJB
    InvestigationItemValueFlagFacade iivfFacade;

    @Inject
    DepartmentMachineController departmentMachineController;
    @Inject
    DepartmentController departmentController;
    @Inject
    MachineController machineController;
    @Inject
    private PatientReportBean prBean;
    @Inject
    private AnalyzerMessageRecorder analyzerMessageRecorder;

    private static final Logger LOGGER = Logger.getLogger(LimsMiddlewareController.class.getName());

    private WebUser loggedUser;
    private String resultSource = "limsmw";
    private Department loggedDepartment;
    private Institution loggedInstitution;

    /**
     * Creates a new instance of LIMS
     */
    public LimsMiddlewareController() {
    }

    @GET
    @Path("/test")
    @Produces(MediaType.TEXT_PLAIN)
    public Response testEndpoint() {
        return Response.ok("Hello, the path is correct!").build();
    }

    @POST
    @Path("/observation")
    @Consumes(MediaType.APPLICATION_JSON)
    public Response receiveObservation(String observationJson) {
        try {
            Response answer = receiveAndProcessObservation(observationJson);
            if (answer.getStatus() != Response.Status.CREATED.getStatusCode() && analyzerMessageRecorder != null) {
                analyzerMessageRecorder.reason("Not saved: status " + answer.getStatus());
            }
            return answer;
        } finally {
            finishMessageRecord();
        }
    }

    private Response receiveAndProcessObservation(String observationJson) {
        try {
            // Parse the incoming JSON string to a JSONObject
            JSONObject observation = new JSONObject(observationJson);

            // Process the Observation JSON object
            Response answer = processD10Observation(observation, observationJson);
            if (answer.getStatus() != Response.Status.CREATED.getStatusCode()) {
                logUnsavedObservation(observation);
            }
            return answer;

        } catch (Exception e) {
            e.printStackTrace();
            noteMessageFault(e);
            try {
                logUnsavedObservation(new JSONObject(observationJson));
            } catch (Exception ignored) {
                // the text is not JSON: there is no result to write to the log
            }
            return Response.status(Response.Status.INTERNAL_SERVER_ERROR)
                    .entity("Failed to process Observation").build();
        }
    }

    /**
     * Writes an observation that was not saved to the server log, when the
     * sender is a known user (a message with a wrong login is not logged).
     */
    private void logUnsavedObservation(JSONObject observation) {
        if (loggedUser != null) {
            UnsavedResultLog.log("limsmw/observation", observation.optString("sampleId"),
                    observation.optString("observationValueCode"), observation.optString("observationValue"));
        }
    }

    private Response processD10Observation(JSONObject observation, String observationJson) {
        String sampleId = observation.optString("sampleId");
        String analyzerName = observation.optString("analyzerName");
        String analyzerId = observation.optString("analyzerId");
        String departmentId = observation.optString("departmentId");
        String departmentAnalyzerId = observation.optString("departmentAnalyzerId");
        String observationValueCodingSystem = observation.optString("observationValueCodingSystem");
        String observationValueCode = observation.optString("observationValueCode");
        String observationUnitCodingSystem = observation.optString("observationUnitCodingSystem");
        String observationUnitCode = observation.optString("observationUnitCode");
        String observationValueStr = observation.optString("observationValue");
        Double observationValueDbl = null;
        boolean isImageValue = observationValueStr != null && observationValueStr.startsWith("^Image^");
        String issuedDate = observation.optString("issuedDate");
        String password = observation.optString("password");
        String username = observation.optString("username");

        // Convert observationValueStr to Double (skip for image values)
        if (!isImageValue) {
            try {
                // The check below keeps the answer of the address as it was.
                Double.valueOf(observationValueStr);
                observationValueDbl = ResultNumber.parseOrNull(observationValueStr);
            } catch (NumberFormatException e) {
                // This answer comes before the login check: log it only for a known user
                WebUser knownSender = findRequestSendingUser(username, password);
                if (knownSender != null) {
                    UnsavedResultLog.log("limsmw/observation", sampleId, observationValueCode, observationValueStr);
                    recordObservationMessage(observationJson, observation, knownSender);
                }
                return Response.status(Response.Status.BAD_REQUEST)
                        .entity("Invalid observation value: " + observationValueStr)
                        .build();
            }
        }

        Long sampleIdLong;
        Machine analyzer;
        DepartmentMachine departmentAnalyzer = null;
        Department department;
        WebUser wu;
        boolean resultAdded = false;

        // Find the user
        wu = findRequestSendingUser(username, password);
        if (wu == null) {
            // // System.out.println("Cannot find the user: " + username);
            return Response.status(Response.Status.UNAUTHORIZED)
                    .entity("User is not found for ID: " + username)
                    .build();
        }
        rememberSender(wu);
        recordObservationMessage(observationJson, observation, wu);

        // Convert sample ID to Long
        try {
            sampleIdLong = Long.valueOf(sampleId);
        } catch (Exception e) {
            // // System.out.println("Cannot convert sample ID to Long: " + sampleId);
            return Response.status(Response.Status.BAD_REQUEST)
                    .entity("Invalid sample ID: " + sampleId)
                    .build();
        }

        // Find the department
        department = departmentController.findDepartment(departmentId);
        if (department == null) {
            // // System.out.println("Cannot find the department: " + departmentId);
            return Response.status(Response.Status.NOT_FOUND)
                    .entity("Department not found for ID: " + departmentId)
                    .build();
        }

        // Find the machine (analyzer)
        analyzer = machineController.findMachine(analyzerId);
        if (analyzer == null) {
            // // System.out.println("Cannot find the machine (analyzer): " + analyzerId);
            return Response.status(Response.Status.NOT_FOUND)
                    .entity("Machine (analyzer) not found for ID: " + analyzerId)
                    .build();
        }

        // Find the department machine
        if (departmentAnalyzerId != null && !departmentAnalyzerId.isEmpty()) {
            departmentAnalyzer = departmentMachineController.findDepartmentMachine(departmentAnalyzerId);
        }
        if (departmentAnalyzer == null) {
            // Search only. A missing department analyzer is made below, when the message will be saved.
            departmentAnalyzer = departmentMachineController.findDepartmentMachine(department, analyzer, false, wu);
        }

        // Find the patient sample
        PatientSample ps = patientSampleFromId(sampleIdLong);
        if (ps == null) {
            // // System.out.println("Cannot find the patient sample: " + sampleId);
            return Response.status(Response.Status.NOT_FOUND)
                    .entity("Patient sample not found for ID: " + sampleId)
                    .build();
        }

        // Get patient sample components
        List<PatientSampleComponant> pscs = getPatientSampleComponents(ps);
        if (pscs == null || pscs.isEmpty()) {
            // // System.out.println("Invalid Sample Components. Please inform developers. Resend results for sample ID: " + sampleIdLong);
            return Response.status(Response.Status.INTERNAL_SERVER_ERROR)
                    .entity("Invalid sample components for sample ID: " + sampleIdLong)
                    .build();
        }

        // Get patient investigations
        List<PatientInvestigation> ptixs = getPatientInvestigations(pscs);
        if (ptixs == null || ptixs.isEmpty()) {
            // // System.out.println("Invalid Patient Investigations. Please inform developers. Resend results for sample ID: " + sampleIdLong);
            return Response.status(Response.Status.INTERNAL_SERVER_ERROR)
                    .entity("Invalid patient investigations for sample ID: " + sampleIdLong)
                    .build();
        }

        // The investigations that this analyzer writes to are found before the transaction starts.
        List<PatientInvestigation> targets = new ArrayList<>();
        for (PatientInvestigation patientInvestigation : ptixs) {
            if (patientInvestigation.getInvestigation() == null) {
                continue;
            }
            Investigation ix = reportedAsOf(patientInvestigation.getInvestigation());
            if (ix.getMachine() != null && ix.getMachine().equals(analyzer)) {
                targets.add(patientInvestigation);
                continue;
            }
            for (Item ti : getItemsForParentItem(ix)) {
                if (ti instanceof Investigation) {
                    Investigation tix = (Investigation) ti;
                    if (tix.getMachine() != null && tix.getMachine().equals(analyzer)) {
                        targets.add(patientInvestigation);
                        break;
                    }
                }
            }
        }

        if (!targets.isEmpty() && departmentAnalyzer == null) {
            // Every refusal before this point (sample, components, investigations, no target) leaves no row.
            // The search above and this call are separate transactions of the facade (this class has none),
            // so findOrCreate takes its machine lock before it reads and sees the row of a message that came first.
            departmentAnalyzer = departmentMachineController.findDepartmentMachine(department, analyzer, true, wu);
        }

        final DepartmentMachine departmentAnalyzerForReport = departmentAnalyzer;
        final Double valueForReport = observationValueDbl;
        final boolean imageForReport = isImageValue;
        if (!targets.isEmpty()) {
            try {
                // One transaction for this value: the investigations are locked in ascending id order,
                // and the value is saved completely or not at all.
                resultAdded = runLocked(idsOf(targets), locked -> {
                    boolean added = false;
                    for (PatientInvestigation patientInvestigation : locked) {
                        if (saveObservationInInvestigation(patientInvestigation, analyzer, department, wu,
                                departmentAnalyzerForReport, observationValueCodingSystem, observationValueCode,
                                observationValueStr, valueForReport, imageForReport, sampleId)) {
                            added = true;
                        }
                    }
                    return added;
                });
            } catch (InvalidImageObservation e) {
                recordReason("Invalid image value");
                return Response.status(Response.Status.BAD_REQUEST)
                        .entity("Invalid image observation value: " + e.getMessage())
                        .build();
            }
        }

        if (resultAdded) {
            recordResultSaved();
            return Response.status(Response.Status.CREATED)
                    .entity("Results Added Successfully for Sample ID : " + sampleIdLong)
                    .build();
        } else {
            return Response.status(Response.Status.EXPECTATION_FAILED)
                    .entity("Results Could NOT be Added for Sample ID : " + sampleIdLong)
                    .build();
        }
    }

    /**
     * The image of an observation cannot be read. It is thrown inside the
     * transaction so that nothing of this observation stays saved.
     */
    private static class InvalidImageObservation extends RuntimeException {

        InvalidImageObservation(String observationValueCode) {
            super(observationValueCode);
        }
    }

    /**
     * Saves one observation into the reports of one locked patient
     * investigation. Call it only inside
     * {@link AnalyzerResultReceivingService#runLocked}.
     *
     * @return true when a value was saved
     */
    private boolean saveObservationInInvestigation(PatientInvestigation patientInvestigation, Machine analyzer,
            Department department, WebUser wu, DepartmentMachine departmentAnalyzer,
            String observationValueCodingSystem, String observationValueCode, String observationValueStr,
            Double observationValueDbl, boolean isImageValue, String sampleId) {
        boolean resultAdded = false;
        final Investigation ix = reportedAsOf(patientInvestigation.getInvestigation());

        List<PatientReport> patientReports = new ArrayList<>();

        if (ix.getMachine() != null && ix.getMachine().equals(analyzer)) {
            patientReports.add(resultService.findOrCreateUnsavedReport(patientInvestigation,
                    () -> createNewPatientReport(patientInvestigation, ix, departmentAnalyzer, wu)));
        }

        if (patientReports.isEmpty()) {
            List<Item> temItems = getItemsForParentItem(ix);
            for (Item ti : temItems) {
                if (ti instanceof Investigation) {
                    Investigation tix = (Investigation) ti;
                    if (tix.getMachine() != null && tix.getMachine().equals(analyzer)) {
                        patientReports.add(resultService.findOrCreateUnsavedReport(patientInvestigation,
                                () -> createNewPatientReport(patientInvestigation, tix)));
                    }
                }
            }
        }

        for (PatientReport tpr : patientReports) {

            for (PatientReportItemValue priv : tpr.getPatientReportItemValues()) {
                if (priv.getInvestigationItem() == null
                        || priv.getInvestigationItem().getValueCodeSystem() == null
                        || !priv.getInvestigationItem().getValueCodeSystem().equals(observationValueCodingSystem)
                        || priv.getInvestigationItem().getValueCode() == null
                        || !priv.getInvestigationItem().getValueCode().equals(observationValueCode)) {
                    continue;
                }

                if (isImageValue
                        && priv.getInvestigationItem().getIxItemType() == InvestigationItemType.ReportImage) {
                    byte[] imageBytes;
                    try {
                        imageBytes = base64TextToByteArray(observationValueStr);
                    } catch (IllegalArgumentException e) {
                        throw new InvalidImageObservation(observationValueCode);
                    }
                    priv.setLobValue(observationValueStr);
                    priv.setBaImage(imageBytes);
                    String fileType = extractImageTypeFromResult(observationValueStr);
                    priv.setFileType(fileType);
                    priv.setFileName(observationValueCode + "_" + sampleId + "." + fileType.toLowerCase());
                    if (priv.getId() == null) {
                        patientReportItemValueFacade.create(priv);
                    } else {
                        patientReportItemValueFacade.edit(priv);
                    }
                    resultAdded = true;
                } else if (!isImageValue) {
                    priv.setStrValue(observationValueStr);
                    priv.setDoubleValue(observationValueDbl);
                    resultAdded = true;
                }
            }
            tpr.setAutomated(true);
            tpr.setAutomatedAt(new Date());
            tpr.setAutomatedAnalyzer(analyzer);
            tpr.setAutomatedDepartment(department);
            tpr.setAutomatedInstitution(department.getInstitution());
            tpr.setAutomatedUser(wu);
            prFacade.edit(tpr);
        }
        return resultAdded;
    }

    @POST
    @Path("/sysmex")
    @Consumes(MediaType.APPLICATION_JSON)
    @Produces(MediaType.APPLICATION_JSON)
    public Response receiveSysmexMessage(String message, @HeaderParam("Authorization") String authHeader) {
        // Decode the Authorization header to get the username and password
        if (authHeader != null && authHeader.startsWith("Basic ")) {
            // Extract the encoded username and password
            String base64Credentials = authHeader.substring("Basic".length()).trim();
            String credentials = new String(Base64.getDecoder().decode(base64Credentials), StandardCharsets.UTF_8);
            // credentials = username:password
            final StringTokenizer tokenizer = new StringTokenizer(credentials, ":");
            String username = tokenizer.nextToken();
            String password = tokenizer.hasMoreTokens() ? tokenizer.nextToken() : "";

            // Authenticate the user using the extracted username and password
            if (authenticate(username, password)) {
                recordTextMessage("limsmw/sysmex", message);
                try {
                    // Process the message here
                    // Assuming 'processMessage' is a method that handles your message
                    String response = processSysmexRestMessage(message);
                    return Response.ok().entity(response).build();
                } finally {
                    finishMessageRecord();
                }
            }
        }
        return Response.status(Response.Status.UNAUTHORIZED).entity("Invalid credentials").build();
    }

    private String processSysmexRestMessage(String message) {
        Long sampleId = null;
        try {
            SysMex sysmex = parseSysMexMessage(message);
            sampleId = sysmex.getSampleIdLong();
            return saveSysmexMessage(sysmex);
        } catch (RuntimeException e) {
            logUnsavedMessage("limsmw/sysmex", sampleId);
            noteMessageFault(e);
            throw e;
        }
    }

    /**
     * Writes one line to the server log for a message whose values are all not
     * saved. The text of the message is not written: it can have the name of
     * the patient.
     */
    private static void logUnsavedMessage(String source, Long sampleId) {
        UnsavedResultLog.log(source, sampleId == null ? "" : sampleId.toString(), "all of the message", "");
    }

    private String saveSysmexMessage(SysMex sysmex) {
        Long sampleId = sysmex.getSampleIdLong();
        PatientSample ps = patientSampleFromId(sampleId);
        String temMsgs = "";
        if (ps == null) {
            logUnsavedMessage("limsmw/sysmex", sampleId);
            return "#{success=false|msg=Wrong Sample ID. Please resent results " + sampleId + "}";
        }
        List<PatientSampleComponant> pscs = getPatientSampleComponents(ps);
        if (pscs == null) {
            logUnsavedMessage("limsmw/sysmex", sampleId);
            return "#{success=false|msg=Wrong Sample Components. Please inform developers. Please resent results " + sampleId + "}";
        }
        List<PatientInvestigation> ptixs = getPatientInvestigations(pscs);
        if (ptixs == null || ptixs.isEmpty()) {
            logUnsavedMessage("limsmw/sysmex", sampleId);
            return "#{success=false|msg=Wrong Patient Investigations. Please inform developers. Please resent results " + sampleId + "}";
        }
        List<PatientInvestigation> targets = sysmexTargets(ptixs);
        if (targets.isEmpty()) {
            logUnsavedMessage("limsmw/sysmex", sampleId);
        } else {
            // One transaction for the whole message: the investigations are locked in ascending id order,
            // and all values of the message are saved or none.
            sysmexValuesWritten = 0;
            temMsgs = runLocked(idsOf(targets), locked -> {
                StringBuilder answer = new StringBuilder();
                for (PatientInvestigation pi : locked) {
                    for (PatientReport tpr : findOrCreateSysmexReports(pi)) {

                        for (PatientReportItemValue priv : tpr.getPatientReportItemValues()) {
                            if (priv.getInvestigationItem() != null && priv.getInvestigationItem().getTest() != null && priv.getInvestigationItem().getIxItemType() == InvestigationItemType.Value) {
                                String test = AnalyzerResultReceivingService.codeOfTest(priv.getInvestigationItem());
                                if (test == null) {
                                    continue;
                                }
                                switch (test) {
                                    case "WBC":
                                        saveSysmexValue(priv, sysmex.getWbc());
                                        break;
                                    case "NEUT%":
                                        saveSysmexValue(priv, sysmex.getNeutPercentage());
                                        break;
                                    case "LYMPH%":
                                        saveSysmexValue(priv, sysmex.getLymphPercentage());
                                        break;
                                    case "BASO%":
                                        saveSysmexValue(priv, sysmex.getBasoPercentage());
                                        break;
                                    case "MONO%":
                                        saveSysmexValue(priv, sysmex.getMonoPercentage());
                                        break;
                                    case "EO%":
                                        saveSysmexValue(priv, sysmex.getEoPercentage());
                                        break;
                                    case "RBC":
                                        saveSysmexValue(priv, sysmex.getRbc());
                                        break;
                                    case "HGB":
                                        saveSysmexValue(priv, sysmex.getHgb());
                                        break;
                                    case "HCT":
                                        saveSysmexValue(priv, sysmex.getHct());
                                        break;
                                    case "MCV":
                                        saveSysmexValue(priv, sysmex.getMcv());
                                        break;
                                    case "MCH":
                                        saveSysmexValue(priv, sysmex.getMch());
                                        break;
                                    case "MCHC":
                                        saveSysmexValue(priv, sysmex.getMchc());
                                        break;
                                    case "PLT":
                                        saveSysmexValue(priv, sysmex.getPlt());
                                        break;
                                }
                            }
                        }
                        tpr.setDataEntered(true);
                        tpr.setDataEntryAt(new Date());
                        tpr.setDataEntryComments("Initial Results were taken from Analyzer through Middleware");
                        answer.append(sysmexAnswerLines(tpr));
                        prFacade.edit(tpr);
                    }
                }
                return answer.toString();
            });
            recordSysmexSaved();
        }
        return "#{success=true|msg=Data Added to LIMS \n" + temMsgs + "}";

    }

    private static boolean isSysmexMachine(Machine machine) {
        return machine != null && machine.getName().toLowerCase().contains("sysmex");
    }

    /**
     * The patient investigations that get the values of a Sysmex message: the
     * investigation itself or one of its child investigations uses a Sysmex
     * machine. Found before the transaction starts.
     */
    private List<PatientInvestigation> sysmexTargets(List<PatientInvestigation> ptixs) {
        List<PatientInvestigation> targets = new ArrayList<>();
        for (PatientInvestigation pi : ptixs) {
            boolean target = isSysmexMachine(pi.getInvestigation().getMachine());
            if (!target) {
                for (Item ti : getItemsForParentItem(pi.getInvestigation())) {
                    if (ti instanceof Investigation && isSysmexMachine(((Investigation) ti).getMachine())) {
                        target = true;
                        break;
                    }
                }
            }
            if (target) {
                targets.add(pi);
            }
        }
        return targets;
    }

    /**
     * The reports of a locked patient investigation that get the values of a
     * Sysmex message: one for the investigation itself, one for each child
     * investigation on a Sysmex machine. A report that is not approved is used
     * again; a new one is made only when there is none.
     */
    private List<PatientReport> findOrCreateSysmexReports(PatientInvestigation pi) {
        List<PatientReport> prs = new ArrayList<>();
        if (isSysmexMachine(pi.getInvestigation().getMachine())) {
            final Investigation own = pi.getInvestigation();
            prs.add(resultService.findOrCreateUnapprovedReport(pi, own, () -> createNewPatientReport(pi, own)));
        }
        for (Item ti : getItemsForParentItem(pi.getInvestigation())) {
            if (ti instanceof Investigation) {
                final Investigation tix = (Investigation) ti;
                if (isSysmexMachine(tix.getMachine())) {
                    prs.add(resultService.findOrCreateUnapprovedReport(pi, tix, () -> createNewPatientReport(pi, tix)));
                }
            }
        }
        return prs;
    }

    private static String sysmexAnswerLines(PatientReport tpr) {
        String lines = "";
        lines += "Patient = " + tpr.getPatientInvestigation().getBillItem().getBill().getPatient().getPerson().getNameWithTitle() + "\n";
        lines += "Bill No = " + tpr.getPatientInvestigation().getBillItem().getBill().getInsId() + "\n";
        lines += "Investigation = " + tpr.getPatientInvestigation().getInvestigation().getName() + "\n";
        return lines;
    }

    /** The number of values that the Sysmex save methods wrote in this request. */
    private int sysmexValuesWritten;

    /**
     * Puts a value of a Sysmex message into the report item. A blank value is
     * not a result: the item stays as it is.
     */
    private void saveSysmexValue(PatientReportItemValue priv, String value) {
        Double number = sysmexNumber(value);
        String text = value.trim();
        if (text.isEmpty() || "null".equalsIgnoreCase(text)) {
            return;
        }
        priv.setStrValue(value);
        priv.setDoubleValue(number);
        sysmexValuesWritten++;
    }

    /** Counts the message as saved only when at least one value was written. */
    private void recordSysmexSaved() {
        if (sysmexValuesWritten > 0) {
            recordResultSaved();
        } else {
            recordReason("No value of the message was saved");
        }
    }

    /**
     * The number of a value of a Sysmex message. A value that is missing in the
     * message is a failure of the message, as before; a text value has no
     * number (null).
     */
    private static Double sysmexNumber(String value) {
        if (value == null) {
            throw new NullPointerException();
        }
        return ResultNumber.parseOrNull(value);
    }

    private boolean authenticate(String username, String password) {
        return isValidCredentials(username, password);
    }

    @Path("/limsProcessAnalyzerMessage")
    @POST
    @Consumes(MediaType.APPLICATION_JSON)
    @Produces(MediaType.APPLICATION_JSON)
    public Response limsProcessAnalyzerMessage(String requestBody, @HeaderParam("Authorization") String authorizationHeader) {
        try {
            return receiveAndProcessAnalyzerMessage(requestBody, authorizationHeader);
        } finally {
            finishMessageRecord();
        }
    }

    private Response receiveAndProcessAnalyzerMessage(String requestBody, String authorizationHeader) {

        try {
            JSONObject requestJson = new JSONObject(requestBody);

            String encodedCredentials = authorizationHeader.split(" ")[1];
            String decodedCredentials = new String(Base64.getDecoder().decode(encodedCredentials.getBytes()));
            String[] credentialsArray = decodedCredentials.split(":");
            String username = credentialsArray[0];
            String password = credentialsArray[1];

            String base64EncodedMessage = requestJson.getString("message");
            byte[] decodedMessageBytes = Base64.getDecoder().decode(base64EncodedMessage);
            String receivedMessage = new String(decodedMessageBytes, StandardCharsets.UTF_8);

            if (!isValidCredentials(username, password)) {
                return Response.status(Response.Status.UNAUTHORIZED).build();
            }

            String resultMessage = "";

            String messageType = HL7Utils.findMessageType(receivedMessage);
            // // System.out.println("messageType = " + messageType);
            recordAnalyzerMessage(messageType, receivedMessage);

            switch (messageType) {
                case "OUL^R22^OUL_R22":
                case "OUL^R22":
                    resultMessage = sendACK_R22ForoulR22(receivedMessage);
                    break;
                case "QBP^Q11^QBP_Q11":
//                    resultMessage = generateRSP_K11ForQBP_Q11(receivedMessage);
                    String tempUnitId = generateUniqueIDForK11FromQ11(receivedMessage);
                    // // System.out.println("tempUnitId = " + tempUnitId);
                    resultMessage = createK11FromQ11(receivedMessage,
                            tempUnitId,
                            "oHIMS",
                            loggedDepartment.getName(),
                            loggedInstitution.getName(),
                            "sample id");
                    break;
                case "OML^O33^OML_O33":
                case "ORL^O34ORL_O34":
                    break;
                case "ASTM":
                    msgFromSysmex(receivedMessage);
                    break;
                default:
                    System.err.println("messageType = " + messageType);
                    resultMessage = "Can not handle this message type > " + messageType;
                    recordReason("Unknown message type");
            }

            // Encode the resultMessage using Base64
            String base64EncodedResultMessage = Base64.getEncoder().encodeToString(resultMessage.getBytes(StandardCharsets.UTF_8));

            // Return the response message as a JSON
            JSONObject responseJson = new JSONObject();
            responseJson.put("result", base64EncodedResultMessage);
            // // System.out.println("resultMessage = " + resultMessage);
            // // System.out.println("responseJson = " + responseJson);
            return Response.ok(responseJson.toString()).build();
        } catch (Exception e) {
            noteMessageFault(e);
            recordUnreadableAnalyzerMessage(requestBody, authorizationHeader);
            return Response.status(Response.Status.BAD_REQUEST).build();
        }
    }

    // ---- raw message record (issue 27236): never throws, never changes an answer ----

    private boolean messageNotRecorded;

    private void recordObservationMessage(String observationJson, JSONObject observation, WebUser sender) {
        try {
            if (analyzerMessageRecorder == null) {
                return;
            }
            AnalyzerMessageDraft d = draftFor("limsmw/observation", sender);
            d.analyzerText = joinNonEmpty(observation.optString("analyzerName"), observation.optString("analyzerId"),
                    observation.optString("departmentAnalyzerId"));
            d.departmentMachineId = observation.optString("departmentAnalyzerId", null);
            d.machineId = observation.optString("analyzerId", null);
            d.resultCount = 1;
            analyzerMessageRecorder.beginJson(d, observationJson);
        } catch (Throwable t) {
            logRecordFailure(t);
        }
    }

    private void recordTextMessage(String endpoint, String message) {
        try {
            if (analyzerMessageRecorder == null) {
                return;
            }
            AnalyzerMessageDraft d = draftFor(endpoint, loggedUser);
            d.resultCount = 1;
            analyzerMessageRecorder.beginText(d, message);
        } catch (Throwable t) {
            logRecordFailure(t);
        }
    }

    /** Results, ASTM and unknown types are saved; the order and query messages are not. */
    private void recordAnalyzerMessage(String messageType, String receivedMessage) {
        try {
            if (analyzerMessageRecorder == null) {
                return;
            }
            switch (messageType) {
                case "QBP^Q11^QBP_Q11":
                case "OML^O33^OML_O33":
                case "ORL^O34ORL_O34":
                case "ORL^O34^ORL_O34":
                    messageNotRecorded = true;
                    return;
                default:
                    break;
            }
            AnalyzerMessageDraft d = draftFor("limsmw/limsProcessAnalyzerMessage", loggedUser);
            d.messageType = messageType;
            if ("ASTM".equals(messageType)) {
                d.resultCount = 1;
                analyzerMessageRecorder.beginAstm(d, receivedMessage);
            } else {
                analyzerMessageRecorder.beginHl7(d, receivedMessage);
            }
        } catch (Throwable t) {
            logRecordFailure(t);
        }
    }

    /**
     * The message could not be read, so it is not saved, unless the login in
     * the header is correct: then a row with no body, status FAILED and the
     * size is made. A wrong login makes no row.
     */
    private void recordUnreadableAnalyzerMessage(String requestBody, String authorizationHeader) {
        try {
            if (analyzerMessageRecorder == null || messageNotRecorded || analyzerMessageRecorder.isActive()) {
                return;
            }
            String decoded = new String(Base64.getDecoder().decode(authorizationHeader.split(" ")[1].getBytes()));
            String[] credentials = decoded.split(":");
            if (!isValidCredentials(credentials[0], credentials[1])) {
                return;
            }
            AnalyzerMessageDraft d = draftFor("limsmw/limsProcessAnalyzerMessage", loggedUser);
            analyzerMessageRecorder.beginUnreadable(d, requestBody == null ? 0 : requestBody.length());
        } catch (Throwable t) {
            // the login cannot be checked: no row
        }
    }

    private AnalyzerMessageDraft draftFor(String endpoint, WebUser sender) {
        AnalyzerMessageDraft d = new AnalyzerMessageDraft();
        d.endpoint = endpoint;
        d.user = sender;
        d.ipAddress = ApiUserAuthenticationService.clientIpOf(servletRequest);
        return d;
    }

    private static String joinNonEmpty(String... parts) {
        StringBuilder b = new StringBuilder();
        for (String p : parts) {
            if (p != null && !p.trim().isEmpty()) {
                if (b.length() > 0) {
                    b.append(" / ");
                }
                b.append(p.trim());
            }
        }
        return b.length() == 0 ? null : b.toString();
    }

    private void recordResultSaved() {
        if (analyzerMessageRecorder != null) {
            analyzerMessageRecorder.resultSaved();
        }
    }

    private void recordReason(String reason) {
        if (analyzerMessageRecorder != null) {
            analyzerMessageRecorder.reason(reason);
        }
    }

    private void noteMessageFault(Throwable t) {
        if (analyzerMessageRecorder != null) {
            analyzerMessageRecorder.fault(t);
        }
    }

    private void finishMessageRecord() {
        if (analyzerMessageRecorder != null) {
            analyzerMessageRecorder.finish();
        }
    }

    private static void logRecordFailure(Throwable t) {
        LOGGER.log(Level.WARNING, "Analyzer message could not be recorded: {0}", t.getClass().getName());
    }

    @Deprecated
    private String msgFromSysmex(String msg) {
        return extractDataFromSysMexTypeA(msg);
    }

    public static SysMex parseSysMexMessage(String message) {
//        Correcte Method
        // // System.out.println("parseSysMexMessage");
        SysMex sysMex = new SysMex();
        // Normalize line endings to \n
        message = message.replaceAll("\r\n|\r|\n", "\n");
        // Then split
        String[] lines = message.split("\n(?=\\w\\|)");
        // // System.out.println("lines.length = " + lines.length);
        for (String line : lines) {
            if (line.startsWith("O|")) {
                String[] parts = line.split("\\|");
                if (parts.length > 3) {
                    // The sample ID part is in parts[3], we need to trim it and split by caret
                    String sampleIdPart = parts[3].trim();
                    // // System.out.println("sampleIdPart = " + sampleIdPart);
                    String[] sampleIdParts = sampleIdPart.split("\\^");
                    // // System.out.println("sampleIdParts = " + sampleIdParts);
                    // The actual sample ID is in the third position after splitting by "^"
                    if (sampleIdParts.length > 2) {
                        String sampleIdStr = sampleIdParts[2].trim();
                        // // System.out.println("sampleIdStr = " + sampleIdStr);
                        try {
                            long sampleId = Long.parseLong(sampleIdStr);
                            sysMex.setSampleId(sampleIdStr);
                            sysMex.setSampleIdLong(sampleId);
                        } catch (NumberFormatException e) {
                        }
                    }
                }
            } else if (line.startsWith("R|")) {
                // // System.out.println("line = " + line);
                String[] parts = line.split("\\|");
                // // System.out.println("parts = " + parts);
                // Use a regex to match one or more '^' characters
                String[] codeParts = parts[2].split("\\^+");
                // // System.out.println("codeParts = " + codeParts);
                // The test code should be the second element after splitting, if it exists
                String testCode = codeParts.length > 1 ? codeParts[1].trim() : "";
                // // System.out.println("testCode = " + testCode);
                String value = parts[3].trim();
                // A value that is not a plain number has no number: WBC and PLT keep the text, not 0.
                Double dblValue = ResultNumber.parseOrNull(value);

                switch (testCode) {
                    case "WBC":
                        sysMex.setWbc(dblValue == null ? value : (dblValue * 1000) + "");
                        break;
                    case "RBC":
                        sysMex.setRbc(value);
                        break;
                    case "HGB":
                        sysMex.setHgb(value);
                        break;
                    case "HCT":
                        sysMex.setHct(value);
                        break;
                    case "MCV":
                        sysMex.setMcv(value);
                        break;
                    case "MCH":
                        sysMex.setMch(value);
                        break;
                    case "MCHC":
                        sysMex.setMchc(value);
                        break;
                    case "PLT":
                        sysMex.setPlt(dblValue == null ? value : (dblValue * 1000) + "");
                        break;
                    case "NEUT%":
                        sysMex.setNeutPercentage(value);
                        break;
                    case "LYMPH%":
                        sysMex.setLymphPercentage(value);
                        break;
                    case "MONO%":
                        sysMex.setMonoPercentage(value);
                        break;
                    case "EO%":
                        sysMex.setEoPercentage(value);
                        break;
                    case "BASO%":
                        sysMex.setBasoPercentage(value);
                        break;
                    case "NEUT#":
                        sysMex.setNeutAbsolute(testCode);
                        break;
                    case "LYMPH#":
                        sysMex.setLymphAbsolute(value);
                        break;
                    case "MONO#":
                        sysMex.setMonoAbsolute(value);
                        break;
                    case "EO#":
                        sysMex.setEoAbsolute(value);
                        break;
                    case "BASO#":
                        sysMex.setBasoAbsolute(value);
                        break;
                    case "RDW-SD":
                        sysMex.setRdwSd(value);
                        break;
                    case "RDW-CV":
                        sysMex.setRdwCv(value);
                        break;
                    case "PDW":
                        sysMex.setPdw(value);
                        break;
                    case "MPV":
                        sysMex.setMpv(value);
                        break;
                    case "P-LCR":
                        sysMex.setpLcr(value);
                        break;
                    case "PCT":
                        sysMex.setPct(value);
                        break;
                }
            }
        }

        return sysMex;
    }

    @Deprecated
    public String extractDataFromSysMexTypeA(String msg) {
        Long sampleId = null;
        try {
            SysMexTypeA a = new SysMexTypeA();
            a.setInputString(msg);
            sampleId = a.getSampleId();
            return saveSysMexTypeA(a);
        } catch (RuntimeException e) {
            logUnsavedMessage("limsProcessAnalyzerMessage", sampleId);
            noteMessageFault(e);
            throw e;
        }
    }

    private String saveSysMexTypeA(SysMexTypeA a) {
        Long sampleId = a.getSampleId();
        // // System.out.println("sampleId = " + sampleId);
        PatientSample ps = patientSampleFromId(sampleId);
        // // System.out.println("ps = " + ps);
        String temMsgs = "";
        if (ps == null) {
            logUnsavedMessage("limsProcessAnalyzerMessage", sampleId);
            return "#{success=false|msg=Wrong Sample ID. Please resent results " + sampleId + "}";
        }
        List<PatientSampleComponant> pscs = getPatientSampleComponents(ps);
        if (pscs == null) {
            logUnsavedMessage("limsProcessAnalyzerMessage", sampleId);
            return "#{success=false|msg=Wrong Sample Components. Please inform developers. Please resent results " + sampleId + "}";
        }
        List<PatientInvestigation> ptixs = getPatientInvestigations(pscs);
        if (ptixs == null || ptixs.isEmpty()) {
            logUnsavedMessage("limsProcessAnalyzerMessage", sampleId);
            return "#{success=false|msg=Wrong Patient Investigations. Please inform developers. Please resent results " + sampleId + "}";
        }
        List<PatientInvestigation> targets = sysmexTargets(ptixs);
        if (targets.isEmpty()) {
            logUnsavedMessage("limsProcessAnalyzerMessage", sampleId);
        } else {
            // One transaction for the whole message: the investigations are locked in ascending id order,
            // and all values of the message are saved or none.
            sysmexValuesWritten = 0;
            temMsgs = runLocked(idsOf(targets), locked -> {
                StringBuilder answer = new StringBuilder();
                for (PatientInvestigation pi : locked) {
                    for (PatientReport tpr : findOrCreateSysmexReports(pi)) {

                        for (PatientReportItemValue priv : tpr.getPatientReportItemValues()) {
                            if (priv.getInvestigationItem() != null && priv.getInvestigationItem().getTest() != null && priv.getInvestigationItem().getIxItemType() == InvestigationItemType.Value) {
                                String test = AnalyzerResultReceivingService.codeOfTest(priv.getInvestigationItem());
                                if (test == null || a.isBlank(test)) {
                                    continue;
                                }
                                if (a.textOf(test) != null) {
                                    saveSysmexValue(priv, a.textOf(test));
                                    continue;
                                }
                                switch (test) {
                                    case "WBC":
                                        saveSysmexValue(priv, a.getWbc() + "");
                                        break;
                                    case "NEUT%":
                                        saveSysmexValue(priv, a.getNeutPercentage() + "");
                                        break;
                                    case "LYMPH%":
                                        saveSysmexValue(priv, a.getLymphPercentage() + "");
                                        break;
                                    case "BASO%":
                                        saveSysmexValue(priv, a.getBasoPercentage() + "");
                                        break;
                                    case "MONO%":
                                        saveSysmexValue(priv, a.getMonoPercentage() + "");
                                        break;
                                    case "EO%":
                                        saveSysmexValue(priv, a.getEoPercentage() + "");
                                        break;
                                    case "RBC":
                                        saveSysmexValue(priv, a.getRbc() + "");
                                        break;
                                    case "HGB":
                                        saveSysmexValue(priv, a.getHgb() + "");
                                        break;
                                    case "HCT":
                                        saveSysmexValue(priv, a.getHct() + "");
                                        break;
                                    case "MCV":
                                        saveSysmexValue(priv, a.getMcv() + "");
                                        break;
                                    case "MCH":
                                        saveSysmexValue(priv, a.getMch() + "");
                                        break;
                                    case "MCHC":
                                        saveSysmexValue(priv, a.getMchc() + "");
                                        break;
                                    case "PLT":
                                        saveSysmexValue(priv, a.getPlt() + "");
                                        break;
                                }
                            }
                        }
                        tpr.setDataEntered(true);
                        tpr.setDataEntryAt(new Date());
                        tpr.setDataEntryComments("Initial Results were taken from Analyzer through Middleware");
                        answer.append(sysmexAnswerLines(tpr));
                        prFacade.edit(tpr);
                    }
                }
                return answer.toString();
            });
            recordSysmexSaved();
        }
        return "#{success=true|msg=Data Added to LIMS \n" + temMsgs + "}";
    }

    public List<Item> getItemsForParentItem(Item i) {
        String sql;
        Map m = new HashMap();
        m.put("it", i);
        sql = "select c.childItem from ItemForItem c where c.retired=false and c.parentItem=:it order by c.childItem.name ";
        return itemFacade.findByJpql(sql, m);
    }

    public static String extractSampleIDFromK11(String uniqueID) {
        // The sample ID is the part of the unique ID before the colon
        String[] parts = uniqueID.split(":");

        // Return the first part (sample ID)
        return parts[0];
    }

    public static String generateUniqueIDForK11FromQ11(String inputMessage) {
        String[] segments = inputMessage.split("\\|");
        String sampleID = "";

        // Find the sampleID in the QPD segment
        for (int i = 0; i < segments.length; i++) {
            if (segments[i].equals("WOS^Work Order Step^IHE_LABTF")) {
                sampleID = segments[i + 1];
                break;
            }
        }

        // Create a timestamp
        LocalDateTime now = LocalDateTime.now();
        DateTimeFormatter formatter = DateTimeFormatter.ofPattern("yyyyMMddHHmmss");
        String timestamp = now.format(formatter);

        // Return the unique ID
        return sampleID + ":" + timestamp;
    }

    public static String createK11FromQ11(String inputMessage, String messageControlID, String sendingApplication,
            String sendingFacility, String receivingApplication, String receivingFacility) {
        // // System.out.println("Create K11 from Q11");

        // Extract Message Control ID from input message
        int startIndex = inputMessage.indexOf("QBP^Q11^QBP_Q11");
        // // System.out.println("startIndex = " + startIndex);
        if (startIndex == -1) {
            // // System.out.println("Couldn't find the string 'QBP^Q11^QBP_Q11' in the input message");
            return null;
        }
        int inputMessageControlIDIndex = inputMessage.indexOf("|", startIndex) + 1;
        // // System.out.println("inputMessageControlIDIndex = " + inputMessageControlIDIndex);
        int endIndex = inputMessage.indexOf("|", inputMessageControlIDIndex);
        // // System.out.println("endIndex = " + endIndex);
        String inputMessageControlID = inputMessage.substring(inputMessageControlIDIndex, endIndex);
        // // System.out.println("inputMessageControlID = " + inputMessageControlID);

        String responseMessageTemplate = "MSH|^~\\&|%s|%s|%s|%s||RSP^K11^RSP_K11|%s|P|2.5.1|||ER|NE||UNICODE UTF-8|||LAB27^IHE"
                + "\nMSA|AA|%s"
                + "\nQAK|%s|OK|WOS^Work Order Step^IHE_LABTF"
                + "\nQPD|WOS^Work Order Step^IHE_LABTF|%s|SPM01";

        return String.format(responseMessageTemplate, sendingApplication, sendingFacility, receivingApplication,
                receivingFacility, messageControlID, inputMessageControlID, messageControlID, messageControlID);
    }

    public String sendACK_R22ForoulR22(String oulR22Message) {
        // // System.out.println("Formulating a ACK_R22 For received oulR22");
        boolean success;
        resultSource = "OUL^R22";
        List<MyTestResult> myResults = getResultsFromOUL_R22Message(oulR22Message);
        if (analyzerMessageRecorder != null) {
            analyzerMessageRecorder.expectResults(myResults.size());
        }
        // // System.out.println("Number of Results in the Message " + myResults.size());
        success = addResultsFromMyResults(myResults);
        // // System.out.println("success = " + success);
        HapiContext hapiContext = new DefaultHapiContext();
        try {
            Parser parser = hapiContext.getGenericParser();
            Message oulR22 = parser.parse(oulR22Message);
            Message ackR22 = oulR22.generateACK();
            return ackR22.toString();
        } catch (HL7Exception | IOException ex) {
            Logger.getLogger(HL7Utils.class.getName()).log(Level.SEVERE, null, ex);
            return "";
        }
    }

    public List<String> getSampleIdentifiersFromqBPcQ11cQBP_Q11(String hl7Message) {
        List<String> sampleIdentifiers = new ArrayList<>();
        String[] segments = hl7Message.split("\r|\n");  // split by either \r or \n
//earlier it was like below
// String[] segments = hl7Message.split("\\r");
        for (String segment : segments) {
            if (segment.startsWith("QPD")) {
                String[] fields = segment.split("\\|");
                if (fields.length >= 4) {
                    String sampleIdField = fields[3];
                    // Add the sample ID directly to the list, no need to split
                    sampleIdentifiers.add(sampleIdField);
                }
            }
        }
        return sampleIdentifiers;
    }

    private String generateRSP_K11ForQBP_Q11(String qbpMessage, List<MyPatient> patients) {
        // // System.out.println("generateRSP_K11ForQBP_Q11");
        // // System.out.println("patients = " + patients);
        // // System.out.println("qbpMessage = " + qbpMessage);
        String[] segments = qbpMessage.split("\\|");

        String msh1 = segments[0];
        String msh4 = segments[3];
        String msh5 = segments[4];
        String msh7 = segments[6];
        String msh9 = "RSP^K11^RSP_K11";
        String msh10 = segments[9];
        String msh11 = segments[10];
        String msh12 = segments[11];
        String msh15 = segments[14];
        String msh16 = segments[15];

        String qpd3 = segments[25];
        String qpd4 = segments[26];

        String rspMessage = "MSH|" + msh1 + "|" + msh4 + "|" + msh5 + "|" + msh7 + "|"
                + msh9 + "|" + msh10 + "|" + msh11 + "|" + msh12 + "|" + msh15 + "|" + msh16 + "|\r"
                + "MSA|AA|" + qpd4 + "|\r"
                + "QAK|0|OK|" + qpd3 + "|\r";

        // Add patient, specimen, and test details
        for (MyPatient patient : patients) {
            String patientName = patient.getPatientName();
            String patientId = patient.getPatientId();

            rspMessage += "PID|||" + patientId + "||" + patientName + "|\r";

            for (MySpeciman specimen : patient.getMySpecimans()) {
                String specimenName = specimen.getSpecimanName();

                for (MySampleTests test : specimen.getMySampleTests()) {
                    String sampleId = test.getSampleId();
                    String testCode = test.getTestCode();
                    String testName = test.getTestName();

                    rspMessage += "SPM||" + sampleId + "|" + specimenName + "|||||||||||||||||||||||\r";
                    rspMessage += "ORC|NW|||" + sampleId + "|\r";
                    rspMessage += "OBR|||" + testCode + "^" + testName + "|||\r";
                }
            }
        }

        rspMessage += "ERR|||0|^^^^^^|200^No error^HL70357|\r";
        // // System.out.println("rspMessage = " + rspMessage);
        return rspMessage;
    }

    private String generateRSP_K11ForQBP_Q11(String qbpMessage) {
        // // System.out.println("generateRSP_K11ForQBP_Q11");
        List<MyPatient> mps = generateListOfPatientSpecimanTestDataFromQBPcQ11cQBP_Q11(qbpMessage);
        return generateRSP_K11ForQBP_Q11(qbpMessage, mps);
    }

    private boolean addResultsFromMyResults(List<MyTestResult> mrs) {
        // // System.out.println("Adding Results extracted from Messge to LIMS");
        boolean ok = true;
        for (MyTestResult mr : mrs) {
            boolean thisOk = addResultToReport(mr.getSampleId(), mr.getTestStr(), mr.getResult(), mr.getUnit(), mr.getError());
            // // System.out.println("mr.getSampleId() = " + mr.getSampleId());
            // // System.out.println("thisOk = " + thisOk);
            if (!thisOk) {
                ok = false;
            }
        }
        return ok;
    }

    /**
     * Saves one result. A result that cannot be saved (unknown sample, no
     * matching test code, no matching component) is written to the server
     * log; the answer is false as before. A result that ends in an exception
     * is written to the log too, and the same exception is thrown.
     */
    public boolean addResultToReport(String sampleId, String testCodeFromUploadedDataBundle, String result, String unit, String error) {
        boolean saved;
        if (analyzerMessageRecorder != null) {
            analyzerMessageRecorder.resultReceived();
        }
        try {
            saved = saveResultToReport(sampleId, testCodeFromUploadedDataBundle, result);
        } catch (RuntimeException e) {
            UnsavedResultLog.log(resultSource, sampleId, testCodeFromUploadedDataBundle, result);
            noteMessageFault(e);
            throw e;
        }
        if (!saved) {
            UnsavedResultLog.log(resultSource, sampleId, testCodeFromUploadedDataBundle, result);
        } else {
            recordResultSaved();
        }
        return saved;
    }

    private boolean saveResultToReport(String sampleId, String testCodeFromUploadedDataBundle, String result) {
        Long sid;
        try {
            sid = Long.valueOf(sampleId);
        } catch (NumberFormatException e) {
            sid = 0l;
        }
        PatientSample ps = patientSampleFromId(sid);
        if (ps == null) {
            return false;
        }

        List<PatientSampleComponant> pscs = getPatientSampleComponents(ps);
        if (pscs == null) {
            return false;
        }
        List<PatientInvestigation> ptixs = getPatientInvestigations(pscs);
        if (ptixs == null || ptixs.isEmpty()) {
            return false;
        }

        // Skip an investigation if none of its report items match the incoming test code.
        // This prevents creating reports for unrelated tests that share the same sample
        // (e.g., Blood Picture should not get a report when only FBC results arrive).
        // This is decided before the transaction starts: only the ids of the matching ones are locked.
        List<PatientInvestigation> matching = new ArrayList<>();
        for (PatientInvestigation pi : ptixs) {
            if (hasItemForTestCode(reportedAsOf(pi.getInvestigation()), testCodeFromUploadedDataBundle)) {
                matching.add(pi);
            }
        }
        if (matching.isEmpty()) {
            return false;
        }

        final Long sampleIdForFile = sid;
        // One transaction for this result: all its investigations are locked in ascending id order,
        // and the values are all saved or none.
        return runLocked(idsOf(matching), locked -> {
            boolean temFlag = false;
            for (PatientInvestigation pi : locked) {
                if (saveResultInInvestigation(pi, ps, pscs, sampleIdForFile, testCodeFromUploadedDataBundle, result)) {
                    temFlag = true;
                }
            }
            return temFlag;
        });
    }

    /**
     * Checks all dynamic item types consistent with PatientReportBean.addPatientReportItemValuesForReport()
     * and excludes retired items to avoid stale codes causing false matches.
     */
    private boolean hasItemForTestCode(Investigation ix, String testCode) {
        for (InvestigationItem ii : ix.getReportItems()) {
            if (ii.isRetired()) {
                continue;
            }
            if (ii.getTest() != null
                    && (ii.getIxItemType() == InvestigationItemType.Value
                    || ii.getIxItemType() == InvestigationItemType.ReportImage)) {
                String codeFromDb = AnalyzerResultReceivingService.testCodeOf(ii);
                if (codeFromDb != null && codeFromDb.equalsIgnoreCase(testCode)) {
                    return true;
                }
            }
        }
        return false;
    }

    /**
     * Saves one result into the report of one locked patient investigation.
     * Call it only inside {@link AnalyzerResultReceivingService#runLocked}.
     *
     * @return true when a value was saved
     */
    private boolean saveResultInInvestigation(PatientInvestigation pi, PatientSample ps,
            List<PatientSampleComponant> pscs, Long sid, String testCodeFromUploadedDataBundle, String result) {
        boolean temFlag = false;
        final Investigation ix = reportedAsOf(pi.getInvestigation());
        Investigation singleComponentFormat = isSingleSampleComponentInvestigation(ix) ? ix : null;

        PatientReport rtpr = resultService.findOrCreateUnapprovedReport(pi, null, () -> createNewPatientReport(pi, ix));
        boolean valueToSave = false;
        for (PatientReportItemValue priv : rtpr.getPatientReportItemValues()) {
            if (priv.getInvestigationItem() != null && priv.getInvestigationItem().getTest() != null
                    && priv.getInvestigationItem().getIxItemType() == InvestigationItemType.ReportImage) {

                String testCodeFromDatabase = AnalyzerResultReceivingService.testCodeOf(priv.getInvestigationItem());
                if (testCodeFromDatabase != null && testCodeFromDatabase.equalsIgnoreCase(testCodeFromUploadedDataBundle)) {

                    for (PatientSampleComponant patientSampleComponant : pscs) {
                        if (sampleComponentMatches(patientSampleComponant, priv.getInvestigationItem(), pi, singleComponentFormat)) {

                            priv.setLobValue(result);
                            priv.setBaImage(base64TextToByteArray(result));

                            String fileType = extractImageTypeFromResult(result);
                            priv.setFileType(fileType);

                            String fileName = testCodeFromDatabase + sid;
                            if (!fileName.toLowerCase().matches(".*\\.(bmp|png|jpg|jpeg|jpe)$")) {
                                fileName += "." + fileType.toLowerCase();
                            }
                            priv.setFileName(fileName);

                            if (priv.getId() == null) {
                                patientReportItemValueFacade.create(priv);
                            } else {
                                patientReportItemValueFacade.edit(priv);
                            }
                            temFlag = true;
                            valueToSave = true;
                        }
                    }

                }

            }

            if (priv.getInvestigationItem() != null && priv.getInvestigationItem().getTest() != null
                    && priv.getInvestigationItem().getIxItemType() == InvestigationItemType.Value) {
                String testCodeFromDatabase = AnalyzerResultReceivingService.testCodeOf(priv.getInvestigationItem());
                if (testCodeFromDatabase != null && testCodeFromDatabase.equalsIgnoreCase(testCodeFromUploadedDataBundle)) {
                    for (PatientSampleComponant patientSampleComponant : pscs) {
                        if (sampleComponentMatches(patientSampleComponant, priv.getInvestigationItem(), pi, singleComponentFormat)) {
                            saveValue(priv, result);
                            temFlag = true;
                            valueToSave = true;
                        }
                    }

                    if (valueToSave == false) {
                        if (ps.getInvestigationComponant() == null || priv.getInvestigationItem().getSampleComponent() == null) {
                            saveValue(priv, result);
                            valueToSave = true;
                            temFlag = true;
                        } else if (priv.getInvestigationItem().getSampleComponent().equals(ps.getInvestigationComponant())) {
                            saveValue(priv, result);
                            temFlag = true;
                            valueToSave = true;
                        } else {
                            // Both ps.investigationComponant and priv.sampleComponent are set
                            // but they don't match - this row belongs to a different time point.
                            // Skip it; the correct row will be handled in a later iteration.
                        }
                    }

                }
            }

        }
        if (valueToSave) {
            rtpr.setDataEntered(true);
            rtpr.setDataEntryAt(new Date());
            rtpr.setDataEntryComments("Initial Results were taken from Analyzer through Middleware");
            prFacade.edit(rtpr);

            // The investigation and the bill change only when a value was saved.
            pi.setPerformed(true);
            pi.setPerformedAt(new Date());
            // An approved report of the investigation keeps the status of the investigation and of the bill.
            boolean approvedReportExists = resultService.hasApprovedReport(pi);
            if (!approvedReportExists) {
                pi.setStatus(PatientInvestigationStatus.REPORT_CREATED);
            }
            patientInvestigationFacade.edit(pi);

            if (!approvedReportExists && pi.getBillItem() != null && pi.getBillItem().getBill() != null) {
                Bill b = pi.getBillItem().getBill();
                b.setStatus(PatientInvestigationStatus.REPORT_CREATED);
                billFacade.edit(b);
            }
        }
        return temFlag;
    }

    private void saveValue(PatientReportItemValue priv, String result) {
        priv.setStrValue(result);
        priv.setDoubleValue(ResultNumber.parseOrNull(result));
        if (priv.getId() == null) {
            patientReportItemValueFacade.create(priv);
        } else {
            patientReportItemValueFacade.edit(priv);
        }
    }

    /**
     * A patient sample component matches a report item when both point to the
     * same investigation component. For a single-component investigation the
     * component stored at sample collection may come from an earlier report
     * format (the investigation's Reported As format was changed afterwards),
     * so any component of the same patient investigation is accepted there.
     * The fallback applies only to report items of that single-component
     * format; items of an older report (possibly multi-component) and
     * multi-component investigations (time points, different sample types)
     * keep the strict match.
     */
    private boolean sampleComponentMatches(PatientSampleComponant psc, InvestigationItem reportItem,
            PatientInvestigation pi, Investigation singleComponentFormat) {
        if (psc == null || reportItem == null) {
            return false;
        }
        Item componentFromSample = psc.getInvestigationComponant();
        Item componentFromReportItem = reportItem.getSampleComponent();
        if (componentFromSample != null && componentFromReportItem != null
                && componentFromSample.equals(componentFromReportItem)) {
            return true;
        }
        return singleComponentFormat != null
                && singleComponentFormat.equals(reportItem.getItem())
                && pi != null
                && pi.equals(psc.getPatientInvestigation());
    }

    private boolean isSingleSampleComponentInvestigation(Investigation ix) {
        if (ix == null || ix.isHasMoreThanOneComponant()) {
            return false;
        }
        Set<Item> components = new HashSet<>();
        for (InvestigationItem ii : ix.getReportItems()) {
            if (ii.isRetired() || ii.getSampleComponent() == null) {
                continue;
            }
            if (ii.getIxItemType() == InvestigationItemType.Value
                    || ii.getIxItemType() == InvestigationItemType.ReportImage) {
                components.add(ii.getSampleComponent());
            }
        }
        return components.size() <= 1;
    }

    public byte[] base64TextToByteArray(String base64Text) {
        if (base64Text == null || base64Text.isEmpty()) {
            return new byte[0];
        }
        // Remove the prefix regardless of image type
        String cleanedBase64 = base64Text.replaceFirst("^\\^Image\\^[A-Z]+\\^Base64\\^", "");
        return java.util.Base64.getDecoder().decode(cleanedBase64);
    }

    public boolean addResultToReportPrevious(String sampleId, String testStr, String result, String unit, String error) {
        // // System.out.println("Adding Individual Result To Report");
        // // System.out.println("testStr = " + testStr);
        // // System.out.println("result = " + result);
        boolean temFlag = false;
        Long sid;
        try {
            sid = Long.valueOf(sampleId);
        } catch (NumberFormatException e) {
            sid = 0l;
        }
        // // System.out.println("Sample ID = " + sid);
        PatientSample ps = patientSampleFromId(sid);
        // // System.out.println("Patient Sample = " + ps);
        if (ps == null) {
            return temFlag;
        }

        List<PatientSampleComponant> pscs = getPatientSampleComponents(ps);
        // // System.out.println("Patient Sample Component = " + pscs);
        if (pscs == null) {
            return temFlag;
        }
        List<PatientInvestigation> ptixs = getPatientInvestigations(pscs);
        // // System.out.println("Patient Investigations = " + ptixs);
        if (ptixs == null || ptixs.isEmpty()) {
            return temFlag;
        }
        for (PatientInvestigation pi : ptixs) {
            // // System.out.println("Patient Investigation = " + pi);

            Investigation ix = pi.getInvestigation();

            if (ix.getReportedAs() != null) {
                if (ix.getReportedAs() instanceof Investigation) {
                    ix = (Investigation) ix.getReportedAs();
                }
            }

            List<PatientReport> prs = new ArrayList<>();
            PatientReport tpr;
            tpr = getUnapprovedPatientReport(pi);
            // // System.out.println("Previous Unapproved Report = " + tpr);
            if (tpr == null) {
                tpr = createNewPatientReport(pi, ix);
            }
            prs.add(tpr);

            for (PatientReport rtpr : prs) {
                boolean valueToSave = false;
                // // System.out.println("Patient Report = " + rtpr);
                for (PatientReportItemValue priv : rtpr.getPatientReportItemValues()) {
                    // // System.out.println("Patient Report Item Value = " + priv);
                    if (priv.getInvestigationItem() != null && priv.getInvestigationItem().getTest() != null
                            && priv.getInvestigationItem().getIxItemType() == InvestigationItemType.Value) {
                        String test;
                        test = priv.getInvestigationItem().getResultCode();
                        // // System.out.println("Test Result Code from LIMS = " + test);
                        if (test == null || test.trim().equals("")) {
                            test = priv.getInvestigationItem().getTest().getCode().toUpperCase();
                            // // System.out.println("Test Code from Test = " + test);
                        }
                        // // System.out.println("Test Name from LIMS = " + test);
                        // // System.out.println("Test Name from HL7 Msg = " + testStr);
                        if (test.equalsIgnoreCase(testStr)) {
                            // // System.out.println("ps.getInvestigationComponant() = " + ps.getInvestigationComponant());
                            // // System.out.println("priv.getInvestigationItem().getSampleComponent() = " + priv.getInvestigationItem().getSampleComponent());
                            if (ps.getInvestigationComponant() == null || priv.getInvestigationItem().getSampleComponent() == null) {
                                // // System.out.println("1 result = " + result);
                                priv.setStrValue(result);
                                Double dbl = 0d;
                                try {
                                    dbl = Double.parseDouble(result);
                                } catch (Exception e) {
                                }
                                priv.setDoubleValue(dbl);
                                // // System.out.println("1 priv.getDoubleValue() = " + priv.getDoubleValue());
                                // // System.out.println("priv = " + priv.getId());
                                // // System.out.println("priv double value " + priv.getDoubleValue());
                                // // System.out.println("priv Str value = " + priv.getStrValue());
                                if (priv.getId() == null) {
                                    patientReportItemValueFacade.create(priv);
                                    // // System.out.println("1 new priv created = " + dbl);
                                } else {
                                    // // System.out.println("1 new priv Updates = " + dbl);
                                    patientReportItemValueFacade.edit(priv);
                                }
                                valueToSave = true;
                                temFlag = true;
                            } else if (priv.getInvestigationItem().getSampleComponent().equals(ps.getInvestigationComponant())) {
                                // // System.out.println("2 result = " + result);
                                priv.setStrValue(result);

                                Double dbl = 0d;
                                try {
                                    dbl = Double.parseDouble(result);
                                    // // System.out.println("2 dbl = " + dbl);
                                } catch (Exception e) {
                                }
                                priv.setDoubleValue(dbl);
                                // // System.out.println("2 priv.getDoubleValue() = " + priv.getDoubleValue());
                                if (priv.getId() == null) {
                                    // // System.out.println("2 new priv created = " + dbl);
                                    patientReportItemValueFacade.create(priv);
                                } else {
                                    // // System.out.println("2 new priv Updates = " + dbl);
                                    patientReportItemValueFacade.edit(priv);
                                }
                                temFlag = true;
                                valueToSave = true;
                            } else {
                                // // System.out.println("Else");
                            }

                        }
                    }

                }
                if (valueToSave) {
                    rtpr.setDataEntered(true);
                    rtpr.setDataEntryAt(new Date());
                    rtpr.setDataEntryComments("Initial Results were taken from Analyzer through Middleware");
                    prFacade.edit(rtpr);
                }
            }
        }

        return temFlag;
    }

    @EJB
    PatientReportItemValueFacade patientReportItemValueFacade;

    public List<MyTestResult> getResultsFromOUL_R22Message(String message) {
        System.err.println("getResultsFromOUL_R22Message");
//        // // System.out.println("message = " + message);
//        // // System.out.println("message Length = " + message.length());
//        // // System.out.println("message Type = " + HL7Utils.findMessageType(message));

        List<MyTestResult> results = new ArrayList<>();
        String[] segments = message.split("\\r");
//        // // System.out.println("segments Length = " + segments.length);

        String sampleId = null;

        for (int i = 0; i < segments.length; i++) {
            if (segments[i].startsWith("SPM")) {
                String[] fields = segments[i].split("\\|");
                String temSampleId = fields[2];
                sampleId = extractNumber(temSampleId);
                // // System.out.println("Sample ID from HL7 Message = " + sampleId);
            } else if (segments[i].startsWith("OBX")) {
                String[] fields = segments[i].split("\\|");

                if (fields.length > 14) { //Ensure there are enough fields before trying to access them
                    String[] testDetails = fields[3].split("\\^");
                    String testCode = testDetails[0];
                    // // System.out.println("Test Code from HL7 Message = " + testCode);
                    String result = fields[5];
                    // // System.out.println("Results extracted from HL7 Message = " + result);
                    String unit = fields[6];
                    // // System.out.println("Unit extracted from HL7 Message= " + unit);
                    String error = null;
                    if (fields.length > 15) {
                        error = fields[15];
                        // // System.out.println("Error in Extracing the message. Field Length is more than 15." + error);
                    }

                    MyTestResult testResult = new MyTestResult(sampleId, testCode, result, unit, error);
                    results.add(testResult);
                }
            }
        }
        return results;
    }

    public static String extractNumber(String str) {
        Pattern pattern = Pattern.compile("(\\d+)");
        Matcher matcher = pattern.matcher(str);
        StringBuilder number = new StringBuilder();
        while (matcher.find()) {
            number.append(matcher.group());
        }
        return number.toString();
    }

    private String extractImageTypeFromResult(String result) {
        if (result == null || result.isEmpty()) {
            return "BMP";
        }
        Pattern pattern = Pattern.compile("^\\^Image\\^([A-Z]+)\\^Base64\\^");
        Matcher matcher = pattern.matcher(result);
        if (matcher.find()) {
            String type = matcher.group(1);
            return type;
        }
        return "BMP";
    }

    public class MyTestResult {

        private String sampleId;
        private String testStr;
        private String result;
        private String unit;
        private String error;

        public MyTestResult(String sampleId, String testStr, String result, String unit, String error) {
            this.sampleId = sampleId;
            this.testStr = testStr;
            this.result = result;
            this.unit = unit;
            this.error = error;
        }

        // getters and setters for each attribute
        public String getSampleId() {
            return sampleId;
        }

        public void setSampleId(String sampleId) {
            this.sampleId = sampleId;
        }

        public String getTestStr() {
            return testStr;
        }

        public void setTestStr(String testStr) {
            this.testStr = testStr;
        }

        public String getResult() {
            return result;
        }

        public void setResult(String result) {
            this.result = result;
        }

        public String getUnit() {
            return unit;
        }

        public void setUnit(String unit) {
            this.unit = unit;
        }

        public String getError() {
            return error;
        }

        public void setError(String error) {
            this.error = error;
        }
    }
    
    @EJB
    PatientFacade patientFacade;
    @Inject
    ReportFormatController reportFormatController;

    public PatientReport createNewPatientReport(PatientInvestigation pi, Investigation ix) {
        //System.err.println("creating a new patient report");
        PatientReport r = null;
        if (pi != null && pi.getId() != null && ix != null) {
            r = new PatientReport();
            Patient pt = patientFacade.findWithoutCache(pi.getPatient().getId());
            
            r.setPatientName(pt.getPerson().getNameWithTitle());
            r.setPatientAge(pt.getAgeOnBilledDate(pi.getBillItem().getBill().getCreatedAt()));
            r.setPatientGender(pt.getPerson().getSex().getLabel());
            r.setCreatedAt(Calendar.getInstance(TimeZone.getTimeZone("IST")).getTime());
            r.setCreater(loggedUser);
            r.setReportType(ReportType.INTERFACE);
            r.setItem(ix);
            r.setDataEntryDepartment(loggedDepartment);
            r.setDataEntryInstitution(loggedInstitution);
            if (r.getTransInvestigation() != null) {
                if (r.getTransInvestigation().getReportFormat() != null) {
                    r.setReportFormat(r.getTransInvestigation().getReportFormat());
                } else {
                    ReportFormat nrf = reportFormatController.getValidReportFormat();
                    r.setReportFormat(nrf);
                }
            }
            
            prFacade.create(r);
            r.setPatientInvestigation(pi);
            prBean.addPatientReportItemValuesForReport(r);
            prFacade.edit(r);
        } else {
            // No faces context in a REST call: write to the server log only
            LOGGER.log(Level.WARNING, "No patient investigation or investigation to make a report for");
        }
        return r;
    }

    public PatientReport createNewPatientReport(PatientInvestigation pi, Investigation ix, DepartmentMachine deptAnalyzer, WebUser u) {
//        // // System.out.println("createNewPatientReport = ");
        PatientReport r = null;
        if (pi != null && pi.getId() != null && ix != null) {
            r = new PatientReport();
            Patient pt = patientFacade.findWithoutCache(pi.getPatient().getId());
            
            r.setPatientName(pt.getPerson().getNameWithTitle());
            r.setPatientAge(pt.getAgeOnBilledDate(pi.getBillItem().getBill().getCreatedAt()));
            r.setPatientGender(pt.getPerson().getSex().getLabel());
            r.setCreatedAt(Calendar.getInstance(TimeZone.getTimeZone("IST")).getTime());
            r.setCreater(loggedUser);
            r.setItem(ix);
            r.setReportType(ReportType.INTERFACE);
            r.setDataEntryDepartment(loggedDepartment);
            r.setDataEntryInstitution(loggedInstitution);
            r.setAutomated(Boolean.TRUE);
            r.setAutomatedAnalyzer(deptAnalyzer.getMachine());
            r.setAutomatedAt(new Date());
            r.setAutomatedDepartment(deptAnalyzer.getDepartment());
            r.setAutomatedInstitution(deptAnalyzer.getDepartment().getInstitution());
            r.setAutomatedUser(u);
            if (r.getTransInvestigation() != null) {
                if (r.getTransInvestigation().getReportFormat() != null) {
                    r.setReportFormat(r.getTransInvestigation().getReportFormat());
                } else {
                    ReportFormat nrf = reportFormatController.getValidReportFormat();
                    r.setReportFormat(nrf);
                }
            }
            prFacade.create(r);
            r.setPatientInvestigation(pi);
            prBean.addPatientReportItemValuesForReport(r);
            prFacade.edit(r);
        } else {
            // No faces context in a REST call: write to the server log only
            LOGGER.log(Level.WARNING, "No patient investigation or investigation to make a report for");
        }
        return r;
    }

    public Double getDefaultDoubleValue(InvestigationItem item, Patient patient) {
        //TODO: Create Logic
        return 0.0;
    }

    public String getDefaultVarcharValue(InvestigationItem item, Patient patient) {
        //TODO: Create Logic
        return "";
    }

    public String getDefaultMemoValue(InvestigationItem item, Patient patient) {
        //TODO: Create Logic
        return "";
    }

    public byte[] getDefaultImageValue(InvestigationItem item, Patient patient) {
        //TODO: Create Logic
        return null;
    }

//    public void addPatientReportItemValuesForReport(PatientReport ptReport) {
//        String sql = "";
//        Investigation temIx = (Investigation) ptReport.getItem();
//        for (ReportItem ii : temIx.getReportItems()) {
//            PatientReportItemValue val = null;
//            if ((ii.getIxItemType() == InvestigationItemType.Value || ii.getIxItemType() == InvestigationItemType.Calculation || ii.getIxItemType() == InvestigationItemType.Flag || ii.getIxItemType() == InvestigationItemType.Template) && ii.isRetired() == false) {
//                if (ptReport.getId() == null || ptReport.getId() == 0) {
//
//                    val = new PatientReportItemValue();
//                    if (ii.getIxItemValueType() == InvestigationItemValueType.Varchar) {
//                        val.setStrValue(getDefaultVarcharValue((InvestigationItem) ii, ptReport.getPatientInvestigation().getPatient()));
//                    } else if (ii.getIxItemValueType() == InvestigationItemValueType.Memo) {
//                        val.setLobValue(getDefaultMemoValue((InvestigationItem) ii, ptReport.getPatientInvestigation().getPatient()));
//                    } else if (ii.getIxItemValueType() == InvestigationItemValueType.Double) {
//                        val.setDoubleValue(getDefaultDoubleValue((InvestigationItem) ii, ptReport.getPatientInvestigation().getPatient()));
//                    } else if (ii.getIxItemValueType() == InvestigationItemValueType.Image) {
//                        val.setBaImage(getDefaultImageValue((InvestigationItem) ii, ptReport.getPatientInvestigation().getPatient()));
//                    } else {
//                    }
//                    val.setInvestigationItem((InvestigationItem) ii);
//                    val.setPatient(ptReport.getPatientInvestigation().getPatient());
//                    val.setPatientEncounter(ptReport.getPatientInvestigation().getEncounter());
//                    val.setPatientReport(ptReport);
//                    // ptReport.getPatientReportItemValues().add(val);
//                    ////// // // // System.out.println("New value added to pr teport" + ptReport);
//
//                } else {
//                    sql = "select i from PatientReportItemValue i where i.patientReport=:ptRp"
//                            + " and i.investigationItem=:inv ";
//                    HashMap hm = new HashMap();
//                    hm.put("ptRp", ptReport);
//                    hm.put("inv", ii);
//                    val = ptRivFacade.findFirstByJpql(sql, hm);
//                    if (val == null) {
//                        ////// // // // System.out.println("val is null");
//                        val = new PatientReportItemValue();
//                        if (ii.getIxItemValueType() == InvestigationItemValueType.Varchar) {
//                            val.setStrValue(getDefaultVarcharValue((InvestigationItem) ii, ptReport.getPatientInvestigation().getPatient()));
//                        } else if (ii.getIxItemValueType() == InvestigationItemValueType.Memo) {
//                            val.setLobValue(getDefaultMemoValue((InvestigationItem) ii, ptReport.getPatientInvestigation().getPatient()));
//                        } else if (ii.getIxItemValueType() == InvestigationItemValueType.Double) {
//                            val.setDoubleValue(getDefaultDoubleValue((InvestigationItem) ii, ptReport.getPatientInvestigation().getPatient()));
//                        } else if (ii.getIxItemValueType() == InvestigationItemValueType.Image) {
//                            val.setBaImage(getDefaultImageValue((InvestigationItem) ii, ptReport.getPatientInvestigation().getPatient()));
//                        } else {
//                        }
//                        val.setInvestigationItem((InvestigationItem) ii);
//                        val.setPatient(ptReport.getPatientInvestigation().getPatient());
//                        val.setPatientEncounter(ptReport.getPatientInvestigation().getEncounter());
//                        val.setPatientReport(ptReport);
//                        //ptReport.getPatientReportItemValues().add(val);
//                        ////// // // // System.out.println("value added to pr teport" + ptReport);
//
//                    }
//
//                }
//            } else if (ii.getIxItemType() == InvestigationItemType.DynamicLabel && ii.isRetired() == false) {
//                if (ptReport.getId() == null || ptReport.getId() == 0) {
//
//                    val = new PatientReportItemValue();
//                    val.setStrValue(getPatientDynamicLabel((InvestigationItem) ii, ptReport.getPatientInvestigation().getPatient()));
//                    val.setInvestigationItem((InvestigationItem) ii);
//                    val.setPatient(ptReport.getPatientInvestigation().getPatient());
//                    val.setPatientEncounter(ptReport.getPatientInvestigation().getEncounter());
//                    val.setPatientReport(ptReport);
//                    // ptReport.getPatientReportItemValues().add(val);
//                    ////// // // // System.out.println("New value added to pr teport" + ptReport);
//
//                } else {
//                    sql = "select i from PatientReportItemValue i where i.patientReport.id = " + ptReport.getId() + " and i.investigationItem.id = " + ii.getId() + " and i.investigationItem.ixItemType = com.divudi.core.data.InvestigationItemType.Value";
//                    val = ptRivFacade.findFirstByJpql(sql);
//                    if (val == null) {
//                        val = new PatientReportItemValue();
//                        val.setStrValue(getPatientDynamicLabel((InvestigationItem) ii, ptReport.getPatientInvestigation().getPatient()));
//                        val.setInvestigationItem((InvestigationItem) ii);
//                        val.setPatient(ptReport.getPatientInvestigation().getPatient());
//                        val.setPatientEncounter(ptReport.getPatientInvestigation().getEncounter());
//                        val.setPatientReport(ptReport);
//                        // ptReport.getPatientReportItemValues().add(val);
//                        ////// // // // System.out.println("value added to pr teport" + ptReport);
//
//                    }
//
//                }
//            }
//
//            if (val != null) {
//
//                ptRivFacade.create(val);
//
//                ptReport.getPatientReportItemValues().add(val);
//            }
//        }
//    }
    public String getPatientDynamicLabel(InvestigationItem ii, Patient p) {
        String dl;
        String sql;
        dl = ii.getName();

        long ageInDays = com.divudi.core.util.CommonFunctions.calculateAgeInDays(p.getPerson().getDob(), Calendar.getInstance().getTime());
        sql = "select f from InvestigationItemValueFlag f where  f.fromAge < " + ageInDays + " and f.toAge > " + ageInDays + " and f.investigationItemOfLabelType.id = " + ii.getId();
        List<InvestigationItemValueFlag> fs = iivfFacade.findByJpql(sql);
        for (InvestigationItemValueFlag f : fs) {
            if (f.getSex() == p.getPerson().getSex()) {
                dl = f.getFlagMessage();
            }
        }
        return dl;
    }

    public PatientReport getUnapprovedPatientReport(PatientInvestigation pi) {
        String j = "select r from PatientReport r "
                + " where r.patientInvestigation = :pi "
                + " and r.retired != true "
                + " and (r.approved = :a or r.approved is null) "
                + " order by r.id desc";

        Map m = new HashMap();
        m.put("pi", pi);
        m.put("a", false);
        PatientReport r = prFacade.findFirstByJpql(j, m);
        return r;
    }

    public PatientReport getUnsavedPatientReport(PatientInvestigation pi) {
        //Retired Reports are not excluded
        String j = "select r from PatientReport r "
                + " where r.patientInvestigation = :pi"
                + " and r.retired=false "
                + " and (r.dataEntered = :a or r.dataEntered is null) "
                + " order by r.id desc";
        Map m = new HashMap();
        m.put("pi", pi);
        m.put("a", false);
        PatientReport r = prFacade.findFirstByJpql(j, m);
        return r;
    }

    private List<PatientInvestigation> getPatientInvestigations(List<PatientSampleComponant> pscs) {
        Set<PatientInvestigation> ptixhs = new HashSet<>();
        for (PatientSampleComponant psc : pscs) {
            ptixhs.add(psc.getPatientInvestigation());
        }
        List<PatientInvestigation> ptixs = new ArrayList<>(ptixhs);
        return ptixs;
    }

    private List<MyPatient> generateListOfPatientSpecimanTestDataFromQBPcQ11cQBP_Q11(String qBPcQ11cQBP_Q11) {
        List<String> samplesIdentifiers = getSampleIdentifiersFromqBPcQ11cQBP_Q11(qBPcQ11cQBP_Q11);
        List<MyPatient> mps = new ArrayList<>();
        for (String sid : samplesIdentifiers) {

            PatientSample ps = patientSampleFromId(sid);
            if (ps == null) {
                continue;
            }

            if (ps.getPatient() == null || ps.getPatient().getPerson() == null) {
                // // System.out.println("No patient");
                continue;
            }

            List<PatientSampleComponant> pscs = getPatientSampleComponents(ps);
            if (pscs == null || pscs.isEmpty()) {
                // // System.out.println("PSCS NULL OR EMPTY");
                continue;
            }

            MyPatient p = new MyPatient();
            MySpeciman s = new MySpeciman();
            MySampleTests t;

            p.setPatientId(ps.getPatient().getId() + "");
            p.setPatientName(ps.getPatient().getPerson().getNameWithTitle());

            for (PatientSampleComponant c : pscs) {
                for (InvestigationItem tii : c.getPatientInvestigation().getInvestigation().getReportItems()) {
                    if (tii.getIxItemType() == InvestigationItemType.Value) {
                        String sampleTypeName;
                        String samplePriority;
                        if (tii.getSample() != null) {
                            sampleTypeName = tii.getSample().getName();
                        } else {
                            sampleTypeName = "serum";
                        }
                        if (tii.getItem().getPriority() != null) {
                            samplePriority = tii.getItem().getPriority().toString();
                        } else {
                            samplePriority = (Priority.NORMAL).toString();
                        }
                        MySpeciman ms = new MySpeciman();
                        ms.setSpecimanName(sampleTypeName);
                        if (tii.getItem().isHasMoreThanOneComponant()) {
                            if (tii.getTest() != null && !tii.getTest().getName().trim().equals("")) {
                                if (tii.getSampleComponent().equals(ps.getInvestigationComponant())) {
                                    t = new MySampleTests();
                                    t.setTestCode(tii.getTest().getCode());
                                    t.setTestName(tii.getTest().getName());
                                    t.setSampleId(sid);
                                    ms.getMySampleTests().add(t);
                                }
                            }
                        } else {
                            if (tii.getTest() != null && !tii.getTest().getName().trim().equals("")) {
                                t = new MySampleTests();
                                t.setTestCode(tii.getTest().getCode());
                                t.setTestName(tii.getTest().getName());
                                t.setSampleId(sid);
                                ms.getMySampleTests().add(t);
                            }
                        }
                        p.getMySpecimans().add(s);
                    }
                }
            }
            mps.add(p);
        }
        // // System.out.println("mps = " + mps.size());
        return mps;
    }

    public PatientSample patientSampleFromId(String id) {
        Long pid = 0l;
        try {
            pid = Long.valueOf(id);
        } catch (NumberFormatException e) {
            // // System.out.println("e = " + e);
        }
        return patientSampleFacade.find(pid);
    }

    public PatientSample patientSampleFromId(Long id) {
        PatientSample ps = patientSampleFacade.find(id);
        if (ps != null) {
            return ps;
        }
        String j = "Select ps "
                + " from PatientSample ps "
                + " where ps.sampleId=:sid ";
        Map m = new HashMap<>();
        m.put("sid", id);
        return patientSampleFacade.findFirstByJpql(j, m);
    }

    public List<PatientSampleComponant> getPatientSampleComponents(PatientSample ps) {
        String j = "select psc from PatientSampleComponant psc where psc.patientSample = :ps";
        Map m = new HashMap();
        m.put("ps", ps);
        return patientSampleComponantFacade.findByJpql(j, m);
    }

    private boolean isValidCredentials(String username, String password) {
        WebUser requestSendingUser = findRequestSendingUser(username, password);

        if (requestSendingUser != null) {
            rememberSender(requestSendingUser);
            return true;
        } else {
            loggedUser = null;
            loggedDepartment = null;
            loggedInstitution = null;
            return false;
        }

    }

    @POST
    @Consumes(MediaType.APPLICATION_JSON)
    @Path("/login")
    @Produces(MediaType.APPLICATION_JSON)
    public Response login(LoginRequest request) {
        // // System.out.println("login");
        String username = request.getUsername();
        String password = request.getPassword();

        // Validate the username and password, such as checking them against a database or LDAP directory
        WebUser requestSendingUser = findRequestSendingUser(username, password);

        if (requestSendingUser != null) {
            return Response.ok().build();
        } else {
            return Response.status(Response.Status.UNAUTHORIZED).build();
        }
    }

    public WebUser findRequestSendingUser(String temUserName, String temPassword) {
        return apiUserAuthenticationService.authenticateMachine(temUserName, temPassword,
                ApiUserAuthenticationService.clientIpOf(servletRequest));
    }

    /**
     * Remembers the user who sent the message, with the department and the
     * institution of that user. New reports of this request carry them as
     * their creator and data entry place. Call it after every successful
     * authentication of a result receiving address.
     */
    public void rememberSender(WebUser sender) {
        loggedUser = sender;
        loggedDepartment = sender == null ? null : sender.getDepartment();
        loggedInstitution = sender == null ? null : sender.getInstitution();
    }

    /**
     * Runs the work in one transaction while the patient investigations are
     * locked (see {@link AnalyzerResultReceivingService}). A failure of the
     * work is thrown as the original failure, with its original text.
     */
    private <T> T runLocked(Collection<Long> patientInvestigationIds,
            AnalyzerResultReceivingService.LockedWork<T> work) {
        try {
            return resultService.runLocked(patientInvestigationIds, work);
        } catch (AnalyzerResultSaveException e) {
            throw e.getOriginal();
        }
    }

    private static List<Long> idsOf(Collection<PatientInvestigation> investigations) {
        List<Long> ids = new ArrayList<>();
        for (PatientInvestigation pi : investigations) {
            ids.add(pi.getId());
        }
        return ids;
    }

    private static Investigation reportedAsOf(Investigation ix) {
        if (ix.getReportedAs() != null && ix.getReportedAs() instanceof Investigation) {
            return (Investigation) ix.getReportedAs();
        }
        return ix;
    }

    /**
     * The analyzer or address that sends the results of this request. It is
     * written to the server log with a result that cannot be saved.
     */
    public void setResultSource(String resultSource) {
        this.resultSource = resultSource;
    }

    public WebUser getLoggedUser() {
        return loggedUser;
    }

    public void setLoggedUser(WebUser loggedUser) {
        this.loggedUser = loggedUser;
    }

    public Department getLoggedDepartment() {
        return loggedDepartment;
    }

    public void setLoggedDepartment(Department loggedDepartment) {
        this.loggedDepartment = loggedDepartment;
    }

    public Institution getLoggedInstitution() {
        return loggedInstitution;
    }

    public void setLoggedInstitution(Institution loggedInstitution) {
        this.loggedInstitution = loggedInstitution;
    }

    public List<String> generateTestCodesForAnalyzer(String sampleId, String sendingAnalyzerName) {
        PatientSample ps = patientSampleFromId(sampleId);
        if (ps == null) {
            return null;
        }

        List<PatientSampleComponant> pscs = getPatientSampleComponents(ps);
        if (pscs == null || pscs.isEmpty()) {
            return null;
        }

        List<String> tests = new ArrayList<>();

        for (PatientSampleComponant c : pscs) {
            // // System.out.println("c = " + c);
            Investigation myIx = c.getPatientInvestigation().getInvestigation();

            if (myIx == null) {
                return null;
            }

            if (myIx.getReportedAs() != null) {
                if (myIx.getReportedAs() instanceof Investigation) {
                    myIx = (Investigation) myIx.getReportedAs();
                }
            }

            for (InvestigationItem tii : myIx.getReportItems()) {
                if (tii.getIxItemType() == InvestigationItemType.Value) {
                    String sampleTypeName;
                    String samplePriority;

                    if (tii.getItem() == null) {
                        continue;
                    }

                    if (tii.getSample() != null) {
                        sampleTypeName = tii.getSample().getName();
                    } else {
                        sampleTypeName = "serum";
                    }
                    if (tii.getItem().getPriority() != null) {
                        samplePriority = tii.getItem().getPriority().toString();
                    } else {
                        samplePriority = (Priority.NORMAL).toString();
                    }
                    MySpeciman ms = new MySpeciman();
                    ms.setSpecimanName(sampleTypeName);
                    if (tii.getItem().isHasMoreThanOneComponant()) {
                        if (tii.getTest() != null && !tii.getTest().getName().trim().equals("")) {
                            if (tii.getSampleComponent().equals(c.getInvestigationComponant())) {
                                if (tii.getMachine().getName().equalsIgnoreCase(sendingAnalyzerName)) {
                                    tests.add(tii.getTest().getCode());
                                    updateStatusToPeformed(c);
                                }
//                                tests.add(tii.getTest().getName());

                            }
                        }
                    } else {
                        if (tii.getTest() != null && !tii.getTest().getName().trim().equals("")) {
                            if (tii.getMachine().getName().equalsIgnoreCase(sendingAnalyzerName)) {
                                tests.add(tii.getTest().getCode());
                                updateStatusToPeformed(c);
                            }

                        }
                    }
                }
            }
        }
        Set<String> uniqueTests = new HashSet<>(tests);
        List<String> uniqueTestList = new ArrayList<>(uniqueTests);
        return uniqueTestList;
    }

    public void updateStatusToPeformed(PatientSampleComponant psc) {
        if (psc == null) {
            return;
        }
        if (psc.getPatientInvestigation() == null) {
            return;
        }
        PatientInvestigation pi = psc.getPatientInvestigation();
        pi.setStatus(PatientInvestigationStatus.SAMPLE_INTERFACED);
        pi.setPerformed(true);
//            pi.setPerformDepartment(sessionController.getDepartment());
//            pi.setPerformInstitution(sessionController.getInstitution());
        pi.setPerformedAt(new Date());
//            pi.setPerformedUser(sessionController.getLoggedUser());
        patientInvestigationFacade.edit(pi);
        if (pi.getBillItem() == null) {
            return;
        }
        if (pi.getBillItem().getBill() == null) {
            return;
        }
        Bill b = pi.getBillItem().getBill();
        b.setStatus(PatientInvestigationStatus.SAMPLE_INTERFACED);
        billFacade.edit(b);
        if (psc.getSample() == null) {
            return;
        }
        PatientSample ps = psc.getPatientSample();
        ps.setStatus(PatientInvestigationStatus.SAMPLE_INTERFACED);
        ps.setSentToAnalyzer(Boolean.TRUE);
        ps.setSentToAnalyzerAt(new Date());
        //TODO: Add other fields
        patientSampleFacade.edit(ps);

    }

    public List<String> generateTestCodesForAnalyzer(String sampleId) {
        // // System.out.println("generateTestCodesForAnalyzer");
        PatientSample ps = patientSampleFromId(sampleId);
        // // System.out.println("ps = " + ps);
        if (ps == null) {
            // // System.out.println("No PS");
            return null;
        }

        List<PatientSampleComponant> pscs = getPatientSampleComponents(ps);
        // // System.out.println("pscs = " + pscs);
        if (pscs == null || pscs.isEmpty()) {
            // // System.out.println("PSCS NULL OR EMPTY");
            return null;
        }

        List<String> tests = new ArrayList<>();

        for (PatientSampleComponant c : pscs) {
            // // System.out.println("c = " + c);
            Investigation myIx = c.getPatientInvestigation().getInvestigation();

            if (myIx == null) {
                return null;
            }

            if (myIx.getReportedAs() != null) {
                if (myIx.getReportedAs() instanceof Investigation) {
                    myIx = (Investigation) myIx.getReportedAs();
                }
            }

            for (InvestigationItem tii : myIx.getReportItems()) {
                // // System.out.println("tii = " + tii);
                if (tii.getIxItemType() == InvestigationItemType.Value) {
                    String sampleTypeName;
                    String samplePriority;
                    if (tii.getSample() != null) {
                        sampleTypeName = tii.getSample().getName();
                    } else {
                        sampleTypeName = "serum";
                    }
                    if (tii.getItem().getPriority() != null) {
                        samplePriority = tii.getItem().getPriority().toString();
                    } else {
                        samplePriority = (Priority.NORMAL).toString();
                    }
                    MySpeciman ms = new MySpeciman();
                    ms.setSpecimanName(sampleTypeName);
                    if (tii.getItem().isHasMoreThanOneComponant()) {
                        // // System.out.println("tti = " + tii);
                        if (tii.getTest() != null && !tii.getTest().getName().trim().equals("")) {
                            if (tii.getSampleComponent().equals(ps.getInvestigationComponant())) {

                                tests.add(tii.getTest().getCode());
                                // // System.out.println("1. tii.getTest().getCode() = " + tii.getTest().getCode());
                                tests.add(tii.getTest().getName());

                            }
                        }
                    } else {
                        if (tii.getTest() != null && !tii.getTest().getName().trim().equals("")) {
                            tests.add(tii.getTest().getCode());
                            // // System.out.println("1. tii.getTest().getCode() = " + tii.getTest().getCode());

                        }
                    }
                }
            }
        }
        // // System.out.println("tests = " + tests);
        return tests;
    }

    private static class MySampleTests {

        private String sampleId;
        private String testCode;
        private String testName;

        public MySampleTests() {
        }

        public String getSampleId() {
            return sampleId;
        }

        public void setSampleId(String sampleId) {
            this.sampleId = sampleId;
        }

        public String getTestCode() {
            return testCode;
        }

        public void setTestCode(String testCode) {
            this.testCode = testCode;
        }

        public String getTestName() {
            return testName;
        }

        public void setTestName(String testName) {
            this.testName = testName;
        }

    }

    private static class MyPatient {

        private String patientName;
        private String patientId;
        private List<MySpeciman> mySpecimans;

        public String getPatientName() {
            return patientName;
        }

        public void setPatientName(String patientName) {
            this.patientName = patientName;
        }

        public String getPatientId() {
            return patientId;
        }

        public void setPatientId(String patientId) {
            this.patientId = patientId;
        }

        public List<MySpeciman> getMySpecimans() {
            if (mySpecimans == null) {
                mySpecimans = new ArrayList<>();
            }
            return mySpecimans;
        }

        public void setMySpecimans(List<MySpeciman> mySpecimans) {
            this.mySpecimans = mySpecimans;
        }

    }

    private static class MySpeciman {

        private String specimanName;
        private List<MySampleTests> mySampleTests;

        public String getSpecimanName() {
            return specimanName;
        }

        public void setSpecimanName(String specimanName) {
            this.specimanName = specimanName;
        }

        public List<MySampleTests> getMySampleTests() {
            if (mySampleTests == null) {
                mySampleTests = new ArrayList<>();
            }
            return mySampleTests;
        }

        public void setMySampleTests(List<MySampleTests> mySampleTests) {
            this.mySampleTests = mySampleTests;
        }

    }

}
