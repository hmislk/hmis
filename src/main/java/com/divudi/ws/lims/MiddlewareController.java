package com.divudi.ws.lims;

import com.divudi.bean.common.SecurityController;
import com.divudi.core.data.lab.Analyzer;
import java.util.ArrayList;
import com.divudi.core.entity.WebUser;
import com.divudi.core.entity.lab.PatientSample;
import com.divudi.core.facade.PatientSampleFacade;
import com.divudi.core.facade.WebUserFacade;
import javax.inject.Inject;
import javax.ws.rs.GET;
import javax.ws.rs.Consumes;
import javax.ws.rs.POST;
import javax.ws.rs.Path;
import javax.ws.rs.Produces;
import javax.ws.rs.core.MediaType;
import javax.servlet.http.HttpServletRequest;
import javax.ws.rs.core.Response;
import com.google.gson.Gson;
import org.carecode.lims.libraries.PatientDataBundle;
import org.carecode.lims.libraries.OrderRecord;
import org.carecode.lims.libraries.PatientRecord;
import org.carecode.lims.libraries.QueryRecord;
import java.util.Arrays;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import com.divudi.service.ApiUserAuthenticationService;
import com.divudi.service.lab.AnalyzerMessageDraft;
import com.divudi.service.lab.AnalyzerMessageRecorder;
import javax.ejb.EJB;
import org.carecode.lims.libraries.AnalyzerDetails;
import org.carecode.lims.libraries.DataBundle;
import org.carecode.lims.libraries.ResultsRecord;

@Path("/middleware")
public class MiddlewareController {

    @EJB
    WebUserFacade webUserFacade;
    @EJB
    private ApiUserAuthenticationService apiUserAuthenticationService;
    @Inject
    private HttpServletRequest servletRequest;
    @EJB
    PatientSampleFacade patientSampleFacade;

    @Inject
    LimsMiddlewareController limsMiddlewareController;
    @Inject
    private AnalyzerMessageRecorder analyzerMessageRecorder;

    private static final Gson gson = new Gson();

    @GET
    @Produces(MediaType.TEXT_PLAIN)
    public Response checkService() {
        return Response.ok("Middleware service is working").build();
    }

    @GET
    @Path("/test")
    @Produces(MediaType.TEXT_PLAIN)
    public Response checkServiceTest() {
        return Response.ok("Middleware service is working").build();
    }

