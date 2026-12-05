/*
 * Open Hospital Management Information System
 * Dr M H B Ariyaratne
 * buddhika.ari@gmail.com
 */
package com.divudi.ws.fhir;

import ca.uhn.fhir.context.FhirContext;
import com.divudi.bean.common.ApiKeyController;
import com.divudi.core.entity.ApiKey;
import com.divudi.core.entity.Patient;
import com.divudi.core.entity.WebUser;
import com.divudi.service.PatientMobileChangeException;
import com.divudi.service.fhir.PatientFhirService;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import java.io.IOException;
import java.util.Date;
import java.util.List;
import javax.ejb.EJB;
import javax.enterprise.context.RequestScoped;
import javax.inject.Inject;
import javax.servlet.http.HttpServletRequest;
import javax.ws.rs.Consumes;
import javax.ws.rs.GET;
import javax.ws.rs.POST;
import javax.ws.rs.PUT;
import javax.ws.rs.Path;
import javax.ws.rs.PathParam;
import javax.ws.rs.Produces;
import javax.ws.rs.QueryParam;
import javax.ws.rs.core.Context;
import javax.ws.rs.core.Response;
import org.hl7.fhir.exceptions.FHIRException;
import org.hl7.fhir.r5.formats.IParser;
import org.hl7.fhir.r5.formats.JsonParser;
import org.hl7.fhir.r5.model.Bundle;
import org.hl7.fhir.r5.model.Resource;

/**
 * FHIR R5 Patient REST endpoints.
 *
 * Authentication: {@code FHIR} request header containing a valid API key.
 *
 * Endpoints:
 * <ul>
 *   <li>GET  /api/fhir/Patient/{id}         — get patient by internal DB id</li>
 *   <li>GET  /api/fhir/Patient              — search by name/phone/identifier</li>
 *   <li>POST /api/fhir/Patient              — create new patient</li>
 *   <li>PUT  /api/fhir/Patient/{id}         — partial update</li>
 * </ul>
 */
@Path("fhir/Patient")
@RequestScoped
public class PatientFhirApi {

    private static final String FHIR_JSON = "application/fhir+json";

    @Context
    private HttpServletRequest requestContext;

    @EJB
    private PatientFhirService patientFhirService;

    @Inject
    private ApiKeyController apiKeyController;

    // -------------------------------------------------------------------------
    // GET /api/fhir/Patient/{id}
    // -------------------------------------------------------------------------

    @GET
    @Path("/{id}")
    @Produces(FHIR_JSON)
    public Response getById(@PathParam("id") String idStr) {
        WebUser user = validateApiKey();
        if (user == null) {
            return unauthorizedResponse();
        }

        Long id;
        try {
            id = Long.valueOf(idStr);
        } catch (NumberFormatException e) {
            return errorResponse("Invalid patient id: " + idStr, 400);
        }

        Patient patient = patientFhirService.getPatientById(id);
        if (patient == null) {
            return errorResponse("Patient not found: " + id, 404);
        }

        org.hl7.fhir.r5.model.Patient fhirPt = patientFhirService.toFhirPatient(patient);
        String json = toJson(fhirPt);
        return Response.ok(json, FHIR_JSON).build();
    }

    // -------------------------------------------------------------------------
    // GET /api/fhir/Patient?name=&phone=&identifier=
    // -------------------------------------------------------------------------

    @GET
    @Produces(FHIR_JSON)
    public Response search(
            @QueryParam("name") String name,
            @QueryParam("phone") String phone,
            @QueryParam("identifier") String identifier) {

        WebUser user = validateApiKey();
        if (user == null) {
            return unauthorizedResponse();
        }

        boolean noParams = (name == null || name.trim().isEmpty())
                && (phone == null || phone.trim().isEmpty())
                && (identifier == null || identifier.trim().isEmpty());

        if (noParams) {
            return errorResponse("At least one search parameter (name, phone, identifier) is required", 400);
        }

        List<Patient> patients;
        try {
            patients = patientFhirService.searchPatients(name, phone, identifier, 50);
        } catch (IllegalArgumentException e) {
            return errorResponse(e.getMessage(), 400);
        }

        Bundle bundle = patientFhirService.toSearchBundle(patients);
        String json = toJson(bundle);
        return Response.ok(json, FHIR_JSON).build();
    }

    // -------------------------------------------------------------------------
    // POST /api/fhir/Patient
    // -------------------------------------------------------------------------

    @POST
    @Consumes(FHIR_JSON)
    @Produces(FHIR_JSON)
    public Response create(String body) {
        WebUser user = validateApiKey();
        if (user == null) {
            return unauthorizedResponse();
        }

        if (body == null || body.trim().isEmpty()) {
            return errorResponse("Request body is required", 400);
        }

        org.hl7.fhir.r5.model.Patient fhirPt;
        try {
            fhirPt = parsePatient(body);
        } catch (IOException | FHIRException e) {
            return errorResponse("Invalid FHIR Patient JSON: " + e.getMessage(), 400);
        }

        Patient created = patientFhirService.createPatient(fhirPt, user);
        org.hl7.fhir.r5.model.Patient responseResource = patientFhirService.toFhirPatient(created);
        String json = toJson(responseResource);
        return Response.status(Response.Status.CREATED).entity(json).type(FHIR_JSON).build();
    }

    // -------------------------------------------------------------------------
    // PUT /api/fhir/Patient/{id}
    // -------------------------------------------------------------------------

