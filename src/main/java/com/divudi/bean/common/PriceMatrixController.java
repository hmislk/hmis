/*
 * Open Hospital Management Information System
 * Dr M H B Ariyaratne
 * buddhika.ari@gmail.com
 */
package com.divudi.bean.common;

import com.divudi.core.data.BillType;
import com.divudi.core.data.PaymentMethod;
import com.divudi.core.data.inward.InwardChargeType;
import com.divudi.core.entity.BillItem;
import com.divudi.core.entity.Category;
import com.divudi.core.entity.Department;
import com.divudi.core.entity.Institution;
import com.divudi.core.entity.Item;
import com.divudi.core.entity.PaymentScheme;
import com.divudi.core.entity.PriceMatrix;
import com.divudi.core.entity.WebUser;
import com.divudi.core.entity.inward.AdmissionType;
import com.divudi.core.entity.inward.InwardPriceAdjustment;
import com.divudi.core.entity.inward.RoomCategory;
import com.divudi.core.entity.lab.Investigation;
import com.divudi.core.entity.membership.ChannellingMemberShipDiscount;
import com.divudi.core.entity.membership.InwardMemberShipDiscount;
import com.divudi.core.entity.membership.MembershipScheme;
import com.divudi.core.entity.membership.OpdMemberShipDiscount;
import com.divudi.core.entity.membership.PaymentSchemeDiscount;
import com.divudi.core.entity.membership.PharmacyMemberShipDiscount;
import com.divudi.core.entity.pharmacy.PharmaceuticalItem;
import com.divudi.core.facade.PaymentSchemeDiscountFacade;
import com.divudi.core.facade.PriceMatrixFacade;
import com.divudi.service.FlatRateDiscountService;
import java.io.Serializable;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import javax.ejb.EJB;
import javax.enterprise.context.SessionScoped;
import javax.inject.Inject;
import javax.inject.Named;

/**
 *
 * @author user
 */
@Named(value = "priceMatrixController")
@SessionScoped
public class PriceMatrixController implements Serializable {

    @EJB
    PriceMatrixFacade priceMatrixFacade;
    @EJB
    PaymentSchemeDiscountFacade paymentSchemeDiscountFacade;
    @Inject
    ConfigOptionApplicationController configOptionApplicationController;

    // Session-level cache for discount percentages (improves performance from 372ms to <1ms)
    private transient Map<String, Double> discountPercentCache;

    public PriceMatrix fetchInwardMargin(BillItem billItem, double serviceValue, Department department, PaymentMethod paymentMethod) {
        return fetchInwardMargin(billItem.getItem(), serviceValue, department, paymentMethod);
    }

    /**
     * Item-based inward-margin lookup. The BillItem overload delegates here.
     * Exposed so read-only callers (e.g. the inward margin diagnostic API) can
     * run the exact same lookup without constructing a BillItem.
     */
    public PriceMatrix fetchInwardMargin(Item item, double serviceValue, Department department, PaymentMethod paymentMethod) {
        boolean isPaymentMethodAllowedInInwardMatrix = configOptionApplicationController.getBooleanValueByKey("Inward Matrix - Allow PaymentMethod for Inward Matrix Calculation", false);
        Category category = resolveInwardMatrixCategory(item, department);
        PriceMatrix inwardPriceAdjustment;
        if (isPaymentMethodAllowedInInwardMatrix) {
            inwardPriceAdjustment = getInwardPriceAdjustment(department, serviceValue, category, paymentMethod);
        } else {
            inwardPriceAdjustment = getInwardPriceAdjustment(department, serviceValue, category);
        }
        if (inwardPriceAdjustment == null && category != null) {
            if (isPaymentMethodAllowedInInwardMatrix) {
                inwardPriceAdjustment = getInwardPriceAdjustment(department, serviceValue, category.getParentCategory(), paymentMethod);
            } else {
                inwardPriceAdjustment = getInwardPriceAdjustment(department, serviceValue, category.getParentCategory());
            }
        }
        return inwardPriceAdjustment;
    }

    public PriceMatrix fetchInwardMargin(BillItem billItem, double serviceValue, Department department, PaymentMethod paymentMethod, Institution creditCompany) {
        return fetchInwardMargin(billItem.getItem(), serviceValue, department, paymentMethod, creditCompany);
    }

    public PriceMatrix fetchInwardMargin(Item item, double serviceValue, Department department, PaymentMethod paymentMethod, Institution creditCompany) {
        if (creditCompany != null) {
            PriceMatrix result = fetchInwardMarginWithCreditCompany(item, serviceValue, department, paymentMethod, creditCompany);
            if (result != null) {
                return result;
            }
        }
        return fetchInwardMargin(item, serviceValue, department, paymentMethod);
    }

    private PriceMatrix fetchInwardMarginWithCreditCompany(Item item, double serviceValue, Department department, PaymentMethod paymentMethod, Institution creditCompany) {
        boolean isPaymentMethodAllowedInInwardMatrix = configOptionApplicationController.getBooleanValueByKey("Inward Matrix - Allow PaymentMethod for Inward Matrix Calculation", false);
        Category category = resolveInwardMatrixCategory(item, department);
        PriceMatrix result;
        if (isPaymentMethodAllowedInInwardMatrix) {
            result = getInwardPriceAdjustment(department, serviceValue, category, paymentMethod, creditCompany);
        } else {
            result = getInwardPriceAdjustment(department, serviceValue, category, creditCompany);
        }
        if (result == null && category != null) {
            if (isPaymentMethodAllowedInInwardMatrix) {
                result = getInwardPriceAdjustment(department, serviceValue, category.getParentCategory(), paymentMethod, creditCompany);
            } else {
                result = getInwardPriceAdjustment(department, serviceValue, category.getParentCategory(), creditCompany);
            }
        }
        return result;
    }

    /**
     * The canonical category the inward price-matrix lookup uses for an item
     * (issue #24155, following #24038's move to {@code Item.category} as the
     * canonical field): the item's own category first, falling back to the
     * deprecated {@code Investigation.getInvestigationCategory()} only when
     * category is null. Category is now checked first regardless of the
     * legacy config key "Get Category Instead of Investigation Category In
     * Price Matrix" — that key is effectively always on, but is left readable
     * so an existing configuration entry does not break; the fallback below
     * still runs even when the key is off, so old data with only
     * investigationCategory populated keeps matching.
     *
     * Opt-in exception for pharmacy items (Vmp/Amp/...): when the
     * department-scoped config key "Inward Matrix - Resolve Pharmacy Margin
     * By Dosage Form" is true, a pharmaceutical item resolves via
     * {@code Item.dosageForm} instead of {@code Item.category}. Item.category
     * is typically a broad/unpopulated therapeutic bucket for pharmacy items
     * (e.g. "Drugs"), while dosageForm reliably holds the Tablet/Capsule/
     * Injection/... value hospitals actually price inward margins by — but
     * other hospitals' existing pharmacy price matrices are built against
     * category, so this defaults to false (unchanged behaviour) and must be
     * turned on per department.
     */
    public Category resolveInwardMatrixCategory(Item item, Department department) {
        if (item == null) {
            return null;
        }
        if (item instanceof PharmaceuticalItem) {
            boolean useDosageForm = configOptionApplicationController.getBooleanValueByKeyForDepartment(
                    "Inward Matrix - Resolve Pharmacy Margin By Dosage Form", department, false);
            if (useDosageForm && item.getDosageForm() != null) {
                return item.getDosageForm();
            }
        }
        Category category = item.getCategory();
        if (category == null && item instanceof Investigation) {
            category = ((Investigation) item).getInvestigationCategory();
        }
        return category;
    }

    public PriceMatrix fetchInwardMargin(Item item, double serviceValue, Department department) {

        PriceMatrix inwardPriceAdjustment;
        Category category = resolveInwardMatrixCategory(item, department);

        inwardPriceAdjustment = getInwardPriceAdjustment(department, serviceValue, category);

        if (inwardPriceAdjustment == null && category != null) {
            inwardPriceAdjustment = getInwardPriceAdjustment(department, serviceValue, category.getParentCategory());
        }

        if (inwardPriceAdjustment == null) {
            return null;
        }

        return inwardPriceAdjustment;

    }

    // =========================================================================
    // Admission-type-aware fetchInwardMargin overloads (issue #21551)
    //
    // Mirror the existing fetchInwardMargin chain but thread the bill's
    // admission type through to the admission-type-aware getInwardPriceAdjustment
    // lookups. A null admissionType restricts the lookup to wildcard (NULL)
    // rows only — admission-type-specific rows are never returned without an
    // admission context — so callers with no admission context pass null safely.
    // =========================================================================

    public PriceMatrix fetchInwardMargin(BillItem billItem, double serviceValue, Department department, PaymentMethod paymentMethod, AdmissionType admissionType) {
        return fetchInwardMargin(billItem.getItem(), serviceValue, department, paymentMethod, admissionType);
    }

    public PriceMatrix fetchInwardMargin(Item item, double serviceValue, Department department, PaymentMethod paymentMethod, AdmissionType admissionType) {
        boolean isPaymentMethodAllowedInInwardMatrix = configOptionApplicationController.getBooleanValueByKey("Inward Matrix - Allow PaymentMethod for Inward Matrix Calculation", false);
        Category category = resolveInwardMatrixCategory(item, department);
        PriceMatrix inwardPriceAdjustment;
        if (isPaymentMethodAllowedInInwardMatrix) {
            inwardPriceAdjustment = getInwardPriceAdjustment(department, serviceValue, category, paymentMethod, admissionType);
        } else {
            inwardPriceAdjustment = getInwardPriceAdjustment(department, serviceValue, category, admissionType);
        }
        if (inwardPriceAdjustment == null && category != null) {
            if (isPaymentMethodAllowedInInwardMatrix) {
                inwardPriceAdjustment = getInwardPriceAdjustment(department, serviceValue, category.getParentCategory(), paymentMethod, admissionType);
            } else {
                inwardPriceAdjustment = getInwardPriceAdjustment(department, serviceValue, category.getParentCategory(), admissionType);
            }
        }
        return inwardPriceAdjustment;
    }

    public PriceMatrix fetchInwardMargin(BillItem billItem, double serviceValue, Department department, PaymentMethod paymentMethod, Institution creditCompany, AdmissionType admissionType) {
        return fetchInwardMargin(billItem.getItem(), serviceValue, department, paymentMethod, creditCompany, admissionType);
    }

    public PriceMatrix fetchInwardMargin(Item item, double serviceValue, Department department, PaymentMethod paymentMethod, Institution creditCompany, AdmissionType admissionType) {
        if (creditCompany != null) {
            PriceMatrix result = fetchInwardMarginWithCreditCompany(item, serviceValue, department, paymentMethod, creditCompany, admissionType);
            if (result != null) {
                return result;
            }
        }
        return fetchInwardMargin(item, serviceValue, department, paymentMethod, admissionType);
    }