    @POST
    @Path("/test_orders_for_sample_requests")
    @Consumes(MediaType.APPLICATION_JSON)
    @Produces(MediaType.APPLICATION_JSON)
    public Response processTestOrdersForSampleRequests(String jsonInput) {
        try {
            // Deserialize the incoming JSON into QueryRecord
            System.out.println("Deserializing JSON input...");
// Deserialize the incoming JSON into QueryRecord
            // Deserialize the incoming JSON into QueryRecord
            DataBundle dataBundle = gson.fromJson(jsonInput, DataBundle.class);
            // Same credential check as test_results
            if (dataBundle == null || dataBundle.getMiddlewareSettings() == null
                    || dataBundle.getMiddlewareSettings().getLimsSettings() == null) {
                return Response.status(Response.Status.UNAUTHORIZED).build();
            }
            WebUser requestSendingUser
                    = findRequestSendingUser(dataBundle.getMiddlewareSettings().getLimsSettings().getUsername(),
                            dataBundle.getMiddlewareSettings().getLimsSettings().getPassword());
            if (requestSendingUser == null) {
                return Response.status(Response.Status.UNAUTHORIZED).build();
            }
            String analyzerName = dataBundle.getMiddlewareSettings().getAnalyzerDetails().getAnalyzerName();
            QueryRecord queryRecord = dataBundle.getQueryRecords().get(0);

            if (queryRecord == null) {
                return Response.status(Response.Status.BAD_REQUEST).entity("Invalid input data").build();
            }

            // Logic to create a PatientDataBundle based on the QueryRecord
            PatientDataBundle pdb = new PatientDataBundle();

            System.out.println("Generating test codes for analyzer...");
            List<String> testNames = limsMiddlewareController.generateTestCodesForAnalyzer(queryRecord.getSampleId(), analyzerName);
            if (testNames == null || testNames.isEmpty()) {
                testNames = Arrays.asList("");
            }

            System.out.println("Fetching patient sample for Sample ID: " + queryRecord.getSampleId());
            PatientSample ptSample = limsMiddlewareController.patientSampleFromId(queryRecord.getSampleId());
            if (ptSample == null) {
                return Response.status(Response.Status.INTERNAL_SERVER_ERROR).entity("Patient sample not found").build();
            }

            OrderRecord or = new OrderRecord(0, queryRecord.getSampleId(), testNames, "S", new Date(), "testInformation");
            pdb.getOrderRecords().add(or);

            System.out.println("Creating PatientRecord...");
            if (ptSample.getPatient() == null) {
                return Response.status(Response.Status.INTERNAL_SERVER_ERROR).entity("Invalid patient data").build();
            }
            if (ptSample.getPatient().getPerson() == null) {
                return Response.status(Response.Status.INTERNAL_SERVER_ERROR).entity("Invalid person data").build();
            }
            String referringDoc = "";
            
            if (ptSample.getBill() == null) {
                return Response.status(Response.Status.INTERNAL_SERVER_ERROR).entity("Invalid bill data").build();
            }
            
            if (ptSample.getBill() == null || ptSample.getBill().getReferredBy() == null || ptSample.getBill().getReferredBy().getPerson() == null) {

            } else {
                referringDoc = ptSample.getBill().getReferredBy().getPerson().getNameWithTitle();
            }
            
            

            System.out.println("AA");

            PatientRecord pr = new PatientRecord(0,
                    extractLastFromBillNumber(ptSample.getBill().getDeptId()),
                    ptSample.getIdStr(),
                    ptSample.getPatient().getPerson().getNameWithTitle(),
                    "", ptSample.getPatient().getPerson().getSex().getLabel(),
                    "", null,
                    ptSample.getPatient().getPerson().getAddress(),
                    ptSample.getPatient().getPerson().getPhone(),
                    referringDoc);
            pdb.setPatientRecord(pr);
            // Convert the PatientDataBundle to JSON and send it in the response
            // Convert the PatientDataBundle to JSON and send it in the response
            System.out.println("BB");
            // Convert the PatientDataBundle to JSON and send it in the response

            String jsonResponse = gson.toJson(pdb);
            return Response.ok(jsonResponse).build();
        } catch (Exception e) {
            e.printStackTrace();
            return Response.status(Response.Status.INTERNAL_SERVER_ERROR).entity("An error occurred").build();
        }
    }
    
    private static String extractLastFromBillNumber(String input) {
        if (input == null || !input.contains("/")) {
            return input; // return as-is if null or no slashes
        }
        int last = input.lastIndexOf('/');
        String lastPart = input.substring(last + 1);
        String billNumber = lastPart.replaceFirst("^0+", "");
        return billNumber;
    }

    @POST
    @Path("/test_results")
    @Consumes(MediaType.APPLICATION_JSON)
    @Produces(MediaType.APPLICATION_JSON)
    public Response receivePatientResults(String jsonInput) {
        try {
            return receiveAndProcessPatientResults(jsonInput);
        } finally {
            finishMessageRecord();
        }
    }

