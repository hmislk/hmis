package com.divudi.ws.membership;

import com.divudi.bean.common.ApiKeyController;
import com.divudi.bean.membership.LoyaltyRateController;
import com.divudi.core.data.ApiKeyType;
import com.divudi.core.data.BillTypeAtomic;
import com.divudi.core.data.Privileges;
import com.divudi.core.entity.ApiKey;
import com.divudi.core.entity.WebUser;
import com.divudi.core.entity.membership.LoyaltyRate;
import com.divudi.core.entity.membership.MembershipScheme;
import com.divudi.core.facade.LoyaltyRateFacade;
import com.divudi.core.facade.MembershipSchemeFacade;
import com.divudi.core.facade.WebUserPrivilegeFacade;
import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonParseException;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Date;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.logging.Level;
import java.util.logging.Logger;
import javax.ejb.EJB;
import javax.enterprise.context.RequestScoped;
import javax.inject.Inject;
import javax.persistence.TemporalType;
import javax.servlet.http.HttpServletRequest;
import javax.ws.rs.Consumes;
import javax.ws.rs.GET;
import javax.ws.rs.POST;
import javax.ws.rs.Path;
import javax.ws.rs.Produces;
import javax.ws.rs.core.Context;
import javax.ws.rs.core.MediaType;
import javax.ws.rs.core.Response;

/**
 * REST API for loyalty point earning rates (issue #25848). It reads and writes
 * the same rows as the Loyalty Point Rates screen
 * ({@link LoyaltyRateController}) and applies the same rules: percent from 0 to
 * 100, supported bill types only, 0 retires the rate, and only a user with the
 * privilege LoyaltyRatesManage may write.
 * <p>
 * Authentication: header {@code Finance} with an API key of type Finance.
 */
@Path("loyalty-rates")
@RequestScoped
public class LoyaltyRateApi {

    private static final Logger LOGGER = Logger.getLogger(LoyaltyRateApi.class.getName());

    private static final Gson gson = new GsonBuilder()
            .setDateFormat("yyyy-MM-dd HH:mm:ss")
            .create();

    /** Decimal places that the rate field of the screen holds. */
    private static final int RATE_DECIMALS = 3;

    private static final BigDecimal MAX_RATE = BigDecimal.valueOf(100);

    /**
     * Makes API writes run one at a time, so that two requests for the same
     * scheme and bill type cannot both create a row.
     */
    private static final Object WRITE_LOCK = new Object();

    @Context
    private HttpServletRequest requestContext;

    @Inject
    ApiKeyController apiKeyController;

    @EJB
    LoyaltyRateFacade rateFacade;

    @EJB
    MembershipSchemeFacade membershipSchemeFacade;

    @EJB
    WebUserPrivilegeFacade webUserPrivilegeFacade;

    @GET
    @Produces(MediaType.APPLICATION_JSON)
    public Response list() {
        return toResponse(listRates(requestContext.getHeader("Finance"),
                requestContext.getParameter("membershipSchemeId")));
    }

    @GET
    @Path("membership-schemes")
    @Produces(MediaType.APPLICATION_JSON)
    public Response membershipSchemes() {
        return toResponse(listMembershipSchemes(requestContext.getHeader("Finance")));
    }

    @POST
    @Consumes(MediaType.APPLICATION_JSON)
    @Produces(MediaType.APPLICATION_JSON)
    public Response set(String body) {
        return toResponse(setRate(requestContext.getHeader("Finance"), body));
    }

    Result listRates(String key, String membershipSchemeId) {
        try {
            if (validateApiKey(key) == null) {
                return Result.error(401, "Not a valid key");
            }
            Map<String, Object> params = new HashMap<>();
            String jpql = "select r from LoyaltyRate r where r.retired=false and r.membershipScheme.retired=false";
            if (membershipSchemeId != null && !membershipSchemeId.trim().isEmpty()) {
                try {
                    params.put("ms", Long.valueOf(membershipSchemeId.trim()));
                } catch (NumberFormatException e) {
                    return Result.error(400, "membershipSchemeId must be a whole number");
                }
                jpql += " and r.membershipScheme.id=:ms";
            }
            jpql += " order by r.membershipScheme.name, r.id desc";
            // This overload throws on a query error; an error must not look like "no rates".
            List<LoyaltyRate> rates = rateFacade.findByJpql(jpql, params, TemporalType.TIMESTAMP);
            // The newest active row of a scheme and bill type is the one in force.
            Set<String> seen = new HashSet<>();
            List<Map<String, Object>> data = new ArrayList<>();
            for (LoyaltyRate r : rates) {
                if (seen.add(r.getMembershipScheme().getId() + "|" + r.getBillTypeAtomic())) {
                    data.add(toMap(r.getId(), r.getMembershipScheme(), r.getBillTypeAtomic(), r.getRatePercent()));
                }
            }
            return Result.success(data);
        } catch (Exception e) {
            LOGGER.log(Level.SEVERE, "Could not list loyalty rates", e);
            return Result.error(500, "Could not list loyalty rates");
        }
    }