    private PriceMatrix fetchInwardMarginWithCreditCompany(Item item, double serviceValue, Department department, PaymentMethod paymentMethod, Institution creditCompany, AdmissionType admissionType) {
        boolean isPaymentMethodAllowedInInwardMatrix = configOptionApplicationController.getBooleanValueByKey("Inward Matrix - Allow PaymentMethod for Inward Matrix Calculation", false);
        Category category = resolveInwardMatrixCategory(item, department);
        PriceMatrix result;
        if (isPaymentMethodAllowedInInwardMatrix) {
            result = getInwardPriceAdjustment(department, serviceValue, category, paymentMethod, creditCompany, admissionType);
        } else {
            result = getInwardPriceAdjustment(department, serviceValue, category, creditCompany, admissionType);
        }
        if (result == null && category != null) {
            if (isPaymentMethodAllowedInInwardMatrix) {
                result = getInwardPriceAdjustment(department, serviceValue, category.getParentCategory(), paymentMethod, creditCompany, admissionType);
            } else {
                result = getInwardPriceAdjustment(department, serviceValue, category.getParentCategory(), creditCompany, admissionType);
            }
        }
        return result;
    }

    // =========================================================================
    // Room-category-aware fetchInwardMargin overloads (issue #21977)
    //
    // Thread the patient's current room category through to the room-category-
    // aware getInwardPriceAdjustment lookup. A null roomCategory restricts the
    // lookup to wildcard (NULL) rows, so callers with no room context behave
    // exactly as before. The category cascade (item category then parent
    // category) and the config-gated payment-method dimension are preserved.
    // =========================================================================

    public PriceMatrix fetchInwardMargin(BillItem billItem, double serviceValue, Department department,
            PaymentMethod paymentMethod, Institution creditCompany, AdmissionType admissionType, RoomCategory roomCategory) {
        return fetchInwardMargin(billItem.getItem(), serviceValue, department, paymentMethod, creditCompany, admissionType, roomCategory);
    }

    public PriceMatrix fetchInwardMargin(Item item, double serviceValue, Department department,
            PaymentMethod paymentMethod, Institution creditCompany, AdmissionType admissionType, RoomCategory roomCategory) {
        boolean isPaymentMethodAllowedInInwardMatrix = configOptionApplicationController.getBooleanValueByKey("Inward Matrix - Allow PaymentMethod for Inward Matrix Calculation", false);
        Category category = resolveInwardMatrixCategory(item, department);
        PaymentMethod pm = isPaymentMethodAllowedInInwardMatrix ? paymentMethod : null;
        PriceMatrix result = getInwardPriceAdjustment(department, serviceValue, category, pm, creditCompany, admissionType, roomCategory);
        if (result == null && category != null) {
            result = getInwardPriceAdjustment(department, serviceValue, category.getParentCategory(), pm, creditCompany, admissionType, roomCategory);
        }
        return result;
    }

    /**
     * Inward-margin lookup for room charges themselves (room/maintenance/
     * linen/nursing/MO/administration/medical-care), as opposed to a service
     * or pharmacy item. These matrix rows are configured with no category
     * (category is null) and a room category, via the room-category price
     * matrix admin page.
     */
    public PriceMatrix fetchRoomChargeMargin(Department department, double chargeValue, PaymentMethod paymentMethod,
            Institution creditCompany, AdmissionType admissionType, RoomCategory roomCategory) {
        if (department == null) {
            return null;
        }
        boolean isPaymentMethodAllowedInInwardMatrix = configOptionApplicationController.getBooleanValueByKey("Inward Matrix - Allow PaymentMethod for Inward Matrix Calculation", false);
        PaymentMethod pm = isPaymentMethodAllowedInInwardMatrix ? paymentMethod : null;
        return getRoomChargePriceAdjustment(department, chargeValue, pm, creditCompany, admissionType, roomCategory);
    }

    private InwardPriceAdjustment getRoomChargePriceAdjustment(Department department, double dbl, PaymentMethod paymentMethod,
            Institution creditCompany, AdmissionType admissionType, RoomCategory roomCategory) {
        StringBuilder sql = new StringBuilder("select a from InwardPriceAdjustment a "
                + " where a.retired=false"
                + " and a.category is null "
                + " and a.department=:dep"
                + " and (a.fromPrice <= :frPrice and a.toPrice >= :tPrice)");
        HashMap hm = new HashMap();
        hm.put("dep", department);
        hm.put("frPrice", toBandValue(dbl));
        hm.put("tPrice", toBandValue(dbl));

        if (paymentMethod != null) {
            sql.append(" and a.paymentMethod=:pm");
            hm.put("pm", paymentMethod);
        }

        if (creditCompany == null) {
            sql.append(" and a.creditCompany is null");
        } else {
            sql.append(" and a.creditCompany=:cc");
            hm.put("cc", creditCompany);
        }

        if (admissionType == null) {
            sql.append(" and a.admissionType is null");
        } else {
            sql.append(" and (a.admissionType=:at or a.admissionType is null)");
            hm.put("at", admissionType);
        }

        sql.append(roomCategoryPredicate(roomCategory));
        if (roomCategory != null) {
            hm.put("rc", roomCategory);
        }

        sql.append(inwardMatrixOrderBy(admissionType != null, roomCategory != null));

        return firstInwardPriceAdjustment(findInwardPriceAdjustments(sql.toString(), hm));
    }

    public double getItemWithInwardMargin(Item item) {
        if (item == null) {
            return 0.0;
        }

        PriceMatrix inwardPriceAdjustment;

        Category category = resolveInwardMatrixCategory(item, item.getDepartment());
        if (category == null) {
            return item.getTotal();
        }
        inwardPriceAdjustment = getInwardPriceAdjustment(item.getDepartment(), item.getTotal(), category);
        if (inwardPriceAdjustment == null) {
            inwardPriceAdjustment = getInwardPriceAdjustment(item.getDepartment(), item.getTotal(), category.getParentCategory());
        }
        if (inwardPriceAdjustment == null) {
            return item.getTotal();
        }
        return item.getTotal() * (inwardPriceAdjustment.getMargin() + 100) / 100;
    }

    @Inject
    SessionController sessionController;

    /**
     * Price bands are matched inclusively on both ends (issue #24245). Bands
     * are configured as closed ranges such as 10.01-50 and 50.01-100, so a
     * strict comparison left a price exactly on an edge (50, 100, 500 ...)
     * matching no row and getting 0% margin. When two rows share an edge
     * (e.g. 0-50 and 50-100), the higher band wins.
     */
    private static final String BAND_TIE_BREAK_ORDER = " order by a.fromPrice desc";

    /**
     * Rounds the value used to pick a price band to 2 decimals so a rate such
     * as 50.004 cannot fall into the 0.01 gap between closed bands (50 / 50.01).
     */
    public static double toBandValue(double value) {
        return BigDecimal.valueOf(value).setScale(2, RoundingMode.HALF_UP).doubleValue();
    }

    public InwardPriceAdjustment getInwardPriceAdjustment(Department department, double dbl, Category category) {
        String sql = "select a from InwardPriceAdjustment a "
                + " where a.retired=false"
                + " and a.category=:cat "
                + " and  a.department=:dep"
                + " and (a.fromPrice <= :frPrice and a.toPrice >= :tPrice)"
                + " and a.creditCompany is null"
                + BAND_TIE_BREAK_ORDER;
        HashMap hm = new HashMap();
        hm.put("dep", department);
        hm.put("frPrice", toBandValue(dbl));
        hm.put("tPrice", toBandValue(dbl));
        hm.put("cat", category);

        return (InwardPriceAdjustment) getPriceMatrixFacade().findFirstByJpql(sql, hm);
    }

    public InwardPriceAdjustment getInwardPriceAdjustment(Department department, double dbl, Category category, PaymentMethod paymentMethod) {
        String sql = "select a from InwardPriceAdjustment a "
                + " where a.retired=false"
                + " and a.category=:cat "
                + " and  a.department=:dep"
                + " and (a.fromPrice <= :frPrice and a.toPrice >= :tPrice)"
                + " and a.paymentMethod=:pm"
                + " and a.creditCompany is null"
                + BAND_TIE_BREAK_ORDER;

        HashMap hm = new HashMap();

        hm.put("pm", paymentMethod);
        hm.put("dep", department);
        hm.put("frPrice", toBandValue(dbl));
        hm.put("tPrice", toBandValue(dbl));
        hm.put("cat", category);

        return (InwardPriceAdjustment) getPriceMatrixFacade().findFirstByJpql(sql, hm);
    }

    public InwardPriceAdjustment getInwardPriceAdjustment(Department department, double dbl, Category category, Institution creditCompany) {
        if (creditCompany == null) {
            return getInwardPriceAdjustment(department, dbl, category);
        }
        String sql = "select a from InwardPriceAdjustment a "
                + " where a.retired=false"
                + " and a.category=:cat "
                + " and a.department=:dep"
                + " and (a.fromPrice <= :frPrice and a.toPrice >= :tPrice)"
                + " and a.creditCompany=:cc"
                + BAND_TIE_BREAK_ORDER;
        HashMap hm = new HashMap();
        hm.put("dep", department);
        hm.put("frPrice", toBandValue(dbl));
        hm.put("tPrice", toBandValue(dbl));
        hm.put("cat", category);
        hm.put("cc", creditCompany);
        return (InwardPriceAdjustment) getPriceMatrixFacade().findFirstByJpql(sql, hm);
    }

    public InwardPriceAdjustment getInwardPriceAdjustment(Department department, double dbl, Category category, PaymentMethod paymentMethod, Institution creditCompany) {
        if (creditCompany == null) {
            return getInwardPriceAdjustment(department, dbl, category, paymentMethod);
        }
        String sql = "select a from InwardPriceAdjustment a "
                + " where a.retired=false"
                + " and a.category=:cat "
                + " and a.department=:dep"
                + " and (a.fromPrice <= :frPrice and a.toPrice >= :tPrice)"
                + " and a.paymentMethod=:pm"
                + " and a.creditCompany=:cc"
                + BAND_TIE_BREAK_ORDER;
        HashMap hm = new HashMap();
        hm.put("pm", paymentMethod);
        hm.put("dep", department);
        hm.put("frPrice", toBandValue(dbl));
        hm.put("tPrice", toBandValue(dbl));
        hm.put("cat", category);
        hm.put("cc", creditCompany);
        return (InwardPriceAdjustment) getPriceMatrixFacade().findFirstByJpql(sql, hm);
    }