    private Response receiveAndProcessPatientResults(String jsonInput) {
        System.out.println("receivePatientResults");
        try {
            Gson gson = new Gson();
            DataBundle dataBundle = gson.fromJson(jsonInput, DataBundle.class);
            if (dataBundle != null) {

                WebUser requestSendingUser
                        = findRequestSendingUser(dataBundle.getMiddlewareSettings().getLimsSettings().getUsername(),
                                dataBundle.getMiddlewareSettings().getLimsSettings().getPassword());

                System.out.println("requestSendingUser = " + requestSendingUser);

                if (requestSendingUser == null) {
                    return Response.status(Response.Status.UNAUTHORIZED).build();
                }
                // New reports carry the sender as creator, with the department and the institution of the sender
                limsMiddlewareController.rememberSender(requestSendingUser);
                recordReceivedMessage(jsonInput, dataBundle, requestSendingUser);

                AnalyzerDetails analyzerDetails = dataBundle.getMiddlewareSettings().getAnalyzerDetails();
                limsMiddlewareController.setResultSource(analyzerDetails.getAnalyzerName());
                System.out.println("analyzerDetails = " + analyzerDetails);
                Analyzer analyzer = Analyzer.valueOf(analyzerDetails.getAnalyzerName().replace(" ", "_")); // Ensuring enum compatibility
                System.out.println("analyzer = " + analyzer);
                switch (analyzer) {
                    case Dimension_Clinical_Chemistry_System:
                        return processDimensionClinicalChemistrySystem(dataBundle);
                    case Gallery_Indiko:
                        return processGalleryIndiko(dataBundle);
                    case Celltac_MEK:
                        return processCelltacMEK(dataBundle);
                    case BA400:
                        return processBA400(dataBundle);
                    case Sysmex_XS_Series:
//                         return processSysmexXSSeries(dataBundle);
                    case BioRadD10:
                    case MaglumiX3HL7:
                    case MindrayBC5150:
                    case IndikoPlus:
                    case SmartLytePlus:
                    case SwelabLumi:
                    case HumaCount5D:
                    case HumaLyte:
                    case HumaStar600:
                    case XL_200:
                    case AIA_360:
                    case MindrayCL1000i:
                    case AutoLumo:
                        System.out.println("going to direct to processResultsCommon");
                        return processResultsCommon(dataBundle);
                    default:
                        throw new IllegalArgumentException("Unsupported analyzer type: " + analyzerDetails.getAnalyzerName());
                }
            } else {
                return Response.status(Response.Status.BAD_REQUEST)
                        .entity("{\"status\":\"error\",\"message\":\"Invalid or missing data bundle.\"}")
                        .build();
            }
        } catch (Exception e) {
            e.printStackTrace();
            noteMessageFault(e);
            return Response.status(Response.Status.INTERNAL_SERVER_ERROR)
                    .entity("{\"status\":\"error\",\"message\":\"An error occurred while processing results: " + e.getMessage() + "\"}")
                    .build();
        }
    }

    /**
     * Saves the raw message (issue 27236): after the login check, with no login
     * data in the text. Never throws and never changes the answer.
     */
    private void recordReceivedMessage(String jsonInput, DataBundle dataBundle, WebUser sender) {
        if (analyzerMessageRecorder == null) {
            return;
        }
        try {
            AnalyzerMessageDraft d = new AnalyzerMessageDraft();
            d.endpoint = "middleware/test_results";
            d.user = sender;
            d.ipAddress = ApiUserAuthenticationService.clientIpOf(servletRequest);
            AnalyzerDetails a = dataBundle.getMiddlewareSettings().getAnalyzerDetails();
            if (a != null) {
                d.analyzerText = joinNonEmpty(a.getAnalyzerName(), a.getAnalyzerId(), a.getDepartmentAnalyzerId(), a.getSerialNumber());
                d.departmentMachineId = a.getDepartmentAnalyzerId();
                d.machineId = a.getAnalyzerId();
            }
            List<ResultsRecord> records = dataBundle.getResultsRecords();
            int count = 0;
            boolean allTimed = true;
            if (records != null) {
                for (ResultsRecord rr : records) {
                    // an empty element counts: it is received and it is never saved
                    count++;
                    if (rr == null || rr.getResultDateTime() == null || rr.getResultDateTime().trim().isEmpty()) {
                        allTimed = false;
                    }
                }
            }
            d.resultCount = count;
            d.trustedTime = count > 0 && allTimed;
            analyzerMessageRecorder.beginJson(d, jsonInput);
        } catch (Throwable t) {
            System.err.println("Analyzer message could not be recorded: " + t.getClass().getName());
        }
    }

    private static String joinNonEmpty(String... parts) {
        StringBuilder b = new StringBuilder();
        for (String s : parts) {
            if (s != null && !s.trim().isEmpty()) {
                if (b.length() > 0) {
                    b.append(" / ");
                }
                b.append(s.trim());
            }
        }
        return b.length() == 0 ? null : b.toString();
    }

    private void noteMessageFault(Exception e) {
        if (analyzerMessageRecorder != null) {
            analyzerMessageRecorder.fault(e);
        }
    }

    private void finishMessageRecord() {
        if (analyzerMessageRecorder != null) {
            analyzerMessageRecorder.finish();
        }
    }

    public WebUser findRequestSendingUser(String temUserName, String temPassword) {
        return apiUserAuthenticationService.authenticateMachine(temUserName, temPassword,
                ApiUserAuthenticationService.clientIpOf(servletRequest));
    }

    public Response processBioRadD10(DataBundle dataBundle) {
        // Process data specific to BioRadD10
        return Response.ok("{\"status\":\"BioRadD10 processed successfully.\"}").build();
    }

    public Response processSysmexXSSeries(DataBundle dataBundle) {
        // Process data specific to Sysmex XS Series
        return Response.ok("{\"status\":\"Sysmex XS Series processed successfully.\"}").build();
    }

