package com.divudi.ws.common;

import com.divudi.web.filter.ClientAddress;
import com.divudi.web.filter.RequestLimiterSettings;
import com.divudi.bean.common.ApiKeyController;
import com.divudi.bean.common.ConfigOptionApplicationController;
import com.divudi.core.data.ApiKeyType;
import com.divudi.core.data.OptionScope;
import com.divudi.core.data.OptionValueType;
import com.divudi.core.data.inward.InwardChargeType;
import com.divudi.core.entity.ApiKey;
import com.divudi.core.entity.ConfigOption;
import com.divudi.core.entity.WebUser;
import com.divudi.core.facade.ConfigOptionFacade;
import com.divudi.service.AuditService;
import java.io.StringReader;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import javax.ejb.EJB;
import javax.servlet.http.HttpServletRequest;
import javax.ws.rs.core.Context;
import javax.ws.rs.core.Response;
import javax.ws.rs.core.UriInfo;
import javax.ws.rs.Consumes;
import javax.ws.rs.GET;
import javax.ws.rs.PUT;
import javax.ws.rs.Produces;
import javax.ws.rs.Path;
import javax.ws.rs.PathParam;
import javax.ws.rs.POST;
import javax.ws.rs.QueryParam;
import javax.enterprise.context.RequestScoped;
import javax.inject.Inject;
import javax.json.Json;
import javax.json.JsonArrayBuilder;
import javax.json.JsonException;
import javax.json.JsonObject;
import javax.json.JsonObjectBuilder;
import javax.json.JsonReader;
import javax.ws.rs.core.HttpHeaders;
import javax.ws.rs.core.MediaType;
import java.util.logging.Level;
import java.util.logging.Logger;
import org.jsoup.Jsoup;
import org.jsoup.safety.Safelist;

/**
 * REST Web Service
 *
 * @author Dr M H B Ariyaratne
 */
@Path("config")
@RequestScoped
public class ConfigResource {

    @Context
    private UriInfo context;

    @Inject
    ConfigOptionApplicationController configOptionApplicationController;

    @Inject
    ApiKeyController apiKeyController;

    @EJB
    ConfigOptionFacade configOptionFacade;

    @EJB
    AuditService auditService;

    @Context
    private HttpServletRequest servletRequest;

    private static final Logger LOGGER = Logger.getLogger(ConfigResource.class.getName());
    /** Same "Trusted Proxy Addresses" option the request limiter uses. */
    private static final RequestLimiterSettings REQUEST_LIMITER_SETTINGS = new RequestLimiterSettings();

    /**
     * Creates a new instance of ConfigResource
     */
    public ConfigResource() {
    }

    @POST
    @Path("setBoolean/{key}/{value}")
    @Produces(MediaType.TEXT_PLAIN)
    public Response setBooleanValue(@PathParam("key") String key,
            @PathParam("value") boolean value,
            @Context HttpHeaders headers) {
        WebUser owner = validateConfigKeyOwner(headers);
        if (owner == null) {
            return unauthorizedResponse();
        }
        Map<String, Object> before = currentState(key);
        configOptionApplicationController.setBooleanValueByKey(key, value);
        auditApiChange(owner, key, before,
                ConfigApiAudit.afterState(key, storedType(key, "BOOLEAN"), Boolean.toString(value)));
        return successResponse();
    }

    @POST
    @Path("setLongText/{key}/{value}")
    @Produces(MediaType.TEXT_PLAIN)
    public Response setLongTextValue(@PathParam("key") String key,
            @PathParam("value") String value,
            @Context HttpHeaders headers) {
        WebUser owner = validateConfigKeyOwner(headers);
        if (owner == null) {
            return unauthorizedResponse();
        }
        Map<String, Object> before = currentState(key);
        configOptionApplicationController.setLongTextValueByKey(key, value);
        auditApiChange(owner, key, before,
                ConfigApiAudit.afterState(key, storedType(key, "LONG_TEXT"), ConfigApiAudit.storedLongText(value)));
        return successResponse();
    }