    @PUT
    @Path("/{id}")
    @Consumes(FHIR_JSON)
    @Produces(FHIR_JSON)
    public Response update(@PathParam("id") String idStr, String body) {
        WebUser user = validateApiKey();
        if (user == null) {
            return unauthorizedResponse();
        }

        Long id;
        try {
            id = Long.valueOf(idStr);
        } catch (NumberFormatException e) {
            return errorResponse("Invalid patient id: " + idStr, 400);
        }

        if (body == null || body.trim().isEmpty()) {
            return errorResponse("Request body is required", 400);
        }

        org.hl7.fhir.r5.model.Patient fhirPt;
        try {
            fhirPt = parsePatient(body);
        } catch (IOException | FHIRException e) {
            return errorResponse("Invalid FHIR Patient JSON: " + e.getMessage(), 400);
        }

        Patient updated;
        try {
            updated = patientFhirService.updatePatient(id, fhirPt, user);
        } catch (PatientMobileChangeException e) {
            return errorResponse(e.getMessage(), 422);
        }
        if (updated == null) {
            return errorResponse("Patient not found: " + id, 404);
        }

        org.hl7.fhir.r5.model.Patient responseResource = patientFhirService.toFhirPatient(updated);
        String json = toJson(responseResource);
        return Response.ok(json, FHIR_JSON).build();
    }

    // -------------------------------------------------------------------------
    // Helpers
    // -------------------------------------------------------------------------

    // The HL7 parser, not HAPI's FHIR_CTX.newJsonParser(): HAPI needs Jackson 2.15+, but with
    // class-loader delegate="true" Payara's older Jackson wins at runtime (#25126).
    private String toJson(Resource resource) {
        try {
            JsonParser parser = new JsonParser();
            parser.setOutputStyle(IParser.OutputStyle.PRETTY);
            return parser.composeString(resource);
        } catch (IOException e) {
            throw new IllegalStateException("Could not encode FHIR resource", e);
        }
    }

    // The HL7 parser reads primitives with gson's coercing getters. "active":"invalid" or 1 would
    // become false and retire the patient, and "birthDate":1980 or "gender":["female"] would be saved.
    private void requireTypesTheParserCoerces(JsonObject json) {
        JsonElement active = json.get("active");
        boolean activeIsBoolean = active != null && active.isJsonPrimitive() && active.getAsJsonPrimitive().isBoolean();
        // "_active" without "active" parses to a value-less element that the service cannot read.
        if ((active != null || json.has("_active")) && !activeIsBoolean) {
            throw new FHIRException("active must be true or false");
        }
        requireJsonString(json, "birthDate");
        requireJsonString(json, "gender");
    }

    private void requireJsonString(JsonObject json, String field) {
        JsonElement value = json.get(field);
        if (value != null && !(value.isJsonPrimitive() && value.getAsJsonPrimitive().isString())) {
            throw new FHIRException(field + " must be a JSON string");
        }
    }

    private org.hl7.fhir.r5.model.Patient parsePatient(String body) throws IOException, FHIRException {
        Resource resource;
        try {
            JsonElement json = com.google.gson.JsonParser.parseString(body);
            if (!json.isJsonObject()) {
                throw new FHIRException("Body must be a JSON object");
            }
            requireTypesTheParserCoerces(json.getAsJsonObject());
            resource = new JsonParser().parse(json.getAsJsonObject());
        } catch (RuntimeException e) {
            // Bad input surfaces as gson JsonSyntaxException, IllegalArgumentException (unknown code),
            // ClassCastException (a JSON value of the wrong shape) and others. None of it is a server fault.
            boolean unreadable = e.getMessage() == null || e instanceof ClassCastException;
            throw new FHIRException(unreadable ? "Body does not match the FHIR Patient structure" : e.getMessage(), e);
        }
        if (!(resource instanceof org.hl7.fhir.r5.model.Patient)) {
            throw new FHIRException("Expected a Patient resource");
        }
        return (org.hl7.fhir.r5.model.Patient) resource;
    }

    private WebUser validateApiKey() {
        String key = requestContext.getHeader("FHIR");
        if (key == null || key.trim().isEmpty()) {
            return null;
        }
        ApiKey apiKey = apiKeyController.findApiKey(key);
        if (apiKey == null) {
            return null;
        }
        if (apiKey.isRetired()) {
            return null;
        }
        if (apiKey.getKeyType() != com.divudi.core.data.ApiKeyType.FHIR) {
            return null;
        }
        WebUser user = apiKey.getWebUser();
        if (user == null || user.isRetired() || !user.isActivated()) {
            return null;
        }
        if (apiKey.getDateOfExpiary() == null || apiKey.getDateOfExpiary().before(new Date())) {
            return null;
        }
        return user;
    }

    private Response unauthorizedResponse() {
        String body = javax.json.Json.createObjectBuilder()
                .add("status", "error")
                .add("code", 401)
                .add("message", "Invalid or missing API key. An API key of type FHIR is required for the FHIR Patient API")
                .build().toString();
        return Response.status(401).entity(body).type(javax.ws.rs.core.MediaType.APPLICATION_JSON).build();
    }

    private Response errorResponse(String message, int code) {
        String body = javax.json.Json.createObjectBuilder()
                .add("status", "error")
                .add("code", code)
                .add("message", message)
                .build().toString();
        return Response.status(code).entity(body).type(javax.ws.rs.core.MediaType.APPLICATION_JSON).build();
    }
}