    Result listMembershipSchemes(String key) {
        try {
            if (validateApiKey(key) == null) {
                return Result.error(401, "Not a valid key");
            }
            List<MembershipScheme> schemes = membershipSchemeFacade.findByJpql(
                    "select s from MembershipScheme s where s.retired=false order by s.name",
                    new HashMap<>(), TemporalType.TIMESTAMP);
            List<Map<String, Object>> data = new ArrayList<>();
            for (MembershipScheme s : schemes) {
                Map<String, Object> m = new LinkedHashMap<>();
                m.put("id", s.getId());
                m.put("name", s.getName());
                data.add(m);
            }
            return Result.success(data);
        } catch (Exception e) {
            LOGGER.log(Level.SEVERE, "Could not list membership schemes", e);
            return Result.error(500, "Could not list membership schemes");
        }
    }

    Result setRate(String key, String body) {
        try {
            WebUser user = validateApiKey(key);
            if (user == null) {
                return Result.error(401, "Not a valid key");
            }
            if (!canManageRates(user)) {
                return Result.error(403, "The user of this key has no privilege to set loyalty point rates");
            }

            RateRequest request;
            try {
                request = gson.fromJson(body, RateRequest.class);
            } catch (JsonParseException | NumberFormatException | IllegalStateException e) {
                return Result.error(400, "Invalid JSON body");
            }
            if (request == null) {
                return Result.error(400, "Request body is required");
            }
            if (request.membershipSchemeId == null) {
                return Result.error(400, "membershipSchemeId is required");
            }
            BillTypeAtomic billTypeAtomic = supportedBillType(request.billTypeAtomic);
            if (billTypeAtomic == null) {
                return Result.error(400, "billTypeAtomic must be one of " + LoyaltyRateController.supportedBillTypes());
            }
            String rateProblem = rateProblem(request.ratePercent);
            if (rateProblem != null) {
                return Result.error(400, rateProblem);
            }

            Map<String, Object> m = new HashMap<>();
            m.put("id", request.membershipSchemeId);
            MembershipScheme scheme = membershipSchemeFacade.findFirstByJpql(
                    "select s from MembershipScheme s where s.id=:id and s.retired=false", m);
            if (scheme == null) {
                return Result.error(400, "Unknown membershipSchemeId: " + request.membershipSchemeId);
            }

            synchronized (WRITE_LOCK) {
                return write(scheme, billTypeAtomic, request.ratePercent.doubleValue(), user);
            }
        } catch (Exception e) {
            LOGGER.log(Level.SEVERE, "Could not set a loyalty rate", e);
            return Result.error(500, "Could not set the loyalty rate");
        }
    }

    /** Same write steps as {@link LoyaltyRateController#save()}. */
    private Result write(MembershipScheme scheme, BillTypeAtomic billTypeAtomic, double rate, WebUser user) {
        Map<String, Object> m = new HashMap<>();
        m.put("ms", scheme.getId());
        m.put("bta", billTypeAtomic);
        m.put("ret", false);
        LoyaltyRate existing = rateFacade.findFirstByJpql("select r from LoyaltyRate r where r.retired=:ret"
                + " and r.membershipScheme.id=:ms and r.billTypeAtomic=:bta order by r.id desc", m);
        Long id;
        String action;
        if (existing == null && rate > 0) {
            LoyaltyRate n = new LoyaltyRate();
            n.setMembershipScheme(scheme);
            n.setBillTypeAtomic(billTypeAtomic);
            n.setRatePercent(rate);
            n.setCreatedAt(new Date());
            n.setCreater(user);
            rateFacade.create(n);
            id = n.getId();
            action = "CREATED";
        } else if (existing != null && rate > 0) {
            existing.setRatePercent(rate);
            rateFacade.edit(existing);
            id = existing.getId();
            action = "UPDATED";
        } else if (existing != null) {
            Map<String, Object> rm = new HashMap<>();
            rm.put("now", new Date());
            rm.put("u", user);
            rm.put("ms", scheme.getId());
            rm.put("bta", billTypeAtomic);
            rateFacade.updateByJpql("update LoyaltyRate r set r.retired=true, r.retiredAt=:now, r.retirer=:u"
                    + " where r.retired=false and r.membershipScheme.id=:ms and r.billTypeAtomic=:bta", rm);
            id = existing.getId();
            action = "RETIRED";
        } else {
            id = null;
            action = "NO_CHANGE";
        }
        Map<String, Object> data = toMap(id, scheme, billTypeAtomic, rate);
        data.put("action", action);
        return Result.success(data);
    }