    @POST
    @Path("setInteger/{key}/{value}")
    @Produces(MediaType.TEXT_PLAIN)
    public Response setIntegerValue(@PathParam("key") String key,
            @PathParam("value") int value,
            @Context HttpHeaders headers) {
        WebUser owner = validateConfigKeyOwner(headers);
        if (owner == null) {
            return unauthorizedResponse();
        }
        Map<String, Object> before = currentState(key);
        configOptionApplicationController.setIntegerValueByKey(key, value);
        auditApiChange(owner, key, before,
                ConfigApiAudit.afterState(key, storedType(key, "INTEGER"), Integer.toString(value)));
        return successResponse();
    }

    /**
     * Create-or-update a SHORT_TEXT config option. Added for issue #23678 —
     * previously there was no API path to create a brand-new SHORT_TEXT key
     * at all (only Boolean/LongText/Integer had a create-capable {@code setX}
     * endpoint); {@code PUT /api/config/{key}} deliberately requires the key
     * to already exist. Takes the value in the request body rather than as a
     * path segment (unlike the legacy {@code setBoolean}/{@code setLongText}/
     * {@code setInteger} endpoints above) because a SHORT_TEXT value may
     * contain spaces or slashes (e.g. a registration number like
     * "PHSRC/ MC/357" from the case that surfaced this issue), which a raw
     * path segment cannot safely carry.
     *
     * POST /api/config/setShortText/{key}
     * Body: {"value":"..."}
     */
    @POST
    @Path("setShortText/{key}")
    @Consumes(MediaType.APPLICATION_JSON)
    @Produces(MediaType.TEXT_PLAIN)
    public Response setShortTextValue(@PathParam("key") String key,
            String requestBody,
            @Context HttpHeaders headers) {
        WebUser owner = validateConfigKeyOwner(headers);
        if (owner == null) {
            return unauthorizedResponse();
        }
        String value;
        try {
            if (requestBody == null || requestBody.trim().isEmpty()) {
                return badRequestResponse("Request body with a \"value\" field is required");
            }
            JsonReader reader = Json.createReader(new StringReader(requestBody));
            JsonObject body = reader.readObject();
            if (!body.containsKey("value") || body.isNull("value")) {
                return badRequestResponse("\"value\" field is required");
            }
            value = body.getString("value");
        } catch (JsonException | IllegalStateException e) {
            return badRequestResponse("Invalid JSON body: " + e.getMessage());
        }
        Map<String, Object> before = currentState(key);
        configOptionApplicationController.setShortTextValueByKey(key, value);
        auditApiChange(owner, key, before,
                ConfigApiAudit.afterState(key, storedType(key, "SHORT_TEXT"), value));
        return successResponse();
    }

    /**
     * Create-or-update a DOUBLE config option. Same rationale as
     * {@link #setShortTextValue(String, String, HttpHeaders)} — added for
     * issue #23678 so a brand-new DOUBLE key can be created via the API, not
     * only via the admin UI or raw SQL. Body-based for consistency with the
     * new SHORT_TEXT endpoint above.
     *
     * POST /api/config/setDouble/{key}
     * Body: {"value":"1.08"}
     */
    @POST
    @Path("setDouble/{key}")
    @Consumes(MediaType.APPLICATION_JSON)
    @Produces(MediaType.TEXT_PLAIN)
    public Response setDoubleValue(@PathParam("key") String key,
            String requestBody,
            @Context HttpHeaders headers) {
        WebUser owner = validateConfigKeyOwner(headers);
        if (owner == null) {
            return unauthorizedResponse();
        }
        Double value;
        try {
            if (requestBody == null || requestBody.trim().isEmpty()) {
                return badRequestResponse("Request body with a \"value\" field is required");
            }
            JsonReader reader = Json.createReader(new StringReader(requestBody));
            JsonObject body = reader.readObject();
            if (!body.containsKey("value") || body.isNull("value")) {
                return badRequestResponse("\"value\" field is required");
            }
            javax.json.JsonValue jv = body.get("value");
            String rawValue = jv.getValueType() == javax.json.JsonValue.ValueType.STRING
                    ? body.getString("value") : jv.toString();
            value = Double.valueOf(rawValue);
        } catch (JsonException | IllegalStateException | NumberFormatException e) {
            return badRequestResponse("Invalid JSON body: " + e.getMessage());
        }
        Map<String, Object> before = currentState(key);
        configOptionApplicationController.setDoubleValueByKey(key, value);
        auditApiChange(owner, key, before,
                ConfigApiAudit.afterState(key, storedType(key, "DOUBLE"), String.valueOf(value)));
        return successResponse();
    }