    // =========================================================================
    // Admission-type-aware inward price-adjustment lookups (issue #21551)
    //
    // These overloads add the admission type as an optional filter dimension.
    // Semantics (null-as-wildcard, specific-wins):
    //   - A row created WITH an admissionType applies only to bills of that
    //     admission type.
    //   - A row created WITHOUT an admissionType (NULL) is a wildcard and
    //     applies to every admission type — this preserves the behaviour of all
    //     existing matrices, which have no admission type set.
    //   - When both a matching specific row and a wildcard row exist for the
    //     same dept/category/price-range, the specific row wins.
    //   - When admissionType is null at the call site (no admission context),
    //     the query collapses to "a.admissionType is null", i.e. identical to
    //     the legacy overloads above.
    //
    // The legacy overloads (and every existing caller) are left untouched, so
    // this change is purely additive and backward compatible.
    // =========================================================================

    /**
     * Picks the best match from an admission-type-filtered result list ordered
     * so a specific-admissionType row precedes the wildcard (NULL) row.
     */
    private InwardPriceAdjustment firstInwardPriceAdjustment(List<InwardPriceAdjustment> list) {
        if (list == null || list.isEmpty()) {
            return null;
        }
        return list.get(0);
    }

    @SuppressWarnings("unchecked")
    private List<InwardPriceAdjustment> findInwardPriceAdjustments(String jpql, Map hm) {
        return getPriceMatrixFacade().findByJpql(jpql, hm, 2);
    }

    /**
     * Builds the admission-type WHERE/ORDER fragment for inward margin lookups.
     *
     * When {@code admissionType} is null (no admission context) the lookup must
     * still exclude admission-type-specific rows — those apply ONLY to their
     * admission type — so it restricts to wildcard (NULL) rows. When an
     * admission type is supplied, both the matching specific row and the
     * wildcard row are eligible, with the specific row ordered first so it wins.
     */
    private String admissionTypePredicate(AdmissionType admissionType) {
        if (admissionType == null) {
            return " and a.admissionType is null" + BAND_TIE_BREAK_ORDER;
        }
        return " and (a.admissionType=:at or a.admissionType is null)"
                + " order by case when a.admissionType is null then 1 else 0 end, a.fromPrice desc";
    }

    public InwardPriceAdjustment getInwardPriceAdjustment(Department department, double dbl, Category category, AdmissionType admissionType) {
        String sql = "select a from InwardPriceAdjustment a "
                + " where a.retired=false"
                + " and a.category=:cat "
                + " and  a.department=:dep"
                + " and (a.fromPrice <= :frPrice and a.toPrice >= :tPrice)"
                + " and a.creditCompany is null"
                + admissionTypePredicate(admissionType);
        HashMap hm = new HashMap();
        hm.put("dep", department);
        hm.put("frPrice", toBandValue(dbl));
        hm.put("tPrice", toBandValue(dbl));
        hm.put("cat", category);
        if (admissionType != null) {
            hm.put("at", admissionType);
        }
        return firstInwardPriceAdjustment(findInwardPriceAdjustments(sql, hm));
    }

    public InwardPriceAdjustment getInwardPriceAdjustment(Department department, double dbl, Category category, PaymentMethod paymentMethod, AdmissionType admissionType) {
        String sql = "select a from InwardPriceAdjustment a "
                + " where a.retired=false"
                + " and a.category=:cat "
                + " and  a.department=:dep"
                + " and (a.fromPrice <= :frPrice and a.toPrice >= :tPrice)"
                + " and a.paymentMethod=:pm"
                + " and a.creditCompany is null"
                + admissionTypePredicate(admissionType);
        HashMap hm = new HashMap();
        hm.put("pm", paymentMethod);
        hm.put("dep", department);
        hm.put("frPrice", toBandValue(dbl));
        hm.put("tPrice", toBandValue(dbl));
        hm.put("cat", category);
        if (admissionType != null) {
            hm.put("at", admissionType);
        }
        return firstInwardPriceAdjustment(findInwardPriceAdjustments(sql, hm));
    }

    public InwardPriceAdjustment getInwardPriceAdjustment(Department department, double dbl, Category category, Institution creditCompany, AdmissionType admissionType) {
        if (creditCompany == null) {
            return getInwardPriceAdjustment(department, dbl, category, admissionType);
        }
        String sql = "select a from InwardPriceAdjustment a "
                + " where a.retired=false"
                + " and a.category=:cat "
                + " and a.department=:dep"
                + " and (a.fromPrice <= :frPrice and a.toPrice >= :tPrice)"
                + " and a.creditCompany=:cc"
                + admissionTypePredicate(admissionType);
        HashMap hm = new HashMap();
        hm.put("dep", department);
        hm.put("frPrice", toBandValue(dbl));
        hm.put("tPrice", toBandValue(dbl));
        hm.put("cat", category);
        hm.put("cc", creditCompany);
        if (admissionType != null) {
            hm.put("at", admissionType);
        }
        return firstInwardPriceAdjustment(findInwardPriceAdjustments(sql, hm));
    }

    public InwardPriceAdjustment getInwardPriceAdjustment(Department department, double dbl, Category category, PaymentMethod paymentMethod, Institution creditCompany, AdmissionType admissionType) {
        if (creditCompany == null) {
            return getInwardPriceAdjustment(department, dbl, category, paymentMethod, admissionType);
        }
        String sql = "select a from InwardPriceAdjustment a "
                + " where a.retired=false"
                + " and a.category=:cat "
                + " and a.department=:dep"
                + " and (a.fromPrice <= :frPrice and a.toPrice >= :tPrice)"
                + " and a.paymentMethod=:pm"
                + " and a.creditCompany=:cc"
                + admissionTypePredicate(admissionType);
        HashMap hm = new HashMap();
        hm.put("pm", paymentMethod);
        hm.put("dep", department);
        hm.put("frPrice", toBandValue(dbl));
        hm.put("tPrice", toBandValue(dbl));
        hm.put("cat", category);
        hm.put("cc", creditCompany);
        if (admissionType != null) {
            hm.put("at", admissionType);
        }
        return firstInwardPriceAdjustment(findInwardPriceAdjustments(sql, hm));
    }

    // =========================================================================
    // Room-category-aware inward price-adjustment lookup (issue #21977)
    //
    // Adds the patient's current room category as an optional matrix dimension,
    // additive on top of the existing paymentMethod / creditCompany /
    // admissionType dimensions. Semantics mirror admissionType (issue #21551):
    //
    //   - A row created WITH a roomCategory applies only to that room category.
    //   - A row created WITHOUT a roomCategory (NULL) is a wildcard and applies
    //     to every room category — this preserves the behaviour of all existing
    //     matrices, which have no room category set.
    //   - When both a matching room-category-specific row and a wildcard row
    //     exist for the same dept/category/price-range (and payment method /
    //     credit company / admission type), the specific row wins.
    //   - When roomCategory is null at the call site (patient not in a room yet),
    //     the lookup restricts to wildcard (NULL) rows only, identical to the
    //     legacy behaviour.
    //
    // Rather than doubling every existing overload, all of them are consolidated
    // to delegate to one predicate-builder that appends a WHERE fragment per
    // supplied dimension and orders wildcards last. The tie-break between
    // admission-type specificity and room-category specificity is controlled by
    // the config option below so deployments can choose which dimension is the
    // dominant sort key.
    // =========================================================================

    private static final String CONFIG_ROOM_CATEGORY_OVER_ADMISSION_TYPE =
            "Inward Matrix - Room Category takes priority over Admission Type";

    /**
     * Builds the ORDER BY that ranks the most specific matrix row first and the
     * full wildcard row last, across the admissionType and roomCategory
     * dimensions. Each dimension contributes 0 when specific and 1 when wildcard
     * (NULL). The config flag decides which dimension is the primary sort key;
     * a row that is specific on both always outranks any partially-specific row,
     * which in turn outranks the full wildcard.
     */
    private String inwardMatrixOrderBy(boolean admissionTypeSupplied, boolean roomCategorySupplied) {
        if (!admissionTypeSupplied && !roomCategorySupplied) {
            return BAND_TIE_BREAK_ORDER;
        }
        String roomRank = roomCategorySupplied
                ? "case when a.roomCategory is null then 1 else 0 end" : null;
        String admRank = admissionTypeSupplied
                ? "case when a.admissionType is null then 1 else 0 end" : null;
        boolean roomFirst = configOptionApplicationController
                .getBooleanValueByKey(CONFIG_ROOM_CATEGORY_OVER_ADMISSION_TYPE, false);
        StringBuilder order = new StringBuilder(" order by ");
        if (roomRank != null && admRank != null) {
            order.append(roomFirst ? roomRank + ", " + admRank : admRank + ", " + roomRank);
        } else {
            order.append(roomRank != null ? roomRank : admRank);
        }
        order.append(", a.fromPrice desc");
        return order.toString();
    }

    /**
     * Appends the "(a.roomCategory = :rc or a.roomCategory is null)" fragment
     * when a room category is supplied, else restricts to wildcard rows only —
     * so a caller with no room context never picks up a room-specific row.
     */
    private String roomCategoryPredicate(RoomCategory roomCategory) {
        if (roomCategory == null) {
            return " and a.roomCategory is null";
        }
        return " and (a.roomCategory=:rc or a.roomCategory is null)";
    }

    /**
     * Full inward price-adjustment lookup with every optional dimension threaded
     * through. paymentMethod / creditCompany / admissionType / roomCategory are
     * each optional (null = not filtered / wildcard-only, per the semantics
     * documented above). This is the single method all the public overloads
     * ultimately delegate to.
     */
    public InwardPriceAdjustment getInwardPriceAdjustment(Department department, double dbl, Category category,
            PaymentMethod paymentMethod, Institution creditCompany, AdmissionType admissionType, RoomCategory roomCategory) {
        StringBuilder sql = new StringBuilder("select a from InwardPriceAdjustment a "
                + " where a.retired=false"
                + " and a.category=:cat "
                + " and a.department=:dep"
                + " and (a.fromPrice <= :frPrice and a.toPrice >= :tPrice)");
        HashMap hm = new HashMap();
        hm.put("dep", department);
        hm.put("frPrice", toBandValue(dbl));
        hm.put("tPrice", toBandValue(dbl));
        hm.put("cat", category);

        if (paymentMethod == null) {
            // No payment-method filter: match rows regardless of payment method.
        } else {
            sql.append(" and a.paymentMethod=:pm");
            hm.put("pm", paymentMethod);
        }

        if (creditCompany == null) {
            sql.append(" and a.creditCompany is null");
        } else {
            sql.append(" and a.creditCompany=:cc");
            hm.put("cc", creditCompany);
        }

        if (admissionType == null) {
            sql.append(" and a.admissionType is null");
        } else {
            sql.append(" and (a.admissionType=:at or a.admissionType is null)");
            hm.put("at", admissionType);
        }

        sql.append(roomCategoryPredicate(roomCategory));
        if (roomCategory != null) {
            hm.put("rc", roomCategory);
        }

        sql.append(inwardMatrixOrderBy(admissionType != null, roomCategory != null));

        return firstInwardPriceAdjustment(findInwardPriceAdjustments(sql.toString(), hm));
    }