    public Response processDimensionClinicalChemistrySystem(DataBundle dataBundle) {
        saveResultsOfDataBundle(dataBundle);
        return Response.ok("{\"status\":\"Dimension Clinical Chemistry System processed successfully.\"}").build();
    }

    public Response processGalleryIndiko(DataBundle dataBundle) {
        saveResultsOfDataBundle(dataBundle);
        return Response.ok("{\"status\":\"Gallery Indiko processed successfully.\"}").build();
    }

    public Response processCelltacMEK(DataBundle dataBundle) {
        saveResultsOfDataBundle(dataBundle);
        return Response.ok("{\"status\":\"Celltac MEK processed successfully.\"}").build();
    }

    public Response processBA400(DataBundle dataBundle) {
        saveResultsOfDataBundle(dataBundle);
        return Response.ok("{\"status\":\"BA400 processed successfully.\"}").build();
    }

    /**
     * Saves each result of the bundle in the way of {@link #processResultsCommon}
     * (one transaction for each result). The answer of the address stays the
     * same whatever the outcome: a result that is not saved is written to the
     * server log (by addResultToReport), and only a fault of the server (an exception) gives an error.
     * After a fault the later results are still tried; then the first fault is thrown.
     */
    private void saveResultsOfDataBundle(DataBundle dataBundle) {
        if (dataBundle.getResultsRecords() == null) {
            return;
        }
        RuntimeException firstFault = null;
        for (ResultsRecord rr : dataBundle.getResultsRecords()) {
            if (rr == null) {
                continue;
            }
            try {
                // A result that is not saved is written to the server log by addResultToReport
                limsMiddlewareController.addResultToReport(rr.getSampleId(), rr.getTestCode(),
                        rr.getResultValueString(), rr.getResultUnits(), "");
            } catch (RuntimeException e) {
                if (firstFault == null) {
                    firstFault = e;
                }
            }
        }
        if (firstFault != null) {
            throw firstFault;
        }
    }

//    public Response processIndikoPlus(DataBundle dataBundle) {
//        // Process data specific to Indiko Plus
//        return Response.ok("{\"status\":\"Indiko Plus processed successfully.\"}").build();
//    }
    public Response processMaglumiX3HL7(DataBundle dataBundle) {
        // Process data specific to Maglumi X3 HL7
        return Response.ok("{\"status\":\"Maglumi X3 HL7 processed successfully.\"}").build();
    }

    public Response processMindrayBC5150(DataBundle dataBundle) {
        // Process data specific to Mindray BC5150
        return Response.ok("{\"status\":\"Mindray BC5150 processed successfully.\"}").build();
    }

    public Response processResultsCommon(DataBundle dataBundle) {
        System.out.println("processResultsCommon");
        List<ResultsRecord> observationDetails = new ArrayList<>();
        System.out.println("observationDetails = " + observationDetails);
        RuntimeException firstFault = null;

        for (ResultsRecord rr : dataBundle.getResultsRecords()) {
            try {
                System.out.println("dataBundle = " + dataBundle);
                String sampleId = rr.getSampleId();
                System.out.println("sampleId = " + sampleId);
                String testStr = rr.getTestCode();
                System.out.println("testStr = " + testStr);

                String result = rr.getResultValueString();

                System.out.println("Initial result = " + result);

                System.out.println("Final result = " + result);

                String unit = rr.getResultUnits();
                String error = "";

                boolean thisOk = limsMiddlewareController.addResultToReport(sampleId, testStr, result, unit, error);

                // Set the result status in the ResultsRecord object
                if (thisOk) {
                    rr.setStatus("Success"); // Assuming ResultsRecord has a setStatus method
                } else {
                    rr.setStatus("Failure"); // Assuming ResultsRecord has a setStatus method
                }

                // Add the result record to the observation details
                observationDetails.add(rr);
            } catch (RuntimeException e) {
                // the later results are still tried; the first fault is thrown after the loop
                if (firstFault == null) {
                    firstFault = e;
                }
            }
        }
        if (firstFault != null) {
            throw firstFault;
        }

        // Create the response data as a map
        String statusMessage = "Results Plus processed with details.";
        Gson gson = new Gson();
        String jsonResponse = gson.toJson(observationDetails);

        // Return the JSON response
        return Response.ok("{\"status\":\"" + statusMessage + "\", \"details\":" + jsonResponse + "}").build();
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

}