    @GET
    @Path("search")
    @Produces(MediaType.APPLICATION_JSON)
    public Response searchConfigOptions(@QueryParam("keyword") String keyword,
            @Context HttpHeaders headers) {
        if (validateConfigKey(headers) == null) {
            return unauthorizedResponse();
        }
        if (keyword == null || keyword.trim().isEmpty()) {
            return Response.status(Response.Status.BAD_REQUEST)
                    .entity("{\"error\":\"keyword query parameter is required\"}")
                    .build();
        }
        String jpql = "SELECT o FROM ConfigOption o "
                + "WHERE o.retired = false "
                + "AND o.scope = :scope "
                + "AND LOWER(o.optionKey) LIKE :kw "
                + "ORDER BY o.optionKey";
        Map<String, Object> params = new HashMap<>();
        params.put("scope", OptionScope.APPLICATION);
        params.put("kw", "%" + keyword.toLowerCase().trim() + "%");

        List<ConfigOption> options = configOptionFacade.findByJpql(jpql, params);

        JsonArrayBuilder arrayBuilder = Json.createArrayBuilder();
        for (ConfigOption opt : options) {
            String value = com.divudi.bean.common.ConfigOptionController.maskForApi(opt);
            JsonObjectBuilder obj = Json.createObjectBuilder()
                    .add("key", opt.getOptionKey() != null ? opt.getOptionKey() : "")
                    .add("type", opt.getValueType() != null ? opt.getValueType().toString() : "")
                    .add("value", value != null ? value : "");
            arrayBuilder.add(obj);
        }
        return Response.ok(arrayBuilder.build().toString()).build();
    }

    /**
     * List application-scoped config options, optionally filtered by a scope
     * tag. {@code scope} is matched as a case-insensitive substring of the
     * option key, so {@code scope=inward} returns every option whose key
     * contains "inward" (e.g. the inward-billing flags). With no scope the
     * full application option set is returned.
     *
     * GET /api/config?scope=inward
     */
    @GET
    @Produces(MediaType.APPLICATION_JSON)
    public Response listConfigOptions(@QueryParam("scope") String scope,
            @Context HttpHeaders headers) {
        if (validateConfigKey(headers) == null) {
            return unauthorizedResponse();
        }

        Map<String, Object> params = new HashMap<>();
        params.put("scope", OptionScope.APPLICATION);
        StringBuilder jpql = new StringBuilder(
                "SELECT o FROM ConfigOption o WHERE o.retired = false AND o.scope = :scope ");
        if (scope != null && !scope.trim().isEmpty()) {
            jpql.append("AND LOWER(o.optionKey) LIKE :scopeTag ");
            params.put("scopeTag", "%" + scope.toLowerCase().trim() + "%");
        }
        jpql.append("ORDER BY o.optionKey");

        List<ConfigOption> options = configOptionFacade.findByJpql(jpql.toString(), params);

        JsonArrayBuilder arrayBuilder = Json.createArrayBuilder();
        for (ConfigOption opt : options) {
            arrayBuilder.add(toJson(opt));
        }
        return Response.ok(arrayBuilder.build().toString()).build();
    }