    public InwardMemberShipDiscount getInwardMemberDisCount(PaymentMethod paymentMethod, MembershipScheme membershipScheme, Institution ins, InwardChargeType inwardChargeType, AdmissionType admissionType) {
        String sql;
        HashMap hm = new HashMap();
        hm.put("p", paymentMethod);
        hm.put("admTp", admissionType);
        hm.put("inw", inwardChargeType);
        if (membershipScheme != null) {
            hm.put("m", membershipScheme);
            if (ins != null) {
                sql = "Select i from InwardMemberShipDiscount i"
                        + "  where i.retired=false "
                        + " and i.membershipScheme=:m "
                        + " and i.admissionType=:admTp "
                        + " and i.paymentMethod=:p "
                        + " and i.inwardChargeType=:inw"
                        + " and i.roomCategory is null "
                        + " and i.institution=:ins ";
                hm.put("ins", ins);
            } else {
                sql = "Select i from InwardMemberShipDiscount i "
                        + " where i.retired=false "
                        + " and  i.membershipScheme=:m "
                        + " and i.admissionType=:admTp "
                        + " and i.paymentMethod=:p "
                        + " and i.inwardChargeType=:inw "
                        + " and i.roomCategory is null "
                        + " and i.institution is null ";
            }
        } else {
            if (ins != null) {
                sql = "Select i from InwardMemberShipDiscount i "
                        + " where i.retired=false "
                        + " and i.paymentMethod=:p "
                        + " and i.admissionType=:admTp "
                        + " and i.inwardChargeType=:inw "
                        + " and i.institution=:ins"
                        + " and i.roomCategory is null "
                        + " and i.membershipScheme is null ";
                hm.put("ins", ins);
            } else {
                sql = "Select i from InwardMemberShipDiscount i "
                        + " where i.retired=false "
                        + " and i.paymentMethod=:p "
                        + " and i.admissionType=:admTp "
                        + " and i.inwardChargeType=:inw "
                        + " and i.membershipScheme is null"
                        + " and i.roomCategory is null "
                        + " and i.institution is null ";
            }
        }

        InwardMemberShipDiscount imsd = (InwardMemberShipDiscount) getPriceMatrixFacade().findFirstByJpql(sql, hm);

        if (imsd != null) {
        }

        return imsd;
    }

    public InwardMemberShipDiscount getInwardMemberDisCount(PaymentMethod paymentMethod, MembershipScheme membershipScheme, Institution ins, InwardChargeType inwardChargeType, AdmissionType admissionType, RoomCategory roomCategory) {
        String sql;
        HashMap hm = new HashMap();
        hm.put("p", paymentMethod);
        hm.put("admTp", admissionType);
        hm.put("inw", inwardChargeType);
        hm.put("rmCat", roomCategory);
        if (membershipScheme != null) {
            hm.put("m", membershipScheme);
            if (ins != null) {
                sql = "Select i from InwardMemberShipDiscount i"
                        + "  where i.retired=false "
                        + " and i.membershipScheme=:m "
                        + " and i.admissionType=:admTp "
                        + " and i.roomCategory=:rmCat "
                        + " and i.paymentMethod=:p "
                        + " and i.inwardChargeType=:inw"
                        + " and i.institution=:ins ";
                hm.put("ins", ins);
            } else {
                sql = "Select i from InwardMemberShipDiscount i "
                        + " where i.retired=false "
                        + " and  i.membershipScheme=:m "
                        + " and i.admissionType=:admTp "
                        + " and i.roomCategory=:rmCat "
                        + " and i.paymentMethod=:p "
                        + " and i.inwardChargeType=:inw "
                        + " and i.institution is null ";
            }
        } else {
            if (ins != null) {
                sql = "Select i from InwardMemberShipDiscount i "
                        + " where i.retired=false "
                        + " and i.paymentMethod=:p "
                        + " and i.admissionType=:admTp "
                        + " and i.roomCategory=:rmCat "
                        + " and i.inwardChargeType=:inw "
                        + " and i.institution=:ins"
                        + " and i.membershipScheme is null ";
                hm.put("ins", ins);
            } else {
                sql = "Select i from InwardMemberShipDiscount i "
                        + " where i.retired=false "
                        + " and i.paymentMethod=:p "
                        + " and i.admissionType=:admTp "
                        + " and i.roomCategory=:rmCat "
                        + " and i.inwardChargeType=:inw "
                        + " and i.membershipScheme is null"
                        + " and i.institution is null ";
            }
        }

        InwardMemberShipDiscount imsd = (InwardMemberShipDiscount) getPriceMatrixFacade().findFirstByJpql(sql, hm);

        if (imsd != null) {
        }

        return imsd;
    }

    public PriceMatrix getChannellingDisCount(PaymentMethod paymentMethod, MembershipScheme membershipScheme, Department department) {
        PriceMatrix channellingPriceMatrix = null;
        if (channellingPriceMatrix == null) {
            channellingPriceMatrix = fetchChannellingMemberShipDiscount(membershipScheme, paymentMethod, department);
        }

        return channellingPriceMatrix;
    }

    public OpdMemberShipDiscount getOpdMemberDisCount(PaymentMethod paymentMethod, MembershipScheme membershipScheme, Department department, Category category) {
        OpdMemberShipDiscount opdMemberShipDiscount = null;

        //Get Discount From Parent Category
        if (opdMemberShipDiscount == null && category != null && category.getParentCategory() != null) {
            opdMemberShipDiscount = fetchOpdMemberShipDiscount(membershipScheme, paymentMethod, category.getParentCategory());
        }
        //Get Discount From Parent Category
        if (opdMemberShipDiscount == null && category != null) {
            opdMemberShipDiscount = fetchOpdMemberShipDiscount(membershipScheme, paymentMethod, category);
        }

        //Get Discount From Department
        if (opdMemberShipDiscount == null) {
            opdMemberShipDiscount = fetchOpdMemberShipDiscount(membershipScheme, paymentMethod, department);
        }

        return opdMemberShipDiscount;
    }

    public PharmacyMemberShipDiscount getPharmacyMemberDisCount(PaymentMethod paymentMethod, MembershipScheme membershipScheme, Department department, Category category) {
        //// // System.out.println("getPharmacyMemberDisCount");
        PharmacyMemberShipDiscount opdMemberShipDiscount = null;

        String jpql;
        HashMap hm = new HashMap();
        hm.put("p", paymentMethod);
        hm.put("m", membershipScheme);
        hm.put("cat", category);
        hm.put("dep", department);
        jpql = "Select i from PharmacyMemberShipDiscount i"
                + "  where i.retired=false "
                + " and i.membershipScheme=:m "
                + " and i.paymentMethod=:p"
                + " and i.category=:cat "
                + " and i.department=:dep ";
        return (PharmacyMemberShipDiscount) getPriceMatrixFacade().findFirstByJpql(jpql, hm);
    }

    public OpdMemberShipDiscount getOpdMemberDisCount(PaymentMethod paymentMethod, MembershipScheme membershipScheme, Department department) {
        OpdMemberShipDiscount opdMemberShipDiscount = null;
        //Get Discount From Parent Category
        //Get Discount From Parent Category
        //Get Discount From Parent Category

        //Get Discount From Department
        if (opdMemberShipDiscount == null) {
            opdMemberShipDiscount = fetchOpdMemberShipDiscount(membershipScheme, paymentMethod, department);
        }

        return opdMemberShipDiscount;
    }

    // NEW: DTO-based method - returns only discount percent (optimized for performance)
    public Double getPaymentSchemeDiscountPercent(PaymentMethod paymentMethod, PaymentScheme paymentScheme, Department department, Item item) {
        // Skip discount calculation if no payment scheme is selected
        if (paymentScheme == null) {
            System.out.println("            >>> getPaymentSchemeDiscountPercent (DTO - WITH PaymentScheme) SKIPPED - No PaymentScheme selected");
            return 0.0;
        }

        long startTime = System.currentTimeMillis();
        System.out.println("            >>> getPaymentSchemeDiscountPercent (DTO - WITH PaymentScheme) START - PaymentMethod: " + paymentMethod + ", PaymentScheme: " + (paymentScheme != null ? paymentScheme.getName() : "null"));

        Double discountPercent = null;
        Category category = null;

        if (item != null) {
            category = item.getCategory();
            System.out.println("            >>> Item: " + item.getName() + ", Category: " + (category != null ? category.getName() : "null"));
        }

        //Get Discount From Item
        long beforeItem = System.currentTimeMillis();
        discountPercent = fetchPaymentSchemeDiscountPercent(paymentScheme, paymentMethod, item);
        System.out.println("            >>> fetchDiscountPercent(Item): " + (System.currentTimeMillis() - beforeItem) + "ms - Result: " + (discountPercent != null ? discountPercent + "%" : "null"));

        //Get Discount From Category (if Item level returns null OR 0.0)
        if (discountPercent == null || discountPercent == 0.0) {
            long beforeCategory = System.currentTimeMillis();
            discountPercent = fetchPaymentSchemeDiscountPercent(paymentScheme, paymentMethod, category);
            System.out.println("            >>> fetchDiscountPercent(Category): " + (System.currentTimeMillis() - beforeCategory) + "ms - Result: " + (discountPercent != null ? discountPercent + "%" : "null"));
        }

        //Get Discount From Parent Category (if Category returns null OR 0.0)
        if ((discountPercent == null || discountPercent == 0.0) && category != null) {
            long beforeParent = System.currentTimeMillis();
            discountPercent = fetchPaymentSchemeDiscountPercent(paymentScheme, paymentMethod, category.getParentCategory());
            System.out.println("            >>> fetchDiscountPercent(ParentCategory): " + (System.currentTimeMillis() - beforeParent) + "ms - Result: " + (discountPercent != null ? discountPercent + "%" : "null"));
        }

        //Get Discount From Department (if Parent Category returns null OR 0.0)
        if (discountPercent == null || discountPercent == 0.0) {
            long beforeDept = System.currentTimeMillis();
            discountPercent = fetchPaymentSchemeDiscountPercent(paymentScheme, paymentMethod, department);
            System.out.println("            >>> fetchDiscountPercent(Department): " + (System.currentTimeMillis() - beforeDept) + "ms - Result: " + (discountPercent != null ? discountPercent + "%" : "null"));
        }

        System.out.println("            >>> getPaymentSchemeDiscountPercent TOTAL: " + (System.currentTimeMillis() - startTime) + "ms");
        return discountPercent != null ? discountPercent : 0.0;
    }