    private static BillTypeAtomic supportedBillType(String name) {
        if (name == null) {
            return null;
        }
        for (BillTypeAtomic bta : LoyaltyRateController.supportedBillTypes()) {
            if (bta.name().equals(name.trim())) {
                return bta;
            }
        }
        return null;
    }

    /** Checks the number as it was sent: a conversion to double first can turn a tiny value into 0. */
    private static String rateProblem(BigDecimal rate) {
        if (rate == null) {
            return "ratePercent is required";
        }
        if (rate.signum() < 0 || rate.compareTo(MAX_RATE) > 0) {
            return "The rate must be from 0 to 100 percent.";
        }
        if (rate.stripTrailingZeros().scale() > RATE_DECIMALS) {
            return "The rate can have at most " + RATE_DECIMALS + " decimal places.";
        }
        return null;
    }

    private static Map<String, Object> toMap(Long id, MembershipScheme scheme, BillTypeAtomic billTypeAtomic, double rate) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("id", id);
        m.put("membershipSchemeId", scheme.getId());
        m.put("membershipSchemeName", scheme.getName());
        m.put("billTypeAtomic", billTypeAtomic == null ? null : billTypeAtomic.name());
        m.put("billTypeLabel", billTypeAtomic == null ? null : billTypeAtomic.getLabel());
        m.put("ratePercent", rate);
        return m;
    }

    private WebUser validateApiKey(String key) {
        if (key == null || key.trim().isEmpty()) {
            return null;
        }
        ApiKey apiKey = apiKeyController.findApiKey(key);
        if (apiKey == null || apiKey.isRetired() || apiKey.getKeyType() != ApiKeyType.Finance
                || apiKey.getDateOfExpiary() == null || apiKey.getDateOfExpiary().before(new Date())) {
            return null;
        }
        WebUser user = apiKey.getWebUser();
        if (user == null || user.isRetired() || !user.isActivated()) {
            return null;
        }
        return user;
    }

    /**
     * The privilege check of the screen, without a session: a direct grant of
     * LoyaltyRatesManage in the department of the key's user.
     */
    private boolean canManageRates(WebUser user) {
        if (user.getDepartment() == null) {
            return false;
        }
        Map<String, Object> m = new HashMap<>();
        m.put("u", user);
        m.put("p", Privileges.LoyaltyRatesManage);
        m.put("d", user.getDepartment());
        return !webUserPrivilegeFacade.findByJpql("select wp from WebUserPrivilege wp where wp.retired=false"
                + " and wp.webUser=:u and wp.privilege=:p and wp.department=:d", m).isEmpty();
    }

    private static Response toResponse(Result result) {
        return Response.status(result.code)
                .entity(gson.toJson(result.body))
                .type(MediaType.APPLICATION_JSON)
                .build();
    }

    /** HTTP status and response envelope, before it becomes a JAX-RS response. */
    static final class Result {

        final int code;
        final Map<String, Object> body;

        private Result(int code, Map<String, Object> body) {
            this.code = code;
            this.body = body;
        }

        static Result success(Object data) {
            Map<String, Object> r = new LinkedHashMap<>();
            r.put("status", "success");
            r.put("code", 200);
            r.put("data", data);
            return new Result(200, r);
        }

        static Result error(int code, String message) {
            Map<String, Object> r = new LinkedHashMap<>();
            r.put("status", "error");
            r.put("code", code);
            r.put("message", message);
            return new Result(code, r);
        }
    }

    static final class RateRequest {

        Long membershipSchemeId;
        String billTypeAtomic;
        BigDecimal ratePercent;
    }
}