    /**
     * Discovery endpoint for the InwardChargeType enum: for every value,
     * returns its default/custom label, the two admin-configurable ordering
     * numbers (Report Order, Final Bill Order) introduced in issue #23340,
     * and the Final Bill Group text (configurable charge-type grouping,
     * #23340 follow-up). Reading each value here also lazily seeds any of their
     * ConfigOption rows that don't exist yet (same lazy-create behavior as
     * the dedicated inward_charge_type_labels.xhtml admin page), so a caller
     * can immediately follow up with PUT /api/config/{key} or
     * POST /api/config/setInteger/{key}/{value} for any charge type even if
     * the admin page was never opened.
     *
     * GET /api/config/inward-charge-types
     */
    @GET
    @Path("inward-charge-types")
    @Produces(MediaType.APPLICATION_JSON)
    public Response listInwardChargeTypes(@Context HttpHeaders headers) {
        if (validateConfigKey(headers) == null) {
            return unauthorizedResponse();
        }

        JsonArrayBuilder arrayBuilder = Json.createArrayBuilder();
        // Batched: same reasoning as InwardChargeTypeLabelController.init() — this
        // endpoint's whole purpose is seeding every missing row in one call, so
        // suppress the per-key cache reload and do it once at the end instead.
        configOptionApplicationController.seedInBatch(() -> {
            for (InwardChargeType type : InwardChargeType.values()) {
                JsonObjectBuilder obj = Json.createObjectBuilder()
                        .add("name", type.name())
                        .add("defaultLabel", type.getLabel() != null ? type.getLabel() : "")
                        .add("label", configOptionApplicationController.getInwardChargeTypeLabel(type))
                        .add("reportOrder", configOptionApplicationController.getInwardChargeTypeReportOrder(type))
                        .add("finalBillOrder", configOptionApplicationController.getInwardChargeTypeFinalBillOrder(type))
                        .add("finalBillGroup", configOptionApplicationController.getInwardChargeTypeFinalBillGroup(type));
                arrayBuilder.add(obj);
            }
        });
        return Response.ok(arrayBuilder.build().toString()).build();
    }

    /**
     * Read a single config option by its exact key.
     *
     * GET /api/config/{key}
     */
    @GET
    @Path("{key}")
    @Produces(MediaType.APPLICATION_JSON)
    public Response getConfigOption(@PathParam("key") String key,
            @Context HttpHeaders headers) {
        if (validateConfigKey(headers) == null) {
            return unauthorizedResponse();
        }
        ConfigOption option = findApplicationOption(key);
        if (option == null) {
            return notFoundResponse(key);
        }
        return Response.ok(toJson(option).build().toString()).build();
    }