    // OLD: Entity-based method (kept for backward compatibility)
    public PaymentSchemeDiscount getPaymentSchemeDiscount(PaymentMethod paymentMethod, PaymentScheme paymentScheme, Department department, Item item) {
        // Skip discount calculation if no payment scheme is selected
        if (paymentScheme == null) {
            System.out.println("            >>> getPaymentSchemeDiscount (WITH PaymentScheme) SKIPPED - No PaymentScheme selected");
            return null;
        }

        long startTime = System.currentTimeMillis();
        System.out.println("            >>> getPaymentSchemeDiscount (WITH PaymentScheme) START - PaymentMethod: " + paymentMethod + ", PaymentScheme: " + (paymentScheme != null ? paymentScheme.getName() : "null"));

        PaymentSchemeDiscount paymentSchemeDiscount = null;
        Category category = null;

        if (item != null) {
            category = item.getCategory();
            System.out.println("            >>> Item: " + item.getName() + ", Category: " + (category != null ? category.getName() : "null"));
        }

        //Get Discount From Item
        long beforeItem = System.currentTimeMillis();
        paymentSchemeDiscount = fetchPaymentSchemeDiscount(paymentScheme, paymentMethod, item);
        System.out.println("            >>> fetchPaymentSchemeDiscount(Item): " + (System.currentTimeMillis() - beforeItem) + "ms - Result: " + (paymentSchemeDiscount != null ? "FOUND" : "null"));

        //Get Discount From Category
        if (paymentSchemeDiscount == null) {
            long beforeCategory = System.currentTimeMillis();
            paymentSchemeDiscount = fetchPaymentSchemeDiscount(paymentScheme, paymentMethod, category);
            System.out.println("            >>> fetchPaymentSchemeDiscount(Category): " + (System.currentTimeMillis() - beforeCategory) + "ms - Result: " + (paymentSchemeDiscount != null ? "FOUND" : "null"));
        }

        //Get Discount From Parent Category
        if (paymentSchemeDiscount == null && category != null) {
            long beforeParent = System.currentTimeMillis();
            paymentSchemeDiscount = fetchPaymentSchemeDiscount(paymentScheme, paymentMethod, category.getParentCategory());
            System.out.println("            >>> fetchPaymentSchemeDiscount(ParentCategory): " + (System.currentTimeMillis() - beforeParent) + "ms - Result: " + (paymentSchemeDiscount != null ? "FOUND" : "null"));

        }

        //Get Discount From Department
        if (paymentSchemeDiscount == null) {
            long beforeDept = System.currentTimeMillis();
            paymentSchemeDiscount = fetchPaymentSchemeDiscount(paymentScheme, paymentMethod, department);
            System.out.println("            >>> fetchPaymentSchemeDiscount(Department): " + (System.currentTimeMillis() - beforeDept) + "ms - Result: " + (paymentSchemeDiscount != null ? "FOUND" : "null"));
        }

        System.out.println("            >>> getPaymentSchemeDiscount TOTAL: " + (System.currentTimeMillis() - startTime) + "ms");
        return paymentSchemeDiscount;
    }

    // OLD: Entity-based method (kept for backward compatibility)
    public PaymentSchemeDiscount getPaymentSchemeDiscount(PaymentMethod paymentMethod, PaymentScheme paymentScheme, Institution creditCompany, Item item) {
        if (paymentMethod == null) {
            System.out.println("Payment Method == Null ----> SKIPPED - No Payment Method selected");
            return null;
        }
        
        if (paymentScheme == null) {
            System.out.println("Payment Scheme == Null ----> SKIPPED - No Payment Scheme selected");
            return null;
        }
        
        if (creditCompany == null) {
            System.out.println("Credit Company == Null ----> SKIPPED - No Credit Company selected");
            return null;
        }

        PaymentSchemeDiscount paymentSchemeDiscount = null;
        Category category = null;

        if (item != null) {
            category = item.getCategory();
        }

        //Get Discount (Item + Credit Company)
        paymentSchemeDiscount = fetchPaymentSchemeDiscount(paymentScheme, creditCompany, paymentMethod, item);

        if (paymentSchemeDiscount == null) {
            //Get Discount (Category + Credit Company)
            paymentSchemeDiscount = fetchPaymentSchemeDiscount(paymentScheme, creditCompany, paymentMethod, category);

            if (paymentSchemeDiscount == null) {
                //Get Discount (Parent Category + Credit Company)
                paymentSchemeDiscount = fetchPaymentSchemeDiscount(paymentScheme, creditCompany, paymentMethod, category.getParentCategory());
            }
        }
        return paymentSchemeDiscount;
    }

    // NEW: DTO-based method - returns only discount percent (optimized for performance)
    public Double getPaymentSchemeDiscountPercent(PaymentMethod paymentMethod, Department department, Item item) {
        // Skip discount calculation if no payment method is provided
        if (paymentMethod == null) {
            System.out.println("            >>> getPaymentSchemeDiscountPercent (DTO - NO PaymentScheme) SKIPPED - No PaymentMethod provided");
            return 0.0;
        }

        long startTime = System.currentTimeMillis();
        System.out.println("            >>> getPaymentSchemeDiscountPercent (DTO - NO PaymentScheme) START - PaymentMethod: " + paymentMethod);

        Double discountPercent = null;
        Category category = null;

        if (item != null) {
            category = item.getCategory();
            System.out.println("            >>> Item: " + item.getName() + ", Category: " + (category != null ? category.getName() : "null"));
        }

        //Get Discount From Item
        long beforeItem = System.currentTimeMillis();
        discountPercent = fetchPaymentSchemeDiscountPercent(paymentMethod, item);
        System.out.println("            >>> fetchDiscountPercent(Item): " + (System.currentTimeMillis() - beforeItem) + "ms - Result: " + (discountPercent != null ? discountPercent + "%" : "null"));

        //Get Discount From Category
        if (discountPercent == null) {
            long beforeCategory = System.currentTimeMillis();
            discountPercent = fetchPaymentSchemeDiscountPercent(paymentMethod, category);
            System.out.println("            >>> fetchDiscountPercent(Category): " + (System.currentTimeMillis() - beforeCategory) + "ms - Result: " + (discountPercent != null ? discountPercent + "%" : "null"));
        }

        //Get Discount From Parent Category
        if (discountPercent == null && category != null) {
            long beforeParent = System.currentTimeMillis();
            discountPercent = fetchPaymentSchemeDiscountPercent(paymentMethod, category.getParentCategory());
            System.out.println("            >>> fetchDiscountPercent(ParentCategory): " + (System.currentTimeMillis() - beforeParent) + "ms - Result: " + (discountPercent != null ? discountPercent + "%" : "null"));
        }

        //Get Discount From Department
        if (discountPercent == null) {
            long beforeDept = System.currentTimeMillis();
            discountPercent = fetchPaymentSchemeDiscountPercent(paymentMethod, department);
            System.out.println("            >>> fetchDiscountPercent(Department): " + (System.currentTimeMillis() - beforeDept) + "ms - Result: " + (discountPercent != null ? discountPercent + "%" : "null"));
        }

        System.out.println("            >>> getPaymentSchemeDiscountPercent TOTAL: " + (System.currentTimeMillis() - startTime) + "ms");
        return discountPercent != null ? discountPercent : 0.0;
    }

    // OLD: Entity-based method (kept for backward compatibility)
    public PaymentSchemeDiscount getPaymentSchemeDiscount(PaymentMethod paymentMethod, Department department, Item item) {
        // Skip discount calculation if no payment method is provided
        if (paymentMethod == null) {
            System.out.println("            >>> getPaymentSchemeDiscount (NO PaymentScheme) SKIPPED - No PaymentMethod provided");
            return null;
        }

        long startTime = System.currentTimeMillis();
        System.out.println("            >>> getPaymentSchemeDiscount (NO PaymentScheme) START - PaymentMethod: " + paymentMethod);

        PaymentSchemeDiscount paymentSchemeDiscount;
        Category category = null;

        if (item != null) {
            category = item.getCategory();
            System.out.println("            >>> Item: " + item.getName() + ", Category: " + (category != null ? category.getName() : "null"));
        }

        //Get Discount From Item
        long beforeItem = System.currentTimeMillis();
        paymentSchemeDiscount = fetchPaymentSchemeDiscount(paymentMethod, item);
        System.out.println("            >>> fetchPaymentSchemeDiscount(Item): " + (System.currentTimeMillis() - beforeItem) + "ms - Result: " + (paymentSchemeDiscount != null ? "FOUND" : "null"));

        //Get Discount From Category
        if (paymentSchemeDiscount == null) {
            long beforeCategory = System.currentTimeMillis();
            paymentSchemeDiscount = fetchPaymentSchemeDiscount(paymentMethod, category);
            System.out.println("            >>> fetchPaymentSchemeDiscount(Category): " + (System.currentTimeMillis() - beforeCategory) + "ms - Result: " + (paymentSchemeDiscount != null ? "FOUND" : "null"));
        }

        //Get Discount From Parent Category
        if (paymentSchemeDiscount == null && category != null) {
            long beforeParent = System.currentTimeMillis();
            paymentSchemeDiscount = fetchPaymentSchemeDiscount(paymentMethod, category.getParentCategory());
            System.out.println("            >>> fetchPaymentSchemeDiscount(ParentCategory): " + (System.currentTimeMillis() - beforeParent) + "ms - Result: " + (paymentSchemeDiscount != null ? "FOUND" : "null"));

        }

        //Get Discount From Department
        if (paymentSchemeDiscount == null) {
            long beforeDept = System.currentTimeMillis();
            paymentSchemeDiscount = fetchPaymentSchemeDiscount(paymentMethod, department);
            System.out.println("            >>> fetchPaymentSchemeDiscount(Department): " + (System.currentTimeMillis() - beforeDept) + "ms - Result: " + (paymentSchemeDiscount != null ? "FOUND" : "null"));
        }

        System.out.println("            >>> getPaymentSchemeDiscount TOTAL: " + (System.currentTimeMillis() - startTime) + "ms");
        return paymentSchemeDiscount;
    }

    public OpdMemberShipDiscount fetchOpdMemberShipDiscount(MembershipScheme membershipScheme, PaymentMethod paymentMethod, Category category) {
        String sql;
        HashMap hm = new HashMap();
        hm.put("p", paymentMethod);
        hm.put("m", membershipScheme);
        hm.put("cat", category);
        sql = "Select i from OpdMemberShipDiscount i"
                + "  where i.retired=false "
                + " and i.membershipScheme=:m "
                + " and i.paymentMethod=:p"
                + " and i.category=:cat ";

        return (OpdMemberShipDiscount) getPriceMatrixFacade().findFirstByJpql(sql, hm);

    }

    public PaymentSchemeDiscount fetchPaymentSchemeDiscount(PaymentScheme paymentScheme, PaymentMethod paymentMethod, Category category) {
        String sql;
        HashMap hm = new HashMap();
        hm.put("p", paymentMethod);
        hm.put("m", paymentScheme);
        hm.put("cat", category);
        sql = "Select i from PaymentSchemeDiscount i"
                + "  where i.retired=false "
                + " and i.paymentScheme=:m "
                + " and i.paymentMethod=:p"
                + " and i.category=:cat ";
        return (PaymentSchemeDiscount) getPriceMatrixFacade().findFirstByJpql(sql, hm);

    }