    /**
     * Update a single config option's value by key. Body: {"value":"true"}.
     *
     * The in-memory {@code @ApplicationScoped} cache is reloaded via
     * {@code loadApplicationOptions()} so the change takes effect immediately
     * without a restart. The option must already exist (this endpoint does not
     * create new keys).
     *
     * PUT /api/config/{key}
     */
    @PUT
    @Path("{key}")
    @Consumes(MediaType.APPLICATION_JSON)
    @Produces(MediaType.APPLICATION_JSON)
    public Response updateConfigOption(@PathParam("key") String key,
            String requestBody,
            @Context HttpHeaders headers) {
        WebUser owner = validateConfigKeyOwner(headers);
        if (owner == null) {
            return unauthorizedResponse();
        }

        String newValue;
        try {
            if (requestBody == null || requestBody.trim().isEmpty()) {
                return badRequestResponse("Request body with a \"value\" field is required");
            }
            JsonReader reader = Json.createReader(new StringReader(requestBody));
            JsonObject body = reader.readObject();
            if (!body.containsKey("value") || body.isNull("value")) {
                return badRequestResponse("\"value\" field is required");
            }
            // Accept a JSON string ("true") or a raw JSON scalar (true / 5);
            // config values are persisted as strings regardless.
            javax.json.JsonValue jv = body.get("value");
            if (jv.getValueType() == javax.json.JsonValue.ValueType.STRING) {
                newValue = body.getString("value");
            } else {
                newValue = jv.toString();
            }
        } catch (JsonException | IllegalStateException e) {
            return badRequestResponse("Invalid JSON body: " + e.getMessage());
        }

        ConfigOption option = findApplicationOption(key);
        if (option == null) {
            return notFoundResponse(key);
        }

        // Sanitize LONG_TEXT the same way ConfigOptionApplicationController
        // .setLongTextValueByKey() does, since some LONG_TEXT options are
        // rendered with escape="false" in JSF — an unsanitized value would be a
        // stored-XSS vector.
        if (option.getValueType() == OptionValueType.LONG_TEXT) {
            newValue = Jsoup.clean(newValue, Safelist.basic());
        }

        String oldValue = option.getOptionValue();
        Map<String, Object> before = ConfigApiAudit.state(key, scopeName(option),
                typeName(option), oldValue);
        option.setOptionValue(newValue);
        configOptionFacade.edit(option);
        // Flush the @ApplicationScoped cache so the change is effective immediately.
        configOptionApplicationController.loadApplicationOptions();

        // Audit trail: who changed which key, from what to what, and when.
        // Fields are CR/LF-stripped so a crafted key/value cannot forge
        // additional log lines.
        WebUser user = owner;
        LOGGER.log(Level.INFO, "CONFIG_UPDATED key=[{0}] oldValue=[{1}] newValue=[{2}] by user=[{3}] at=[{4}]",
                new Object[]{sanitizeForLog(key),
                    sanitizeForLog(maskSensitiveValue(key, oldValue)),
                    sanitizeForLog(maskSensitiveValue(key, newValue)),
                    sanitizeForLog(user != null ? user.getName() : "unknown"),
                    new java.util.Date()});
        auditApiChange(owner, key, before,
                ConfigApiAudit.state(key, scopeName(option), typeName(option), newValue));

        return Response.ok(toJson(option).build().toString()).build();
    }

    /**
     * Value type of the row after the write. A setter keeps the type of an
     * existing row, so this can differ from the type of the written value.
     */
    private String storedType(String key, String writtenType) {
        ConfigOption o = configOptionApplicationController.getApplicationOption(key);
        String t = o == null ? null : typeName(o);
        return t == null ? writtenType : t;
    }

    private static String typeName(ConfigOption o) {
        return o.getValueType() == null ? null : o.getValueType().name();
    }

    private static String scopeName(ConfigOption o) {
        return o.getScope() == null ? null : o.getScope().name();
    }

    /**
     * Audit state of the cached application option for a key, or null when the
     * key does not exist yet. Read this before the change: the cached object is
     * edited in place by the setters.
     */
    private Map<String, Object> currentState(String key) {
        ConfigOption o = configOptionApplicationController.getApplicationOption(key);
        if (o == null) {
            return null;
        }
        return ConfigApiAudit.state(key, scopeName(o), typeName(o), o.getOptionValue());
    }

    /**
     * Writes one audit event for a change made through this API, the same way
     * the admin page does (AuditService.logAudit). The owner of the Config key
     * is the user; the address is the real client address (behind a trusted proxy, from X-Real-IP). An
     * audit failure is logged by AuditService and never undoes or blocks the
     * change, as in the admin page.
     */
    private void auditApiChange(WebUser owner, String key, Map<String, Object> before,
            Map<String, Object> after) {
        try {
            // Only the id is read from the cache; the new value is the one this request wrote.
            ConfigOption o = configOptionApplicationController.getApplicationOption(key);
            String ip = ConfigApiAudit.clientIp(servletRequest == null ? null
                    : ClientAddress.resolve(servletRequest, REQUEST_LIMITER_SETTINGS.get().trustedProxies));
            auditService.logApiAudit(before, after, owner, ConfigApiAudit.ENTITY_TYPE,
                    ConfigApiAudit.trigger(before), o == null ? null : o.getId(), ip);
        } catch (Exception e) {
            LOGGER.log(Level.WARNING, "Failed to record the audit event for a config API change", e);
        }
    }

    /**
     * Find an application-scoped, non-retired config option by exact key.
     */
    private ConfigOption findApplicationOption(String key) {
        if (key == null || key.trim().isEmpty()) {
            return null;
        }
        Map<String, Object> params = new HashMap<>();
        params.put("scope", OptionScope.APPLICATION);
        params.put("k", key);
        return configOptionFacade.findFirstByJpql(
                "SELECT o FROM ConfigOption o WHERE o.retired = false AND o.scope = :scope AND o.optionKey = :k",
                params);
    }

    /**
     * Validate the Config API key from the request headers, returning the
     * ApiKey when valid (active, Config type, not expired) or null otherwise.
     * Every endpoint in this resource — reads and writes alike — must use this
     * check. The legacy setBoolean/setLongText/setInteger endpoints previously
     * used {@code ApiKeyController.isValidKey()}, which accepts any key type
     * (e.g. a Finance key), so a caller could change a value it could not read
     * back (issue #24198).
     */
    private WebUser validateConfigKeyOwner(HttpHeaders headers) {
        String apiKeyValue = headers.getHeaderString("Config");
        ApiKey apiKey = apiKeyController.findApiKey(apiKeyValue);
        // The owner is resolved once, here, and used for the audit event.
        return apiKeyController.resolveConfigKeyOwner(apiKey);
    }

    private ApiKey validateConfigKey(HttpHeaders headers) {
        String apiKeyValue = headers.getHeaderString("Config");
        ApiKey apiKey = apiKeyController.findApiKey(apiKeyValue);
        // API key hardening
        if (apiKeyController.resolveConfigKeyOwner(apiKey) == null) {
            return null;
        }
        return apiKey;
    }

    /**
     * Build a JSON representation of a config option with sensitive values masked.
     */
    private JsonObjectBuilder toJson(ConfigOption opt) {
        String value = com.divudi.bean.common.ConfigOptionController.maskForApi(opt);
        return Json.createObjectBuilder()
                .add("key", opt.getOptionKey() != null ? opt.getOptionKey() : "")
                .add("type", opt.getValueType() != null ? opt.getValueType().toString() : "")
                .add("scope", opt.getScope() != null ? opt.getScope().toString() : "")
                .add("value", value != null ? value : "");
    }

    private Response notFoundResponse(String key) {
        String body = Json.createObjectBuilder()
                .add("error", "Config option not found: " + (key != null ? key : ""))
                .build().toString();
        return Response.status(Response.Status.NOT_FOUND).entity(body).build();
    }

    private Response badRequestResponse(String message) {
        String body = Json.createObjectBuilder()
                .add("error", message != null ? message : "")
                .build().toString();
        return Response.status(Response.Status.BAD_REQUEST).entity(body).build();
    }

    /**
     * Strip CR/LF from a value before it is written to the audit log, so a
     * crafted config key or value cannot inject forged log lines.
     */
    private static String sanitizeForLog(String value) {
        return value == null ? null : value.replaceAll("[\\r\\n]", "_");
    }

    private String maskSensitiveValue(String key, String value) {
        if (key == null || value == null || value.isEmpty()) {
            return value;
        }
        if (com.divudi.bean.common.ConfigOptionController.isSecretKey(key)) {
            return "***masked***";
        }
        return value;
    }

    private Response successResponse() {
        return Response.ok("Configuration updated successfully.").build();
    }

    private Response unauthorizedResponse() {
        return Response.status(Response.Status.UNAUTHORIZED).entity("Not authorized").build();
    }

    // Removed unnecessary default methods
}