    public PaymentSchemeDiscount fetchPaymentSchemeDiscount(PaymentScheme paymentScheme, Institution creditCompany, PaymentMethod paymentMethod, Category category) {
        String sql;
        HashMap hm = new HashMap();
        hm.put("p", paymentMethod);
        hm.put("m", paymentScheme);
        hm.put("cc", creditCompany);
        hm.put("cat", category);
        sql = "Select i from PaymentSchemeDiscount i"
                + "  where i.retired=false "
                + " and i.paymentScheme=:m "
                + " and i.paymentMethod=:p"
                + " and i.creditCompany=:cc"
                + " and i.category=:cat ";
        return (PaymentSchemeDiscount) getPriceMatrixFacade().findFirstByJpql(sql, hm);

    }

    public PaymentSchemeDiscount fetchPaymentSchemeDiscount(PaymentMethod paymentMethod, Category category) {
        String sql;
        HashMap hm = new HashMap();
        hm.put("p", paymentMethod);
        //  hm.put("m", paymentScheme);
        hm.put("cat", category);
        sql = "Select i from PaymentSchemeDiscount i"
                + "  where i.retired=false "
                + " and i.paymentScheme is null "
                + " and i.membershipScheme is null "
                + " and i.paymentMethod=:p"
                + " and i.category=:cat ";

        return (PaymentSchemeDiscount) getPriceMatrixFacade().findFirstByJpql(sql, hm);

    }

    public PaymentSchemeDiscount fetchPaymentSchemeDiscount(PaymentScheme paymentScheme, PaymentMethod paymentMethod, Item item) {
        String jpql;
        HashMap params = new HashMap();
        params.put("p", paymentMethod);
        params.put("m", paymentScheme);
        params.put("i", item);
        jpql = "Select i from PaymentSchemeDiscount i"
                + "  where i.retired=false "
                + " and i.paymentScheme=:m "
                + " and i.paymentMethod=:p"
                + " and i.item=:i ";
        PaymentSchemeDiscount psd = (PaymentSchemeDiscount) getPriceMatrixFacade().findFirstByJpql(jpql, params);
        return psd;
    }

    public PaymentSchemeDiscount fetchPaymentSchemeDiscount(PaymentScheme paymentScheme, Institution creditCompany, PaymentMethod paymentMethod, Item item) {
        System.out.println("fetchPaymentSchemeDiscount with [creditCompany + Item]");
        String jpql;
        HashMap params = new HashMap();
        params.put("p", paymentMethod);
        params.put("m", paymentScheme);
        params.put("cc", creditCompany);
        params.put("i", item);
        jpql = "Select i from PaymentSchemeDiscount i"
                + " where i.retired=false "
                + " and i.paymentScheme=:m "
                + " and i.paymentMethod=:p"
                + " and i.creditCompany=:cc"
                + " and i.item=:i ";
        PaymentSchemeDiscount psd = (PaymentSchemeDiscount) getPriceMatrixFacade().findFirstByJpql(jpql, params);
        return psd;
    }

    public PaymentSchemeDiscount fetchPaymentSchemeDiscount(PaymentMethod paymentMethod, Item item) {
        String sql;
        HashMap hm = new HashMap();
        hm.put("p", paymentMethod);
        // hm.put("m", paymentScheme);
        hm.put("i", item);
        sql = "Select i from PaymentSchemeDiscount i"
                + "  where i.retired=false "
                + " and i.paymentScheme is null "
                + " and i.membershipScheme is null "
                + " and i.paymentMethod=:p"
                + " and i.item=:i ";

        return (PaymentSchemeDiscount) getPriceMatrixFacade().findFirstByJpql(sql, hm);

    }

    public OpdMemberShipDiscount fetchOpdMemberShipDiscount(MembershipScheme membershipScheme, PaymentMethod paymentMethod, Department department) {
        String sql;
        HashMap hm = new HashMap();
        hm.put("p", paymentMethod);
        hm.put("m", membershipScheme);
        hm.put("dep", department);
        sql = "Select i from OpdMemberShipDiscount i"
                + "  where i.retired=false "
                + " and i.membershipScheme=:m "
                + " and i.paymentMethod=:p"
                + " and i.department=:dep ";
        return (OpdMemberShipDiscount) getPriceMatrixFacade().findFirstByJpql(sql, hm);

    }

    public ChannellingMemberShipDiscount fetchChannellingMemberShipDiscount(MembershipScheme membershipScheme, PaymentMethod paymentMethod, Department department) {
        String sql;
        HashMap hm = new HashMap();
        hm.put("p", paymentMethod);
        hm.put("m", membershipScheme);
        hm.put("dep", department);
        sql = "Select i from ChannellingMemberShipDiscount i"
                + "  where i.retired=false "
                + " and i.membershipScheme=:m "
                + " and i.paymentMethod=:p"
                + " and i.department=:dep ";
        return (ChannellingMemberShipDiscount) getPriceMatrixFacade().findFirstByJpql(sql, hm);
    }

    public PaymentSchemeDiscount fetchChannellingMemberShipDiscount(PaymentMethod paymentMethod, PaymentScheme paymentScheme, Category caterogy) {
        String sql;
        HashMap hm = new HashMap();
        hm.put("pm", paymentMethod);
        hm.put("ps", paymentScheme);
        hm.put("cat", caterogy);
        hm.put("bt", BillType.ChannelCash);
        sql = "Select i "
                + " from PaymentSchemeDiscount i"
                + "  where i.retired=false "
                + " and i.paymentScheme=:ps "
                + " and i.paymentMethod=:pm "
                + " and i.billType=:bt "
                + " and i.category=:cat ";
        return paymentSchemeDiscountFacade.findFirstByJpql(sql, hm);
    }

    public PaymentSchemeDiscount fetchPaymentSchemeDiscount(PaymentScheme paymentScheme, PaymentMethod paymentMethod, Department department) {
        String sql;
        HashMap hm = new HashMap();
        hm.put("p", paymentMethod);
        hm.put("m", paymentScheme);
        hm.put("dep", department);
        sql = "Select i from PaymentSchemeDiscount i"
                + "  where i.retired=false "
                + " and i.paymentScheme=:m "
                + " and i.paymentMethod=:p"
                + " and i.department=:dep ";

        return (PaymentSchemeDiscount) getPriceMatrixFacade().findFirstByJpql(sql, hm);

    }

    public PaymentSchemeDiscount fetchPaymentSchemeDiscount(PaymentScheme paymentScheme, PaymentMethod paymentMethod) {
        String sql;
        HashMap hm = new HashMap();
        hm.put("p", paymentMethod);
        hm.put("m", paymentScheme);
        sql = "Select i from PaymentSchemeDiscount i"
                + "  where i.retired=false "
                + " and i.paymentScheme=:m "
                + " and i.paymentMethod=:p"
                + " and i.department is null ";
        if (paymentScheme != null && paymentScheme.isFlatRate()) {
            // Channelling does not use flat rate ranges (#26591). The tick decides, also while the option is off.
            sql += FlatRateDiscountService.NOT_A_FLAT_RATE_RANGE_JPQL;
        }

        return (PaymentSchemeDiscount) getPriceMatrixFacade().findFirstByJpql(sql, hm);

    }

    public PaymentSchemeDiscount fetchPaymentSchemeDiscount(PaymentMethod paymentMethod, Department department) {
        String sql;
        HashMap hm = new HashMap();
        hm.put("p", paymentMethod);
        //    hm.put("m", paymentScheme);
        hm.put("dep", department);
        sql = "Select i from PaymentSchemeDiscount i"
                + "  where i.retired=false "
                + " and i.paymentScheme is null "
                + " and i.membershipScheme is null "
                + " and i.paymentMethod=:p"
                + " and i.department=:dep ";

        return (PaymentSchemeDiscount) getPriceMatrixFacade().findFirstByJpql(sql, hm);

    }

    // NEW: DTO-based fetch methods - return only discount percent (optimized)
    public Double fetchPaymentSchemeDiscountPercent(PaymentScheme paymentScheme, PaymentMethod paymentMethod, Category category) {
        if (category == null) {
            return null;
        }
        String sql;
        HashMap hm = new HashMap();
        hm.put("p", paymentMethod);
        hm.put("m", paymentScheme);
        hm.put("cat", category);
        sql = "Select i.discountPercent from PaymentSchemeDiscount i"
                + "  where i.retired=false "
                + " and i.paymentScheme=:m "
                + " and i.paymentMethod=:p"
                + " and i.category=:cat ";
        try {
            Double result = getPriceMatrixFacade().findDoubleByJpql(sql, hm);
            System.out.println("            >>> DEBUG fetchPaymentSchemeDiscountPercent(Category): Query result = " + result + " (null means no record found)");
            return result;
        } catch (Exception e) {
            System.out.println("            >>> DEBUG fetchPaymentSchemeDiscountPercent(Category): Exception occurred - " + e.getMessage());
            return null;
        }
    }

    public Double fetchPaymentSchemeDiscountPercent(PaymentMethod paymentMethod, Category category) {
        if (category == null) {
            return null;
        }
        String sql;
        HashMap hm = new HashMap();
        hm.put("p", paymentMethod);
        hm.put("cat", category);
        sql = "Select i.discountPercent from PaymentSchemeDiscount i"
                + "  where i.retired=false "
                + " and i.paymentScheme is null "
                + " and i.membershipScheme is null "
                + " and i.paymentMethod=:p"
                + " and i.category=:cat ";
        try {
            return getPriceMatrixFacade().findDoubleByJpql(sql, hm);
        } catch (Exception e) {
            return null;
        }
    }

    public Double fetchPaymentSchemeDiscountPercent(PaymentScheme paymentScheme, PaymentMethod paymentMethod, Item item) {
        if (item == null) {
            return null;
        }
        String jpql;
        HashMap params = new HashMap();
        params.put("p", paymentMethod);
        params.put("m", paymentScheme);
        params.put("i", item);
        jpql = "Select i.discountPercent from PaymentSchemeDiscount i"
                + "  where i.retired=false "
                + " and i.paymentScheme=:m "
                + " and i.paymentMethod=:p"
                + " and i.item=:i ";
        try {
            Double result = getPriceMatrixFacade().findDoubleByJpql(jpql, params);
            System.out.println("            >>> DEBUG fetchPaymentSchemeDiscountPercent(Item): Query result = " + result + " (null means no record found)");
            return result;
        } catch (Exception e) {
            System.out.println("            >>> DEBUG fetchPaymentSchemeDiscountPercent(Item): Exception occurred - " + e.getMessage());
            return null;
        }
    }

    public Double fetchPaymentSchemeDiscountPercent(PaymentMethod paymentMethod, Item item) {
        if (item == null) {
            return null;
        }
        String sql;
        HashMap hm = new HashMap();
        hm.put("p", paymentMethod);
        hm.put("i", item);
        sql = "Select i.discountPercent from PaymentSchemeDiscount i"
                + "  where i.retired=false "
                + " and i.paymentScheme is null "
                + " and i.membershipScheme is null "
                + " and i.paymentMethod=:p"
                + " and i.item=:i ";
        try {
            return getPriceMatrixFacade().findDoubleByJpql(sql, hm);
        } catch (Exception e) {
            return null;
        }
    }

    public Double fetchPaymentSchemeDiscountPercent(PaymentScheme paymentScheme, PaymentMethod paymentMethod, Department department) {
        if (department == null) {
            return null;
        }
        String sql;
        HashMap hm = new HashMap();
        hm.put("p", paymentMethod);
        hm.put("m", paymentScheme);
        hm.put("dep", department);
        sql = "Select i.discountPercent from PaymentSchemeDiscount i"
                + "  where i.retired=false "
                + " and i.paymentScheme=:m "
                + " and i.paymentMethod=:p"
                + " and i.department=:dep ";
        try {
            return getPriceMatrixFacade().findDoubleByJpql(sql, hm);
        } catch (Exception e) {
            return null;
        }
    }

    public Double fetchPaymentSchemeDiscountPercent(PaymentMethod paymentMethod, Department department) {
        if (department == null) {
            return null;
        }
        String sql;
        HashMap hm = new HashMap();
        hm.put("p", paymentMethod);
        hm.put("dep", department);
        sql = "Select i.discountPercent from PaymentSchemeDiscount i"
                + "  where i.retired=false "
                + " and i.paymentScheme is null "
                + " and i.membershipScheme is null "
                + " and i.paymentMethod=:p"
                + " and i.department=:dep ";
        try {
            return getPriceMatrixFacade().findDoubleByJpql(sql, hm);
        } catch (Exception e) {
            return null;
        }
    }

    public List<PriceMatrix> getInwardMemberShipDiscounts(PaymentMethod paymentMethod) {
        String sql = "select ipa from InwardMemberShipDiscount ipa "
                + " where ipa.retired=false"
                + " and ipa.paymentMethod=:pm"
                + " and ipa.membershipScheme is null"
                + " and ipa.institution is null"
                + " order by ipa.paymentMethod ";

        HashMap hm = new HashMap();
        hm.put("pm", paymentMethod);

        return getPriceMatrixFacade().findByJpql(sql, hm);
    }

    public List<PriceMatrix> getOpdMemberShipDiscountsDepartment(MembershipScheme membershipScheme) {
        String sql = "select ipa from OpdMemberShipDiscount ipa "
                + " where ipa.retired=false"
                + " and ipa.membershipScheme=:pm"
                + " and ipa.category is null"
                + " order by ipa.department.name ";

        HashMap hm = new HashMap();
        hm.put("pm", membershipScheme);

        return getPriceMatrixFacade().findByJpql(sql, hm);
    }

    public List<PriceMatrix> getOpdMemberShipDiscountsCategory(MembershipScheme membershipScheme) {
        String sql = "select ipa from OpdMemberShipDiscount ipa "
                + " where ipa.retired=false"
                + " and ipa.membershipScheme=:pm"
                + " and ipa.department is null"
                + " order by ipa.category.name ";

        HashMap hm = new HashMap();
        hm.put("pm", membershipScheme);

        return getPriceMatrixFacade().findByJpql(sql, hm);
    }

    public List<PriceMatrix> getInwardMemberShipDiscounts(Institution ins, PaymentMethod pay) {
        String sql = "select ipa from InwardMemberShipDiscount ipa "
                + " where ipa.retired=false"
                + " and ipa.paymentMethod=:pm"
                + " and ipa.institution=:ins"
                + " and ipa.membershipScheme is null";

        HashMap hm = new HashMap();
        hm.put("pm", pay);
        hm.put("ins", ins);

        return getPriceMatrixFacade().findByJpql(sql, hm);
    }

    public List<PriceMatrix> getInwardMemberShipDiscounts(MembershipScheme mem, PaymentMethod pay) {
        String sql = "select ipa from InwardMemberShipDiscount ipa "
                + " where ipa.retired=false"
                + " and ipa.paymentMethod=:pm"
                + " and ipa.membershipScheme=:mem"
                + " and ipa.institution is null";

        HashMap hm = new HashMap();
        hm.put("pm", pay);
        hm.put("mem", mem);

        return getPriceMatrixFacade().findByJpql(sql, hm);
    }

    public List<PriceMatrix> getInwardMemberShipDiscounts(Institution ins, MembershipScheme mem, PaymentMethod pay) {
        String sql = "select ipa from InwardMemberShipDiscount ipa "
                + " where ipa.retired=false"
                + " and ipa.paymentMethod=:pm"
                + " and ipa.membershipScheme=:mem"
                + " and ipa.institution=:ins";

        HashMap hm = new HashMap();
        hm.put("pm", pay);
        hm.put("mem", mem);
        hm.put("ins", ins);

        return getPriceMatrixFacade().findByJpql(sql, hm);
    }

    public InwardMemberShipDiscount getInwardMemberShipDiscount(MembershipScheme membershipScheme, Institution institution, PaymentMethod paymentMethod, InwardChargeType inwardChargeType, AdmissionType admissionType, WebUser webUser) {
        PriceMatrix object = getInwardMemberDisCount(paymentMethod, membershipScheme, institution, inwardChargeType, admissionType);

        if (object == null) {
            object = new InwardMemberShipDiscount();
            object.setCreatedAt(new Date());
            object.setCreater(webUser);
            object.setAdmissionType(admissionType);
            object.setInwardChargeType(inwardChargeType);
            object.setMembershipScheme(membershipScheme);
            object.setPaymentMethod(paymentMethod);
            object.setInstitution(institution);

            if (object.getId() == null) {
                getPriceMatrixFacade().create(object);
            }
        }

        return (InwardMemberShipDiscount) object;

    }

    public InwardMemberShipDiscount getInwardMemberShipDiscount(MembershipScheme membershipScheme, Institution institution, PaymentMethod paymentMethod, InwardChargeType inwardChargeType, AdmissionType admissionType, RoomCategory roomCategory, WebUser webUser) {
        PriceMatrix object = getInwardMemberDisCount(paymentMethod, membershipScheme, institution, inwardChargeType, admissionType, roomCategory);

        if (object == null) {
            object = new InwardMemberShipDiscount();
            object.setCreatedAt(new Date());
            object.setCreater(webUser);
            object.setRoomCategory(roomCategory);
            object.setAdmissionType(admissionType);
            object.setInwardChargeType(inwardChargeType);
            object.setMembershipScheme(membershipScheme);
            object.setPaymentMethod(paymentMethod);
            object.setInstitution(institution);

            if (object.getId() == null) {
                getPriceMatrixFacade().create(object);
            }
        }

        return (InwardMemberShipDiscount) object;

    }

    // -------------------------------------------------------------------------
    // Inward Discount Matrix lookup (used by inpatient service/investigation
    // billing and surgery service add flows)
    // -------------------------------------------------------------------------
    /**
     * Walk the InwardDiscountMatrix for a discount percent applicable to the
     * given bill context. Order: Item → Category → Parent Category →
     * Department. At each level the matching scheme is preferred; if not found,
     * a row with a null paymentScheme is accepted as a plain
     * per-BHT/admission-type rule.
     *
     * Returns 0.0 when no matching row exists — the caller can treat that as
     * "no discount" without any feature toggle.
     */
    public double getInwardDiscountPercent(PaymentMethod bhtType, PaymentScheme scheme,
            AdmissionType admissionType, Department department, Item item) {
        return getInwardDiscountPercent(bhtType, scheme, admissionType, department, item, null);
    }

    public double getInwardDiscountPercent(PaymentMethod bhtType, PaymentScheme scheme,
            AdmissionType admissionType, Department department, Item item, Institution creditCompany) {
        if (bhtType == null || admissionType == null) {
            return 0.0;
        }

        Category category = item != null ? item.getCategory() : null;

        if (creditCompany != null) {
            Double pct = fetchInwardDiscountPercentForItem(bhtType, scheme, admissionType, item, creditCompany);
            if (pct == null) {
                pct = fetchInwardDiscountPercentForCategory(bhtType, scheme, admissionType, department, category, creditCompany);
            }
            if (pct == null && category != null) {
                pct = fetchInwardDiscountPercentForCategory(bhtType, scheme, admissionType, department, category.getParentCategory(), creditCompany);
            }
            if (pct == null) {
                pct = fetchInwardDiscountPercentForDepartment(bhtType, scheme, admissionType, department, creditCompany);
            }
            if (pct == null) {
                pct = fetchInwardDiscountMatrixPercent(bhtType, scheme, admissionType, null, null, null, creditCompany);
                if (pct == null && scheme != null) {
                    pct = fetchInwardDiscountMatrixPercent(bhtType, null, admissionType, null, null, null, creditCompany);
                }
            }
            if (pct != null) {
                return pct;
            }
        }

        Double pct = fetchInwardDiscountPercentForItem(bhtType, scheme, admissionType, item);
        if (pct == null) {
            pct = fetchInwardDiscountPercentForCategory(bhtType, scheme, admissionType, department, category);
        }
        if (pct == null && category != null) {
            pct = fetchInwardDiscountPercentForCategory(bhtType, scheme, admissionType, department, category.getParentCategory());
        }
        if (pct == null) {
            pct = fetchInwardDiscountPercentForDepartment(bhtType, scheme, admissionType, department);
        }
        if (pct == null) {
            pct = fetchInwardDiscountMatrixPercent(bhtType, scheme, admissionType, null, null, null);
            if (pct == null && scheme != null) {
                pct = fetchInwardDiscountMatrixPercent(bhtType, null, admissionType, null, null, null);
            }
        }
        return pct != null ? pct : 0.0;
    }

    private Double fetchInwardDiscountPercentForItem(PaymentMethod bhtType, PaymentScheme scheme,
            AdmissionType admissionType, Item item) {
        if (item == null) {
            return null;
        }
        Double pct = fetchInwardDiscountMatrixPercent(bhtType, scheme, admissionType, null, null, item);
        if (pct == null && scheme != null) {
            pct = fetchInwardDiscountMatrixPercent(bhtType, null, admissionType, null, null, item);
        }
        return pct;
    }

    private Double fetchInwardDiscountPercentForItem(PaymentMethod bhtType, PaymentScheme scheme,
            AdmissionType admissionType, Item item, Institution creditCompany) {
        if (item == null) {
            return null;
        }
        Double pct = fetchInwardDiscountMatrixPercent(bhtType, scheme, admissionType, null, null, item, creditCompany);
        if (pct == null && scheme != null) {
            pct = fetchInwardDiscountMatrixPercent(bhtType, null, admissionType, null, null, item, creditCompany);
        }
        return pct;
    }

    private Double fetchInwardDiscountPercentForCategory(PaymentMethod bhtType, PaymentScheme scheme,
            AdmissionType admissionType, Department department, Category category) {
        if (category == null) {
            return null;
        }
        Double pct = fetchInwardDiscountMatrixPercent(bhtType, scheme, admissionType, department, category, null);
        if (pct == null && scheme != null) {
            pct = fetchInwardDiscountMatrixPercent(bhtType, null, admissionType, department, category, null);
        }
        return pct;
    }

    private Double fetchInwardDiscountPercentForCategory(PaymentMethod bhtType, PaymentScheme scheme,
            AdmissionType admissionType, Department department, Category category, Institution creditCompany) {
        if (category == null) {
            return null;
        }
        Double pct = fetchInwardDiscountMatrixPercent(bhtType, scheme, admissionType, department, category, null, creditCompany);
        if (pct == null && scheme != null) {
            pct = fetchInwardDiscountMatrixPercent(bhtType, null, admissionType, department, category, null, creditCompany);
        }
        return pct;
    }

    private Double fetchInwardDiscountPercentForDepartment(PaymentMethod bhtType, PaymentScheme scheme,
            AdmissionType admissionType, Department department) {
        if (department == null) {
            return null;
        }
        Double pct = fetchInwardDiscountMatrixPercent(bhtType, scheme, admissionType, department, null, null);
        if (pct == null && scheme != null) {
            pct = fetchInwardDiscountMatrixPercent(bhtType, null, admissionType, department, null, null);
        }
        return pct;
    }

    private Double fetchInwardDiscountPercentForDepartment(PaymentMethod bhtType, PaymentScheme scheme,
            AdmissionType admissionType, Department department, Institution creditCompany) {
        if (department == null) {
            return null;
        }
        Double pct = fetchInwardDiscountMatrixPercent(bhtType, scheme, admissionType, department, null, null, creditCompany);
        if (pct == null && scheme != null) {
            pct = fetchInwardDiscountMatrixPercent(bhtType, null, admissionType, department, null, null, creditCompany);
        }
        return pct;
    }

    /**
     * Single-row matrix fetch for service/pharmacy discounts (rows where
     * inwardChargeType IS NULL). Each argument except bhtType and admissionType
     * may be null; a null argument is translated to an IS NULL filter so the
     * row-matching semantics are exact.
     */
    private Double fetchInwardDiscountMatrixPercent(PaymentMethod bhtType, PaymentScheme scheme,
            AdmissionType admissionType, Department department, Category category, Item item) {
        return fetchInwardDiscountMatrixPercentCore(bhtType, scheme, admissionType, department, category, item, null, false, null, null);
    }

    private Double fetchInwardDiscountMatrixPercent(PaymentMethod bhtType, PaymentScheme scheme,
            AdmissionType admissionType, Department department, Category category, Item item, Institution creditCompany) {
        return fetchInwardDiscountMatrixPercentCore(bhtType, scheme, admissionType, department, category, item, null, false, creditCompany, null);
    }

    /**
     * Single-row matrix fetch for room-charge-type-specific discounts (rows
     * where inwardChargeType = chargeType). Filters explicitly on the given
     * chargeType; does NOT fall back to null-chargeType rows.
     */
    private Double fetchInwardDiscountMatrixPercentForChargeType(PaymentMethod bhtType, PaymentScheme scheme,
            AdmissionType admissionType, InwardChargeType chargeType, RoomCategory roomCategory) {
        return fetchInwardDiscountMatrixPercentCore(bhtType, scheme, admissionType, null, null, null, chargeType, true, null, roomCategory);
    }

    private Double fetchInwardDiscountMatrixPercentForChargeType(PaymentMethod bhtType, PaymentScheme scheme,
            AdmissionType admissionType, InwardChargeType chargeType, Institution creditCompany, RoomCategory roomCategory) {
        return fetchInwardDiscountMatrixPercentCore(bhtType, scheme, admissionType, null, null, null, chargeType, true, creditCompany, roomCategory);
    }

    /**
     * Core fetch shared by both variants. When chargeTypeSpecific is true the
     * query adds AND a.inwardChargeType = :chargeType; otherwise it adds AND
     * a.inwardChargeType IS NULL to keep service/pharmacy rows isolated from
     * room-charge-type rows.
     */
    /**
     * NOTE (2026-08-31, issue #23237): department now wildcard-matches like
     * paymentMethod/admissionType do in this same query, mirroring the fix
     * already applied to the native-SQL path (PriceMatrixNativeSqlService.
     * fetchDiscountPct) in #23220. This method has a live caller —
     * InwardBeanController.applyInwardDiscountToBillFee, used by inpatient
     * service/investigation billing — so the department-exact-match gap was
     * silently dropping investigation discounts whenever a matrix row was
     * saved without a department (meant as "any department") against an
     * investigation that has its own department set. See issue #23308.
     */
    private Double fetchInwardDiscountMatrixPercentCore(PaymentMethod bhtType, PaymentScheme scheme,
            AdmissionType admissionType, Department department, Category category, Item item,
            InwardChargeType chargeType, boolean chargeTypeSpecific, Institution creditCompany,
            RoomCategory roomCategory) {
        StringBuilder jpql = new StringBuilder(
                "select a.discountPercent from InwardDiscountMatrix a"
                + " where a.retired = false");
        HashMap<String, Object> params = new HashMap<>();

        // NULL in the matrix means "all BHT types" — match exact value or wildcard row
        if (bhtType != null) {
            jpql.append(" and (a.paymentMethod = :pm or a.paymentMethod is null)");
            params.put("pm", bhtType);
        } else {
            jpql.append(" and a.paymentMethod is null");
        }
        // NULL in the matrix means "all admission types" — match exact value or wildcard row
        if (admissionType != null) {
            jpql.append(" and (a.admissionType = :admTp or a.admissionType is null)");
            params.put("admTp", admissionType);
        } else {
            jpql.append(" and a.admissionType is null");
        }

        if (scheme != null) {
            jpql.append(" and a.paymentScheme = :sch");
            params.put("sch", scheme);
        } else {
            jpql.append(" and a.paymentScheme is null");
        }
        if (department != null) {
            jpql.append(" and (a.department = :dep or a.department is null)");
            params.put("dep", department);
        } else {
            jpql.append(" and a.department is null");
        }
        if (category != null) {
            jpql.append(" and a.category = :cat");
            params.put("cat", category);
        } else {
            jpql.append(" and a.category is null");
        }
        if (item != null) {
            jpql.append(" and a.item = :itm");
            params.put("itm", item);
        } else {
            jpql.append(" and a.item is null");
        }
        if (chargeTypeSpecific) {
            jpql.append(" and a.inwardChargeType = :chargeType");
            params.put("chargeType", chargeType);
        } else {
            jpql.append(" and a.inwardChargeType is null");
        }
        if (creditCompany != null) {
            jpql.append(" and a.creditCompany = :cc");
            params.put("cc", creditCompany);
        } else {
            jpql.append(" and a.creditCompany is null");
        }
        // Room category (issue #24011): a row for the room's category wins over
        // a blank (all rooms) row; with no room category only blank rows match.
        jpql.append(roomCategoryPredicate(roomCategory));
        if (roomCategory != null) {
            params.put("rc", roomCategory);
        }
        // Prefer specific rows over wildcards: non-null fields rank higher
        jpql.append(" order by"
                + " case when a.roomCategory is null then 1 else 0 end asc,"
                + " case when a.paymentMethod is null then 1 else 0 end asc,"
                + " case when a.admissionType is null then 1 else 0 end asc,"
                + " case when a.department is null then 1 else 0 end asc,"
                + " case when a.category is null then 1 else 0 end asc,"
                + " case when a.item is null then 1 else 0 end asc");
        try {
            List<Object> rs = getPriceMatrixFacade().findObjects(jpql.toString(), params);
            if (rs == null || rs.isEmpty()) {
                return null;
            }
            Object v = rs.get(0);
            if (v == null) {
                return null;
            }
            if (v instanceof Number) {
                return ((Number) v).doubleValue();
            }
            return null;
        } catch (Exception e) {
            return null;
        }
    }

    /**
     * Look up the discount percent for a specific room charge type (e.g.
     * RoomCharges, LinenCharges, MOCharges). Searches InwardDiscountMatrix rows
     * whose inwardChargeType matches the given chargeType. Falls back to a
     * global service/pharmacy wildcard (null inwardChargeType) if no
     * charge-type-specific row exists.
     *
     * Returns 0.0 when no matching row is found.
     */
    public double getInwardDiscountPercentForChargeType(PaymentMethod bhtType, PaymentScheme scheme,
            AdmissionType admissionType, InwardChargeType chargeType) {
        return getInwardDiscountPercentForChargeType(bhtType, scheme, admissionType, chargeType, null);
    }

    public double getInwardDiscountPercentForChargeType(PaymentMethod bhtType, PaymentScheme scheme,
            AdmissionType admissionType, InwardChargeType chargeType, Institution creditCompany) {
        return getInwardDiscountPercentForChargeType(bhtType, scheme, admissionType, chargeType, creditCompany, null);
    }

    /**
     * Room-charge-type discount for a room of the given category (issue
     * #24011). A row for that room category wins over a row with no room
     * category (all rooms); pass null when the room category is unknown.
     */
    public double getInwardDiscountPercentForChargeType(PaymentMethod bhtType, PaymentScheme scheme,
            AdmissionType admissionType, InwardChargeType chargeType, Institution creditCompany,
            RoomCategory roomCategory) {
        if (bhtType == null || admissionType == null || chargeType == null) {
            return 0.0;
        }
        if (creditCompany != null) {
            Double pct = fetchInwardDiscountMatrixPercentForChargeType(bhtType, scheme, admissionType, chargeType, creditCompany, roomCategory);
            if (pct == null && scheme != null) {
                pct = fetchInwardDiscountMatrixPercentForChargeType(bhtType, null, admissionType, chargeType, creditCompany, roomCategory);
            }
            if (pct != null) {
                return pct;
            }
        }
        Double pct = fetchInwardDiscountMatrixPercentForChargeType(bhtType, scheme, admissionType, chargeType, roomCategory);
        if (pct == null && scheme != null) {
            pct = fetchInwardDiscountMatrixPercentForChargeType(bhtType, null, admissionType, chargeType, roomCategory);
        }
        return pct != null ? pct : 0.0;
    }

    // Add business logic below. (Right-click in editor and choose
    // "Insert Code > Add Business Method")
    public PriceMatrixFacade getPriceMatrixFacade() {
        return priceMatrixFacade;
    }

    public void setPriceMatrixFacade(PriceMatrixFacade priceMatrixFacade) {
        this.priceMatrixFacade = priceMatrixFacade;
    }

    /**
     * Creates a new instance of PriceMatrixController
     */
    public PriceMatrixController() {
    }

}
