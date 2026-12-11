package com.divudi.ejb;

import com.divudi.bean.common.ConfigOptionApplicationController;
import com.divudi.bean.common.SessionController;
import com.divudi.core.data.BillClassType;
import com.divudi.core.data.BillNumberSuffix;
import com.divudi.core.data.BillType;
import com.divudi.core.data.BillTypeAtomic;
import com.divudi.core.data.DepartmentType;
import com.divudi.core.data.PaymentMethod;
import com.divudi.core.data.RequestType;
import com.divudi.core.data.TokenType;
import com.divudi.core.entity.Bill;
import com.divudi.core.entity.BillNumber;
import com.divudi.core.entity.inward.AdmissionNumber;
import com.divudi.core.entity.inward.AdmissionType;
import com.divudi.core.facade.AdmissionFacade;
import com.divudi.core.facade.AdmissionNumberFacade;
import com.divudi.core.entity.BilledBill;
import com.divudi.core.entity.CancelledBill;
import com.divudi.core.entity.Category;
import com.divudi.core.entity.Department;
import com.divudi.core.entity.Institution;
import com.divudi.core.entity.Item;
import com.divudi.core.entity.PaymentScheme;
import com.divudi.core.entity.PreBill;
import com.divudi.core.entity.RefundBill;
import com.divudi.core.entity.Staff;
import com.divudi.core.facade.BillFacade;
import com.divudi.core.facade.BillNumberFacade;
import com.divudi.core.facade.DepartmentFacade;
import com.divudi.core.facade.InstitutionFacade;
import com.divudi.core.facade.ItemFacade;
import com.divudi.core.facade.PatientFacade;
import com.divudi.core.facade.UserPreferenceFacade;
import com.divudi.core.entity.UserPreference;
import java.text.DecimalFormat;
import java.time.Month;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Calendar;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.concurrent.locks.ReentrantLock;
import java.util.logging.Level;
import java.util.logging.Logger;
import javax.persistence.TemporalType;
import java.util.stream.Collectors;
import javax.ejb.EJB;
import javax.ejb.Singleton;
import javax.ejb.TransactionAttribute;
import javax.ejb.TransactionAttributeType;
import javax.persistence.TemporalType;
import java.util.concurrent.ConcurrentHashMap;
import javax.inject.Inject;
import java.util.regex.Pattern;

/**
 *
 * @author Dr. M H B Ariyaratne <buddhika.ari at gmail.com>
 *
 */
@Singleton
public class BillNumberGenerator {

    @EJB
    private DepartmentFacade depFacade;
    @EJB
    private InstitutionFacade insFacade;
    @EJB
    private BillFacade billFacade;
    @EJB
    PatientFacade patientFacade;
    @EJB
    ItemFacade itemFacade;
    @EJB
    BillNumberFacade billNumberFacade;
    @EJB
    AdmissionNumberFacade admissionNumberFacade;
    @EJB
    AdmissionFacade admissionFacade;
    @EJB
    UserPreferenceFacade userPreferenceFacade;

    @Inject
    ConfigOptionApplicationController configOptionApplicationController;

    private final ConcurrentHashMap<String, ReentrantLock> lockMap = new ConcurrentHashMap<>();

    private String getLockKey(Institution institution, Department toDepartment, BillType billType) {
        return institution.getId() + "-" + toDepartment.getId() + "-" + billType.name();
    }

    private String getLockKey(Institution institution, Department toDepartment, BillTypeAtomic billType, PaymentMethod paymentMethod) {
        return institution.getId() + "-" + toDepartment.getId() + "-" + billType.name() + "-" + paymentMethod.getLabel();
    }

    private String getLockKey(Institution institution, Department toDepartment, BillTypeAtomic billType) {
        String institutionId = institution != null ? institution.getId().toString() : "null";
        String departmentId = toDepartment != null ? toDepartment.getId().toString() : "null";
        String billTypeLabel = billType != null ? billType.getLabel() : "null";
        return institutionId + "-" + departmentId + "-" + billTypeLabel;
    }

    private String getLockKey(Institution institution, Department toDepartment, List<BillTypeAtomic> billTypes) {
        String institutionId = institution != null ? institution.getId().toString() : "null";
        String departmentId = toDepartment != null ? toDepartment.getId().toString() : "null";
        String billTypeKey = "null";
        if (billTypes != null && !billTypes.isEmpty()) {
            // Sort to ensure consistent ordering
            billTypeKey = billTypes.stream()
                    .sorted()
                    .map(bt -> bt != null ? bt.name() : "null")
                    .collect(Collectors.joining(","));
        }
        return institutionId + "-" + departmentId + "-" + billTypeKey;
    }
    
    private String getLockKey(Department toDepartment, List<BillTypeAtomic> billTypes) {
        String departmentId = toDepartment != null ? toDepartment.getId().toString() : "null";
        String billTypeKey = "null";
        if (billTypes != null && !billTypes.isEmpty()) {
            // Sort to ensure consistent ordering
            billTypeKey = billTypes.stream()
                    .sorted()
                    .map(bt -> bt != null ? bt.name() : "null")
                    .collect(Collectors.joining(","));
        }
        return departmentId + "-" + billTypeKey;
    }

    private String getLockKey(Institution institution, Department department, RequestType requestType) {
        String institutionId = institution != null ? institution.getId().toString() : "null";
        String departmentId = department != null ? department.getId().toString() : "null";
        String typeLabel = requestType != null ? requestType.getCode() : "null";
        return institutionId + "-" + departmentId + "-" + typeLabel;
    }

    private String getLockKey(Institution institution, Department fromDepartment, Department toDepartment, BillTypeAtomic billType) {
        String institutionId = institution != null ? institution.getId().toString() : "null";
        String fromDepartmentId = fromDepartment != null ? fromDepartment.getId().toString() : "null";
        String departmentId = toDepartment != null ? toDepartment.getId().toString() : "null";
        String billTypeLabel = billType != null ? billType.getLabel() : "null";
        return institutionId + "-" + fromDepartmentId + "-" + departmentId + "-" + billTypeLabel;
    }

    private String getLockKey(Institution institution) {
        return institution.getId() + "-" + "null" + "-" + "null";
    }

    private String getLockKey(Institution institution, BillTypeAtomic billType) {
        String institutionId = institution != null ? institution.getId().toString() : "null";
        String billTypeLabel = billType != null ? billType.name() : "null";
        return institutionId + "-" + billTypeLabel;
    }

    private String getLockKey(Institution institution, BillTypeAtomic billType, AdmissionType admissionType) {
        String institutionId = institution != null ? institution.getId().toString() : "null";
        String billTypeLabel = billType != null ? billType.name() : "null";
        String admissionTypeId = admissionType != null ? admissionType.getId().toString() : "null";
        return institutionId + "-" + billTypeLabel + "-" + admissionTypeId;
    }

    private String getLockKey(Department department, BillTypeAtomic billType, AdmissionType admissionType) {
        String departmentId = department != null ? department.getId().toString() : "null";
        String billTypeLabel = billType != null ? billType.name() : "null";
        String admissionTypeId = admissionType != null ? admissionType.getId().toString() : "null";
        return departmentId + "-" + billTypeLabel + "-" + admissionTypeId;
    }

    private static final int MAX_SERIAL_DIGITS = 12;

    private String formatSerialNumber(Long serialNumber) {
        Integer digits = configOptionApplicationController.getIntegerValueByKey("Bill Number Serial Digit Count", 6);
        if (digits == null || digits < 1) {
            digits = 6;
        }
        digits = Math.min(digits, MAX_SERIAL_DIGITS);
        return String.format("%0" + digits + "d", serialNumber);
    }

    private String getBillNumberDelimiter() {
        String delimiter = configOptionApplicationController.getShortTextValueByKey("Bill Number Delimiter", "/");
        if (delimiter == null) {
            return "/";
        }
        delimiter = delimiter.trim();
        if (delimiter.isEmpty()) {
            return "/";
        }
        return delimiter;
    }

    private String[] splitByBillNumberDelimiter(String value) {
        if (value == null) {
            return new String[0];
        }
        String delimiter = getBillNumberDelimiter();
        String[] parts = value.split(Pattern.quote(delimiter));
        if (parts.length <= 1 && !"/".equals(delimiter)) {
            parts = value.split(Pattern.quote("/"));
        }
        return parts;
    }

    public BillNumber fetchLastBillNumberForYear(Institution institution, Department toDepartment, BillType billType, BillClassType billClassType) {
        String lockKey = getLockKey(institution, toDepartment, billType);
        ReentrantLock lock = lockMap.computeIfAbsent(lockKey, k -> new ReentrantLock());

        lock.lock();
        try {
            return fetchLastBillNumberSynchronized(institution, toDepartment, billType, billClassType);
        } finally {
            lock.unlock();
            // Optionally keep the lock in the map or use an appropriate strategy to remove it if necessary
        }
    }

    public BillNumber fetchLastBillNumberForYear(Institution institution, Department fromDepartment, Department toDepartment, BillTypeAtomic billType) {
        String lockKey = getLockKey(institution, fromDepartment, toDepartment, billType);
        ReentrantLock lock = lockMap.computeIfAbsent(lockKey, k -> new ReentrantLock());

        lock.lock();
        try {
            return fetchLastBillNumberSynchronized(institution, fromDepartment, toDepartment, billType);
        } finally {
            lock.unlock();
            // Optionally keep the lock in the map or use an appropriate strategy to remove it if necessary
        }
    }

    public BillNumber fetchLastBillNumberForYear(Institution institution, Department toDepartment, BillType billType, BillClassType billClassType, PaymentMethod paymentMethod) {
        String lockKey = getLockKey(institution, toDepartment, billType);
        ReentrantLock lock = lockMap.computeIfAbsent(lockKey, k -> new ReentrantLock());

        lock.lock();
        try {

//            BillNumber fetchLastBillNumberSynchronized(Institution institution, Department toDepartment, BillTypeAtomic billType, PaymentMethod paymentMethod) {
            return fetchLastBillNumberSynchronized(institution, toDepartment, billType, billClassType);
        } finally {
            lock.unlock();
            // Optionally keep the lock in the map or use an appropriate strategy to remove it if necessary
        }
    }

    public BillNumber fetchLastBillNumberForYear(Institution institution, Department toDepartment, BillTypeAtomic billType) {
        String lockKey = getLockKey(institution, toDepartment, billType);
        ReentrantLock lock = lockMap.computeIfAbsent(lockKey, k -> new ReentrantLock());

        lock.lock();
        try {
            return fetchLastBillNumberSynchronized(institution, toDepartment, billType);
        } finally {
            lock.unlock();
            // Optionally keep the lock in the map or use an appropriate strategy to remove it if necessary
        }
    }

    public BillNumber fetchLastBillNumberForYear(Institution institution, Department toDepartment, List<BillTypeAtomic> billTypes) {
        String lockKey = getLockKey(institution, toDepartment, billTypes);
        ReentrantLock lock = lockMap.computeIfAbsent(lockKey, k -> new ReentrantLock());

        lock.lock();
        try {
            return fetchLastBillNumberSynchronized(institution, toDepartment, billTypes);
        } finally {
            lock.unlock();
        }
    }

    public BillNumber fetchLastBillNumberForYear(Institution institution, Department toDepartment, BillTypeAtomic billType, PaymentMethod paymentMethod) {
        String lockKey = getLockKey(institution, toDepartment, billType, paymentMethod);
        ReentrantLock lock = lockMap.computeIfAbsent(lockKey, k -> new ReentrantLock());

        lock.lock();
        try {
            return fetchLastBillNumberSynchronized(institution, toDepartment, billType, paymentMethod);
        } finally {
            lock.unlock();
            // Optionally keep the lock in the map or use an appropriate strategy to remove it if necessary
        }
    }
    
    public BillNumber fetchLastRequestNumberForYear(Institution institution, Department department, RequestType requestType) {
        String lockKey = getLockKey(institution, department, requestType);
        
        ReentrantLock lock = lockMap.computeIfAbsent(lockKey, k -> new ReentrantLock());
        lock.lock();
        
        try {
            return fetchLastRequestNumberSynchronized(institution, department, requestType);
        } finally {
            lock.unlock();
            // Optionally keep the lock in the map or use an appropriate strategy to remove it if necessary
        }
    }

    public BillNumber fetchLastBillNumberForYear(Institution institution) {
        String lockKey = getLockKey(institution);
        ReentrantLock lock = lockMap.computeIfAbsent(lockKey, k -> new ReentrantLock());
        lock.lock();
        try {
            return fetchLastBillNumberSynchronized(institution);
        } finally {
            lock.unlock();
            // Optionally keep the lock in the map or use an appropriate strategy to remove it if necessary
        }
    }

    private BillNumber fetchLastBillNumberSynchronized(Institution institution) {
        int currentYear = Calendar.getInstance().get(Calendar.YEAR);

        String sql = "SELECT b FROM "
                + " BillNumber b "
                + " where b.retired=false "
                + " and b.billType is null  "
                + " and b.billClassType is null "
                + " and b.institution=:ins "
                + " AND b.toDepartment is null "
                + " AND b.billYear=:yr";

        HashMap<String, Object> hm = new HashMap<>();
        hm.put("ins", institution);
        hm.put("yr", currentYear);
        BillNumber billNumber = billNumberFacade.findFreshByJpql(sql, hm);

        if (billNumber == null) {
            billNumber = new BillNumber();
            billNumber.setBillType(null);
            billNumber.setBillClassType(null);
            billNumber.setInstitution(institution);
            billNumber.setToDepartment(null);
            billNumber.setBillYear(currentYear);  // Set the current year

            sql = "SELECT count(b) FROM Bill b "
                    + " where b.retired=false "
                    + " and b.institution=:ins "
                    + " AND b.billDate BETWEEN :startOfYear AND :endOfYear";

            Calendar startOfYear = Calendar.getInstance();
            startOfYear.set(Calendar.DAY_OF_YEAR, 1);
            Calendar endOfYear = Calendar.getInstance();
            endOfYear.set(Calendar.MONTH, 11);  // December
            endOfYear.set(Calendar.DAY_OF_MONTH, 31);

            hm = new HashMap<>();
            hm.put("ins", institution);
            hm.put("startOfYear", startOfYear.getTime());
            hm.put("endOfYear", endOfYear.getTime());

            Long dd = getBillFacade().findAggregateLong(sql, hm, TemporalType.DATE);
            if (dd == null) {
                dd = 0L;
            }
            billNumber.setLastBillNumber(dd);
            billNumberFacade.createAndFlush(billNumber);
        } else {
            Long newBillNumberLong = billNumber.getLastBillNumber();
            if (newBillNumberLong == null) {
                newBillNumberLong = 0L;
            }
            billNumber.setLastBillNumber(newBillNumberLong);
            billNumberFacade.editAndFlush(billNumber);
        }

        return billNumber;
    }

    private BillNumber fetchLastBillNumberSynchronized(Institution institution, Department toDepartment, BillType billType, BillClassType billClassType) {
        int currentYear = Calendar.getInstance().get(Calendar.YEAR);

        String sql = "SELECT b FROM "
                + " BillNumber b "
                + " where b.retired=false "
                + " and b.billType=:bTp "
                + " and b.billClassType=:bcl"
                + " and b.institution=:ins "
                + " AND b.toDepartment=:tDep"
                + " AND b.billYear=:yr";

        HashMap<String, Object> hm = new HashMap<>();
        hm.put("bTp", billType);
        hm.put("bcl", billClassType);
        hm.put("ins", institution);
        hm.put("tDep", toDepartment);
        hm.put("yr", currentYear);

        BillNumber billNumber = billNumberFacade.findFreshByJpql(sql, hm);

        if (billNumber == null) {
            billNumber = new BillNumber();
            billNumber.setBillType(billType);
            billNumber.setBillClassType(billClassType);
            billNumber.setInstitution(institution);
            billNumber.setToDepartment(toDepartment);
            billNumber.setBillYear(currentYear);  // Set the current year

            sql = "SELECT count(b) FROM Bill b "
                    + " where b.billType=:bTp "
                    + " and b.retired=false"
                    + " and type(b)=:class"
                    + " and b.institution=:ins "
                    + " and b.toDepartment=:tDep"
                    + " AND b.billDate BETWEEN :startOfYear AND :endOfYear";

            Calendar startOfYear = Calendar.getInstance();
            startOfYear.set(Calendar.DAY_OF_YEAR, 1);
            Calendar endOfYear = Calendar.getInstance();
            endOfYear.set(Calendar.MONTH, 11);  // December
            endOfYear.set(Calendar.DAY_OF_MONTH, 31);

            hm = new HashMap<>();
            hm.put("bTp", billType);
            hm.put("ins", institution);
            hm.put("tDep", toDepartment);
            hm.put("startOfYear", startOfYear.getTime());
            hm.put("endOfYear", endOfYear.getTime());

            switch (billClassType) {
                case BilledBill:
                    hm.put("class", BilledBill.class);
                    break;
                case CancelledBill:
                    hm.put("class", CancelledBill.class);
                    break;
                case RefundBill:
                    hm.put("class", RefundBill.class);
                    break;
                case PreBill:
                    hm.put("class", PreBill.class);
                    break;
            }

            Long dd = getBillFacade().findAggregateLong(sql, hm, TemporalType.DATE);
            if (dd == null) {
                dd = 0L;
            }
            billNumber.setLastBillNumber(dd);
            billNumberFacade.createAndFlush(billNumber);
        } else {
            Long newBillNumberLong = billNumber.getLastBillNumber();
            if (newBillNumberLong == null) {
                newBillNumberLong = 0L;
            }
            billNumber.setLastBillNumber(newBillNumberLong);
            billNumberFacade.editAndFlush(billNumber);
        }

        return billNumber;
    }

    private BillNumber fetchLastBillNumberSynchronized(Institution institution, Department toDepartment, BillTypeAtomic billTypeAtomic, PaymentMethod paymentMethod) {
        int currentYear = Calendar.getInstance().get(Calendar.YEAR);

        String sql = "SELECT b FROM "
                + " BillNumber b "
                + " where b.retired=false "
                + " and b.billTypeAtomic=:bTp "
                + " and b.institution=:ins "
                + " and b.paymentMethod=:paymentMethod "
                + " AND b.toDepartment=:tDep"
                + " AND b.billYear=:yr";

        HashMap<String, Object> hm = new HashMap<>();
        hm.put("bTp", billTypeAtomic);
        hm.put("ins", institution);
        hm.put("tDep", toDepartment);
        hm.put("yr", currentYear);
        hm.put("paymentMethod", paymentMethod);

        BillNumber billNumber = billNumberFacade.findFreshByJpql(sql, hm);

        if (billNumber == null) {
            billNumber = new BillNumber();
            billNumber.setBillTypeAtomic(billTypeAtomic);
            billNumber.setInstitution(institution);
            billNumber.setToDepartment(toDepartment);
            billNumber.setPaymentMethod(paymentMethod);
            billNumber.setBillYear(currentYear);  // Set the current year

            sql = "SELECT count(b) FROM Bill b "
                    + " where b.billType=:bTp "
                    + " and b.retired=false"
                    + " and b.institution=:ins "
                    + " and b.paymentMethod=:paymentMethod "
                    + " and b.toDepartment=:tDep"
                    + " AND b.billDate BETWEEN :startOfYear AND :endOfYear";

            Calendar startOfYear = Calendar.getInstance();
            startOfYear.set(Calendar.DAY_OF_YEAR, 1);
            Calendar endOfYear = Calendar.getInstance();
            endOfYear.set(Calendar.MONTH, 11);  // December
            endOfYear.set(Calendar.DAY_OF_MONTH, 31);

            hm = new HashMap<>();
            hm.put("bTp", billTypeAtomic);
            hm.put("ins", institution);
            hm.put("tDep", toDepartment);
            hm.put("startOfYear", startOfYear.getTime());
            hm.put("endOfYear", endOfYear.getTime());
            hm.put("paymentMethod", paymentMethod);

            Long dd = getBillFacade().findAggregateLong(sql, hm, TemporalType.DATE);
            if (dd == null) {
                dd = 0L;
            }
            billNumber.setLastBillNumber(dd);
            billNumberFacade.createAndFlush(billNumber);
        } else {
            Long newBillNumberLong = billNumber.getLastBillNumber();
            if (newBillNumberLong == null) {
                newBillNumberLong = 0L;
            }
            billNumber.setLastBillNumber(newBillNumberLong);
            billNumberFacade.editAndFlush(billNumber);
        }

        return billNumber;
    }

    private BillNumber fetchLastBillNumberSynchronized(Institution institution, Department toDepartment, BillTypeAtomic billType) {
        int currentYear = Calendar.getInstance().get(Calendar.YEAR);

        String sql = "SELECT b FROM "
                + " BillNumber b "
                + " where b.retired=false "
                + " and b.billTypeAtomic=:bTp "
                + " and b.institution=:ins "
                + " AND b.toDepartment=:tDep"
                + " AND b.billYear=:yr";

        HashMap<String, Object> hm = new HashMap<>();
        hm.put("bTp", billType);
        hm.put("ins", institution);
        hm.put("tDep", toDepartment);
        hm.put("yr", currentYear);

        BillNumber billNumber = billNumberFacade.findFreshByJpql(sql, hm);

        if (billNumber == null) {
            billNumber = new BillNumber();
            billNumber.setBillTypeAtomic(billType);
            billNumber.setInstitution(institution);
            billNumber.setToDepartment(toDepartment);
            billNumber.setBillYear(currentYear);  // Set the current year

            sql = "SELECT count(b) FROM Bill b "
                    + " where b.billTypeAtomic=:bTp "
                    + " and b.retired=false"
                    + " and b.institution=:ins "
                    + " and b.toDepartment=:tDep"
                    + " AND b.billDate BETWEEN :startOfYear AND :endOfYear";

            Calendar startOfYear = Calendar.getInstance();
            startOfYear.set(Calendar.DAY_OF_YEAR, 1);
            Calendar endOfYear = Calendar.getInstance();
            endOfYear.set(Calendar.MONTH, 11);  // December
            endOfYear.set(Calendar.DAY_OF_MONTH, 31);

            hm = new HashMap<>();
            hm.put("bTp", billType);
            hm.put("ins", institution);
            hm.put("tDep", toDepartment);
            hm.put("startOfYear", startOfYear.getTime());
            hm.put("endOfYear", endOfYear.getTime());

            Long dd = getBillFacade().findAggregateLong(sql, hm, TemporalType.DATE);
            if (dd == null) {
                dd = 0L;
            }
            billNumber.setLastBillNumber(dd);
            billNumberFacade.createAndFlush(billNumber);
        } else {
            Long newBillNumberLong = billNumber.getLastBillNumber();
            if (newBillNumberLong == null) {
                newBillNumberLong = 0L;
            }
            billNumber.setLastBillNumber(newBillNumberLong);
            billNumberFacade.editAndFlush(billNumber);
        }

        return billNumber;
    }

    private BillNumber fetchLastBillNumberSynchronizedInstitutionYearlyOnly(Institution institution, BillTypeAtomic billTypeAtomic) {
        int currentYear = Calendar.getInstance().get(Calendar.YEAR);

        String sql = "SELECT b FROM "
                + " BillNumber b "
                + " where b.retired=false "
                + " and b.billTypeAtomic=:bTp "
                + " and b.institution=:ins "
                + " AND b.billYear=:yr";

        HashMap<String, Object> hm = new HashMap<>();
        hm.put("bTp", billTypeAtomic);
        hm.put("ins", institution);
        hm.put("yr", currentYear);

        BillNumber billNumber = billNumberFacade.findFreshByJpql(sql, hm);

        if (billNumber == null) {
            billNumber = new BillNumber();
            billNumber.setBillTypeAtomic(billTypeAtomic);
            billNumber.setInstitution(institution);
            billNumber.setBillYear(currentYear);

            sql = "SELECT count(b) FROM Bill b "
                    + " where b.billTypeAtomic=:bTp "
                    + " and b.retired=false"
                    + " and b.institution=:ins "
                    + " AND b.billDate BETWEEN :startOfYear AND :endOfYear";

            Calendar startOfYear = Calendar.getInstance();
            startOfYear.set(Calendar.DAY_OF_YEAR, 1);
            Calendar endOfYear = Calendar.getInstance();
            endOfYear.set(Calendar.MONTH, 11);
            endOfYear.set(Calendar.DAY_OF_MONTH, 31);

            hm = new HashMap<>();
            hm.put("bTp", billTypeAtomic);
            hm.put("ins", institution);
            hm.put("startOfYear", startOfYear.getTime());
            hm.put("endOfYear", endOfYear.getTime());

            Long dd = billFacade.findAggregateLong(sql, hm, TemporalType.DATE);
            if (dd == null) {
                dd = 0L;
            }
            billNumber.setLastBillNumber(dd);
            billNumberFacade.createAndFlush(billNumber);
        } else {
            Long newBillNumberLong = billNumber.getLastBillNumber();
            if (newBillNumberLong == null) {
                newBillNumberLong = 0L;
            }
            billNumber.setLastBillNumber(newBillNumberLong);
            billNumberFacade.editAndFlush(billNumber);
        }

        return billNumber;
    }

    /**
     * Yearly counter for one institution and bill type, kept per
     * {@link AdmissionType}. A null {@code admissionType} selects the counter
     * shared by every admission type of that bill type (issue #23986).
     */
    private BillNumber fetchLastBillNumberSynchronizedInstitutionYearlyOnly(Institution institution, BillTypeAtomic billTypeAtomic, AdmissionType admissionType) {
        int currentYear = Calendar.getInstance().get(Calendar.YEAR);

        String sql = "SELECT b FROM "
                + " BillNumber b "
                + " where b.retired=false "
                + " and b.billTypeAtomic=:bTp "
                + " and b.institution=:ins "
                + institutionAdmissionTypeCounterFilter(admissionType)
                + " AND b.billYear=:yr";

        HashMap<String, Object> hm = new HashMap<>();
        hm.put("bTp", billTypeAtomic);
        hm.put("ins", institution);
        if (admissionType != null) {
            hm.put("admType", admissionType);
        }
        hm.put("yr", currentYear);

        BillNumber billNumber = billNumberFacade.findFreshByJpql(sql, hm);

        if (billNumber == null) {
            billNumber = new BillNumber();
            billNumber.setBillTypeAtomic(billTypeAtomic);
            billNumber.setInstitution(institution);
            billNumber.setAdmissionType(admissionType);
            billNumber.setBillYear(currentYear);

            sql = "SELECT count(b) FROM Bill b "
                    + " where b.billTypeAtomic=:bTp "
                    + " and b.retired=false"
                    + " and b.institution=:ins "
                    + (admissionType != null ? " and b.patientEncounter.admissionType=:admType " : "")
                    + " AND b.billDate BETWEEN :startOfYear AND :endOfYear";

            Calendar startOfYear = Calendar.getInstance();
            startOfYear.set(Calendar.DAY_OF_YEAR, 1);
            Calendar endOfYear = Calendar.getInstance();
            endOfYear.set(Calendar.MONTH, 11);
            endOfYear.set(Calendar.DAY_OF_MONTH, 31);

            hm = new HashMap<>();
            hm.put("bTp", billTypeAtomic);
            hm.put("ins", institution);
            if (admissionType != null) {
                hm.put("admType", admissionType);
            }
            hm.put("startOfYear", startOfYear.getTime());
            hm.put("endOfYear", endOfYear.getTime());

            Long dd = billFacade.findAggregateLong(sql, hm, TemporalType.DATE);
            if (dd == null) {
                dd = 0L;
            }
            billNumber.setLastBillNumber(dd);
            billNumberFacade.createAndFlush(billNumber);
        } else {
            Long newBillNumberLong = billNumber.getLastBillNumber();
            if (newBillNumberLong == null) {
                newBillNumberLong = 0L;
            }
            billNumber.setLastBillNumber(newBillNumberLong);
            billNumberFacade.editAndFlush(billNumber);
        }

        return billNumber;
    }

    /**
     * Yearly counter for one department and bill type, kept per
     * {@link AdmissionType}. A null {@code admissionType} selects the counter
     * shared by every admission type of that bill type (issue #23986).
     */
    private BillNumber fetchLastBillNumberSynchronized(Department department, BillTypeAtomic billTypeAtomic, AdmissionType admissionType) {
        int currentYear = Calendar.getInstance().get(Calendar.YEAR);

        String sql = "SELECT b FROM "
                + " BillNumber b "
                + " where b.retired=false "
                + " and b.billTypeAtomic=:bTp "
                + " and b.department=:dep "
                + departmentAdmissionTypeCounterFilter(admissionType)
                + " AND b.billYear=:yr";

        HashMap<String, Object> hm = new HashMap<>();
        hm.put("bTp", billTypeAtomic);
        hm.put("dep", department);
        if (admissionType != null) {
            hm.put("admType", admissionType);
        }
        hm.put("yr", currentYear);

        BillNumber billNumber = billNumberFacade.findFreshByJpql(sql, hm);

        if (billNumber == null) {
            billNumber = new BillNumber();
            billNumber.setBillTypeAtomic(billTypeAtomic);
            billNumber.setDepartment(department);
            billNumber.setAdmissionType(admissionType);
            billNumber.setBillYear(currentYear);

            sql = "SELECT count(b) FROM Bill b "
                    + " where b.billTypeAtomic=:bTp "
                    + " and b.retired=false"
                    + " and b.department=:dep "
                    + (admissionType != null ? " and b.patientEncounter.admissionType=:admType " : "")
                    + " AND b.billDate BETWEEN :startOfYear AND :endOfYear";

            Calendar startOfYear = Calendar.getInstance();
            startOfYear.set(Calendar.DAY_OF_YEAR, 1);
            Calendar endOfYear = Calendar.getInstance();
            endOfYear.set(Calendar.MONTH, 11);
            endOfYear.set(Calendar.DAY_OF_MONTH, 31);

            hm = new HashMap<>();
            hm.put("bTp", billTypeAtomic);
            hm.put("dep", department);
            if (admissionType != null) {
                hm.put("admType", admissionType);
            }
            hm.put("startOfYear", startOfYear.getTime());
            hm.put("endOfYear", endOfYear.getTime());

            Long dd = billFacade.findAggregateLong(sql, hm, TemporalType.DATE);
            if (dd == null) {
                dd = 0L;
            }
            billNumber.setLastBillNumber(dd);
            billNumberFacade.createAndFlush(billNumber);
        } else {
            Long newBillNumberLong = billNumber.getLastBillNumber();
            if (newBillNumberLong == null) {
                newBillNumberLong = 0L;
            }
            billNumber.setLastBillNumber(newBillNumberLong);
            billNumberFacade.editAndFlush(billNumber);
        }

        return billNumber;
    }

    // Fetches, increments, and flushes the counter inside the caller's lock, so
    // concurrent callers cannot read the same lastBillNumber before it is persisted.
    private Long incrementAndFlushInstitutionYearlyOnly(Institution institution, BillTypeAtomic billType) {
        BillNumber billNumber = fetchLastBillNumberSynchronizedInstitutionYearlyOnly(institution, billType);
        Long next = billNumber.getLastBillNumber() + 1;
        billNumber.setLastBillNumber(next);
        billNumberFacade.editAndFlush(billNumber);
        return next;
    }

    private Long incrementAndFlushInstitutionYearlyOnly(Institution institution, BillTypeAtomic billType, AdmissionType admissionType) {
        BillNumber billNumber = fetchLastBillNumberSynchronizedInstitutionYearlyOnly(institution, billType, admissionType);
        Long next = billNumber.getLastBillNumber() + 1;
        billNumber.setLastBillNumber(next);
        billNumberFacade.editAndFlush(billNumber);
        return next;
    }

    private Long incrementAndFlushDepartmentYearly(Department department, BillTypeAtomic billType, AdmissionType admissionType) {
        BillNumber billNumber = fetchLastBillNumberSynchronized(department, billType, admissionType);
        Long next = billNumber.getLastBillNumber() + 1;
        billNumber.setLastBillNumber(next);
        billNumberFacade.editAndFlush(billNumber);
        return next;
    }

    // Returns the next serial number, with the increment and flush performed inside the lock.
    public Long fetchNextSerialForYearInstitutionYearlyOnly(Institution institution, BillTypeAtomic billType) {
        String lockKey = getLockKey(institution, billType);
        ReentrantLock lock = lockMap.computeIfAbsent(lockKey, k -> new ReentrantLock());

        lock.lock();
        try {
            return incrementAndFlushInstitutionYearlyOnly(institution, billType);
        } finally {
            lock.unlock();
        }
    }

    public Long fetchNextSerialForYearInstitutionYearlyOnly(Institution institution, BillTypeAtomic billType, AdmissionType admissionType) {
        String lockKey = getLockKey(institution, billType, admissionType);
        ReentrantLock lock = lockMap.computeIfAbsent(lockKey, k -> new ReentrantLock());

        lock.lock();
        try {
            return incrementAndFlushInstitutionYearlyOnly(institution, billType, admissionType);
        } finally {
            lock.unlock();
        }
    }

    public Long fetchNextSerialForYear(Department department, BillTypeAtomic billType, AdmissionType admissionType) {
        String lockKey = getLockKey(department, billType, admissionType);
        ReentrantLock lock = lockMap.computeIfAbsent(lockKey, k -> new ReentrantLock());

        lock.lock();
        try {
            return incrementAndFlushDepartmentYearly(department, billType, admissionType);
        } finally {
            lock.unlock();
        }
    }

    // A null admission type selects the counter shared by all admission types.
    // That branch also skips the department-scoped rows other strategies keep
    // under the same institution and bill type.
    private String institutionAdmissionTypeCounterFilter(AdmissionType admissionType) {
        return admissionType != null
                ? " and b.admissionType=:admType "
                : " and b.admissionType is null and b.department is null and b.toDepartment is null ";
    }

    private String departmentAdmissionTypeCounterFilter(AdmissionType admissionType) {
        return admissionType != null
                ? " and b.admissionType=:admType "
                : " and b.admissionType is null and b.toDepartment is null ";
    }

    // Highest serial any earlier year's counter reached, or 0 if there is none.
    private long fetchHighestSerialOfEarlierYears(Institution institution, BillTypeAtomic billTypeAtomic, AdmissionType admissionType) {
        String jpql = "SELECT max(b.lastBillNumber) FROM BillNumber b "
                + " where b.retired=false "
                + " and b.billTypeAtomic=:bTp "
                + " and b.institution=:ins "
                + institutionAdmissionTypeCounterFilter(admissionType)
                + " and b.billYear < :yr";
        HashMap<String, Object> hm = new HashMap<>();
        hm.put("bTp", billTypeAtomic);
        hm.put("ins", institution);
        if (admissionType != null) {
            hm.put("admType", admissionType);
        }
        hm.put("yr", Calendar.getInstance().get(Calendar.YEAR));
        return billNumberFacade.findLongByJpql(jpql, hm);
    }

    private long fetchHighestSerialOfEarlierYears(Department department, BillTypeAtomic billTypeAtomic, AdmissionType admissionType) {
        String jpql = "SELECT max(b.lastBillNumber) FROM BillNumber b "
                + " where b.retired=false "
                + " and b.billTypeAtomic=:bTp "
                + " and b.department=:dep "
                + departmentAdmissionTypeCounterFilter(admissionType)
                + " and b.billYear < :yr";
        HashMap<String, Object> hm = new HashMap<>();
        hm.put("bTp", billTypeAtomic);
        hm.put("dep", department);
        if (admissionType != null) {
            hm.put("admType", admissionType);
        }
        hm.put("yr", Calendar.getInstance().get(Calendar.YEAR));
        return billNumberFacade.findLongByJpql(jpql, hm);
    }

    // Increments past the higher of the counter and floor, so a counter that
    // must not restart each year carries on from where earlier years ended.
    private Long incrementAndFlush(BillNumber billNumber, long floor) {
        long last = billNumber.getLastBillNumber() == null ? 0L : billNumber.getLastBillNumber();
        Long next = Math.max(last, floor) + 1;
        billNumber.setLastBillNumber(next);
        billNumberFacade.editAndFlush(billNumber);
        return next;
    }

    // The counters stay yearly; continuousAcrossYears only stops the serial
    // restarting when the year is left out of the number (issue #23986).
    private Long fetchNextInwardPaymentSerial(Institution institution, BillTypeAtomic billType, AdmissionType admissionType, boolean continuousAcrossYears) {
        String lockKey = getLockKey(institution, billType, admissionType);
        ReentrantLock lock = lockMap.computeIfAbsent(lockKey, k -> new ReentrantLock());

        lock.lock();
        try {
            BillNumber billNumber = fetchLastBillNumberSynchronizedInstitutionYearlyOnly(institution, billType, admissionType);
            long floor = continuousAcrossYears ? fetchHighestSerialOfEarlierYears(institution, billType, admissionType) : 0L;
            return incrementAndFlush(billNumber, floor);
        } finally {
            lock.unlock();
        }
    }

    private Long fetchNextInwardPaymentSerial(Department department, BillTypeAtomic billType, AdmissionType admissionType, boolean continuousAcrossYears) {
        String lockKey = getLockKey(department, billType, admissionType);
        ReentrantLock lock = lockMap.computeIfAbsent(lockKey, k -> new ReentrantLock());

        lock.lock();
        try {
            BillNumber billNumber = fetchLastBillNumberSynchronized(department, billType, admissionType);
            long floor = continuousAcrossYears ? fetchHighestSerialOfEarlierYears(department, billType, admissionType) : 0L;
            return incrementAndFlush(billNumber, floor);
        } finally {
            lock.unlock();
        }
    }

    private BillNumber fetchLastBillNumberSynchronized(Institution institution, Department toDepartment, List<BillTypeAtomic> billTypes) {
        int currentYear = Calendar.getInstance().get(Calendar.YEAR);

        String sql = "SELECT b FROM "
                + " BillNumber b "
                + " where b.retired=false "
                + " and b.billTypeAtomic is null "
                + " and b.institution=:ins "
                + " AND b.toDepartment=:tDep"
                + " AND b.billYear=:yr";

        HashMap<String, Object> hm = new HashMap<>();
        hm.put("ins", institution);
        hm.put("tDep", toDepartment);
        hm.put("yr", currentYear);

        BillNumber billNumber = billNumberFacade.findFirstByJpql(sql, hm);

        if (billNumber == null) {
            billNumber = new BillNumber();
            billNumber.setBillTypeAtomic(null);
            billNumber.setInstitution(institution);
            billNumber.setToDepartment(toDepartment);
            billNumber.setBillYear(currentYear);

            sql = "SELECT b FROM Bill b "
                    + " where b.billTypeAtomic in :bTp "
                    + " and b.retired=false"
                    + " and b.institution=:ins "
                    + " and b.toDepartment=:tDep"
                    + " AND b.billDate BETWEEN :startOfYear AND :endOfYear"
                    + " ORDER BY b.id DESC";

            Calendar startOfYear = Calendar.getInstance();
            startOfYear.set(Calendar.DAY_OF_YEAR, 1);
            startOfYear.set(Calendar.HOUR_OF_DAY, 0);
            startOfYear.set(Calendar.MINUTE, 0);
            startOfYear.set(Calendar.SECOND, 0);
            startOfYear.set(Calendar.MILLISECOND, 0);

            Calendar endOfYear = Calendar.getInstance();
            endOfYear.set(Calendar.MONTH, 11);
            endOfYear.set(Calendar.DAY_OF_MONTH, 31);
            endOfYear.set(Calendar.HOUR_OF_DAY, 23);
            endOfYear.set(Calendar.MINUTE, 59);
            endOfYear.set(Calendar.SECOND, 59);
            endOfYear.set(Calendar.MILLISECOND, 999);

            hm = new HashMap<>();
            hm.put("bTp", billTypes);
            hm.put("ins", institution);
            hm.put("tDep", toDepartment);
            hm.put("startOfYear", startOfYear.getTime());
            hm.put("endOfYear", endOfYear.getTime());

            List<Bill> lastBills = getBillFacade().findByJpql(sql, hm, 1);

            Long dd = 0L;
            if (lastBills != null && !lastBills.isEmpty()) {
                Bill lastBill = lastBills.get(0);
                String lastDeptId = lastBill.getDeptId();
                if (lastDeptId != null && !lastDeptId.trim().isEmpty()) {
                    try {
                        String[] parts = splitByBillNumberDelimiter(lastDeptId);
                        if (parts.length >= 4) {
                            dd = Long.parseLong(parts[parts.length - 1]);
                        } else {
                        }
                    } catch (NumberFormatException e) {
                        dd = 0L;
                    }
                } else {
                }
            } else {
            }
            billNumber.setLastBillNumber(dd);
            billNumberFacade.createAndFlush(billNumber);
        } else {
            Long newBillNumberLong = billNumber.getLastBillNumber();
            if (newBillNumberLong == null) {
                newBillNumberLong = 0L;
            } else {
            }
            billNumber.setLastBillNumber(newBillNumberLong);
            billNumberFacade.editAndFlush(billNumber);
        }

        return billNumber;
    }
    
    private BillNumber fetchLastRequestNumberSynchronized(Institution institution, Department department, RequestType requestType) {
        int currentYear = Calendar.getInstance().get(Calendar.YEAR);

        String sql = "SELECT b FROM "
                + " BillNumber b "
                + " where b.retired=false "
                + " and b.institution=:ins "
                + " AND b.department =:dept "
                + " AND b.requestType =:type "
                + " AND b.billYear=:yr";

        HashMap<String, Object> hm = new HashMap<>();
        hm.put("ins", institution);
        hm.put("dept", department);
        hm.put("type", requestType);
        hm.put("yr", currentYear);
        
        BillNumber billNumber = billNumberFacade.findFreshByJpql(sql, hm);

        if (billNumber == null) {
            billNumber = new BillNumber();
            
            billNumber.setInstitution(institution);
            billNumber.setDepartment(department);
            billNumber.setRequestType(requestType);
            billNumber.setBillYear(currentYear);  // Set the current year

            sql = "SELECT count(q) FROM Request q "
                    + " where q.retired=false "
                    + " and q.institution=:ins "
                    + " and q.department=:dept "
                    + " and q.requestType=:rType "
                    + " AND q.createdAt BETWEEN :startOfYear AND :endOfYear";

            Calendar startOfYear = Calendar.getInstance();
            startOfYear.set(Calendar.DAY_OF_YEAR, 1);
            Calendar endOfYear = Calendar.getInstance();
            endOfYear.set(Calendar.MONTH, 11);  // December
            endOfYear.set(Calendar.DAY_OF_MONTH, 31);

            hm = new HashMap<>();
            hm.put("ins", institution);
            hm.put("dept", department);
            hm.put("rType", requestType);
            hm.put("startOfYear", startOfYear.getTime());
            hm.put("endOfYear", endOfYear.getTime());

            Long dd = getBillFacade().findAggregateLong(sql, hm, TemporalType.DATE);
            if (dd == null) {
                dd = 0L;
            }
            billNumber.setLastBillNumber(dd);
            billNumberFacade.createAndFlush(billNumber);
        } else {
            Long newBillNumberLong = billNumber.getLastBillNumber();
            if (newBillNumberLong == null) {
                newBillNumberLong = 0L;
            }
            billNumber.setLastBillNumber(newBillNumberLong);
            billNumberFacade.editAndFlush(billNumber);
        }

        return billNumber;
    }

    // Special method for Single Number strategy only
    // Returns the next serial number, with the increment and flush performed inside the lock.
    public Long fetchNextSerialForYearSingleNumber(Institution institution, Department toDepartment, List<BillTypeAtomic> billTypes) {
        String lockKey = getLockKey(institution, toDepartment, billTypes);
        ReentrantLock lock = lockMap.computeIfAbsent(lockKey, k -> new ReentrantLock());
        lock.lock();
        try {
            return incrementAndFlushSingleNumber(toDepartment, billTypes);
        } finally {
            lock.unlock();
        }
    }

    // Returns the next serial number, with the increment and flush performed inside the lock.
    public Long fetchNextSerialForYearOpdAndInpatientServiceBatchBills(Department department, List<BillTypeAtomic> billTypes) {
        String lockKey = getLockKey(department, billTypes);
        ReentrantLock lock = lockMap.computeIfAbsent(lockKey, k -> new ReentrantLock());
        lock.lock();
        try {
            return incrementAndFlushBatchBills(department, billTypes);
        } finally {
            lock.unlock();
        }
    }

    // Kept for callers outside the single-number strategy path.
    public BillNumber fetchLastBillNumberForYearSingleNumber(Institution institution, Department toDepartment, List<BillTypeAtomic> billTypes) {
        String lockKey = getLockKey(institution, toDepartment, billTypes);
        ReentrantLock lock = lockMap.computeIfAbsent(lockKey, k -> new ReentrantLock());
        lock.lock();
        try {
            return fetchLastBillNumberSynchronizedSingleNumber(toDepartment, billTypes);
        } finally {
            lock.unlock();
        }
    }

    public BillNumber fetchLastBillNumberForYearOpdAndInpatientServiceBatchBills(Department department, List<BillTypeAtomic> billTypes) {
        String lockKey = getLockKey(department, billTypes);
        ReentrantLock lock = lockMap.computeIfAbsent(lockKey, k -> new ReentrantLock());
        lock.lock();
        try {
            return fetchLastBillNumberSynchronizedForOpdAndInpatientBatchBills(department, billTypes);
        } finally {
            lock.unlock();
        }
    }

    // Fetches, increments, and flushes the individual-bill counter inside the caller's lock.
    private Long incrementAndFlushSingleNumber(Department department, List<BillTypeAtomic> billTypes) {
        BillNumber billNumber = fetchLastBillNumberSynchronizedSingleNumber(department, billTypes);
        Long next = billNumber.getLastBillNumber() + 1;
        billNumber.setLastBillNumber(next);
        billNumberFacade.editAndFlush(billNumber);
        return next;
    }

    // Fetches, increments, and flushes the batch-bill counter inside the caller's lock.
    private Long incrementAndFlushBatchBills(Department department, List<BillTypeAtomic> billTypes) {
        BillNumber billNumber = fetchLastBillNumberSynchronizedForOpdAndInpatientBatchBills(department, billTypes);
        Long next = billNumber.getLastBillNumber() + 1;
        billNumber.setLastBillNumber(next);
        billNumberFacade.editAndFlush(billNumber);
        return next;
    }

    private String getVoucherLockKey(Department department, BillTypeAtomic billTypeAtomic) {
        String departmentId = department != null ? department.getId().toString() : "null";
        String billTypeLabel = billTypeAtomic != null ? billTypeAtomic.name() : "null";
        return "voucher-" + departmentId + "-" + billTypeLabel;
    }

    /**
     * Returns the next number in a never-resetting, per-department voucher number
     * sequence for the given bill type. Unlike the deptId/insId bill numbers, this
     * counter does not reset yearly. If no counter exists yet for this
     * (department, billTypeAtomic) pair, it is seeded so that the first number
     * returned equals startingNumber (defaults to 1 when null or less than 1).
     */
    public Long fetchNextVoucherNumber(Department department, BillTypeAtomic billTypeAtomic, Long startingNumber) {
        String lockKey = getVoucherLockKey(department, billTypeAtomic);
        ReentrantLock lock = lockMap.computeIfAbsent(lockKey, k -> new ReentrantLock());
        lock.lock();
        try {
            return incrementAndFlushVoucherNumber(department, billTypeAtomic, startingNumber);
        } finally {
            lock.unlock();
        }
    }

    private Long incrementAndFlushVoucherNumber(Department department, BillTypeAtomic billTypeAtomic, Long startingNumber) {
        BillNumber billNumber = fetchVoucherNumberRecord(department, billTypeAtomic, startingNumber);
        Long next = billNumber.getLastBillNumber() + 1;
        billNumber.setLastBillNumber(next);
        billNumberFacade.editAndFlush(billNumber);
        return next;
    }

    private BillNumber fetchVoucherNumberRecord(Department department, BillTypeAtomic billTypeAtomic, Long startingNumber) {
        String jpql = "SELECT b FROM BillNumber b "
                + " WHERE b.retired=false "
                + " AND b.voucherNumber=true "
                + " AND b.billTypeAtomic=:bTp "
                + " AND b.department=:dept";

        HashMap<String, Object> hm = new HashMap<>();
        hm.put("bTp", billTypeAtomic);
        hm.put("dept", department);

        BillNumber billNumber = billNumberFacade.findFirstByJpql(jpql, hm);

        if (billNumber == null) {
            billNumber = new BillNumber();
            billNumber.setVoucherNumber(true);
            billNumber.setBillTypeAtomic(billTypeAtomic);
            billNumber.setDepartment(department);

            long seed = (startingNumber == null || startingNumber < 1L) ? 0L : (startingNumber - 1L);
            billNumber.setLastBillNumber(seed);
            billNumberFacade.createAndFlush(billNumber);
        }

        return billNumber;
    }

    // Special synchronized method for Single Number strategy only
    private BillNumber fetchLastBillNumberSynchronizedSingleNumber(Department department, List<BillTypeAtomic> billTypes) {
        int currentYear = Calendar.getInstance().get(Calendar.YEAR);

        HashMap<String, Object> hm = new HashMap<>();
        String jpql = "SELECT b FROM "
                + " BillNumber b "
                + " where b.retired=false "
                + " and b.opdAndInpatientServiceBills=true "
                + " AND b.billYear=:yr";
        if (department != null) {
            jpql += " AND b.department=:tDep";
            hm.put("tDep", department);
        }
        jpql += " order by b.id desc";
        hm.put("yr", currentYear);
        BillNumber billNumber = billNumberFacade.findFreshByJpql(jpql, hm);

        if (billNumber == null) {
            billNumber = new BillNumber();
            billNumber.setBillTypeAtomic(null);
            billNumber.setDepartment(department);
            // METHOD EXISTS: setOpdAndInpatientServiceBills(boolean) defined in BillNumber.java:215
            billNumber.setOpdAndInpatientServiceBills(true);
            billNumber.setBillYear(currentYear);
            jpql = "SELECT count(b) FROM Bill b "
                    + " where b.billTypeAtomic in :bTp "
                    + " AND b.billDate > :startOfYear ";
            if (department != null) {
                jpql += " AND b.department=:tDep";
                hm.put("tDep", department);
            }
            jpql += " ORDER BY b.id DESC";
            Calendar startOfYear = Calendar.getInstance();
            startOfYear.set(Calendar.DAY_OF_YEAR, 1);
            startOfYear.set(Calendar.HOUR_OF_DAY, 0);
            startOfYear.set(Calendar.MINUTE, 0);
            startOfYear.set(Calendar.SECOND, 0);
            startOfYear.set(Calendar.MILLISECOND, 0);

            hm = new HashMap<>();
            hm.put("bTp", billTypes);
            hm.put("tDep", department);
            hm.put("startOfYear", startOfYear.getTime());

            Long countOfBills = billFacade.findLongByJpql(jpql, hm);

            billNumber.setLastBillNumber(countOfBills + 1);

            billNumberFacade.createAndFlush(billNumber);
        }
        return billNumber;
    }

    private BillNumber fetchLastBillNumberSynchronizedForOpdAndInpatientBatchBills(Department department, List<BillTypeAtomic> billTypes) {
        int currentYear = Calendar.getInstance().get(Calendar.YEAR);
        HashMap<String, Object> hm = new HashMap<>();
        String jpql = "SELECT b FROM "
                + " BillNumber b "
                + " where b.retired=false "
                + " and b.opdAndInpatientServiceBatchBills=true "
                + " AND b.billYear=:yr";
        if (department != null) {
            jpql += " AND b.department=:tDep";
            hm.put("tDep", department);
        }
        jpql += " order by b.id desc";
        hm.put("yr", currentYear);
        BillNumber billNumber = billNumberFacade.findFreshByJpql(jpql, hm);
        if (billNumber == null) {
            billNumber = new BillNumber();
            billNumber.setBillTypeAtomic(null);
            billNumber.setDepartment(department);
            // METHOD EXISTS: setOpdAndInpatientServiceBatchBills(boolean) defined in BillNumber.java:231
            billNumber.setOpdAndInpatientServiceBatchBills(true);
            billNumber.setBillYear(currentYear);
            jpql = "SELECT count(b) FROM Bill b "
                    + " where b.billTypeAtomic in :bTp "
                    + " AND b.billDate > :startOfYear ";
            if (department != null) {
                jpql += " AND b.department=:tDep";
                hm.put("tDep", department);
            }
            jpql += " ORDER BY b.id DESC";
            Calendar startOfYear = Calendar.getInstance();
            startOfYear.set(Calendar.DAY_OF_YEAR, 1);
            startOfYear.set(Calendar.HOUR_OF_DAY, 0);
            startOfYear.set(Calendar.MINUTE, 0);
            startOfYear.set(Calendar.SECOND, 0);
            startOfYear.set(Calendar.MILLISECOND, 0);
            hm = new HashMap<>();
            hm.put("bTp", billTypes);
            hm.put("tDep", department);
            hm.put("startOfYear", startOfYear.getTime());
            Long countOfBills = billFacade.findLongByJpql(jpql, hm);
            billNumber.setLastBillNumber(countOfBills + 1);
            billNumberFacade.createAndFlush(billNumber);
        }
        return billNumber;
    }

    private BillNumber fetchLastBillNumberSynchronizedForOpdAndInpatientIndividualBills(Department department, List<BillTypeAtomic> billTypes) {
        int currentYear = Calendar.getInstance().get(Calendar.YEAR);
        HashMap<String, Object> hm = new HashMap<>();
        String jpql = "SELECT b FROM "
                + " BillNumber b "
                + " where b.retired=false "
                + " and b.opdAndInpatientServiceBills=true "
                + " AND b.billYear=:yr";
        if (department != null) {
            jpql += " AND b.department=:tDep";
            hm.put("tDep", department);
        }
        jpql += " order by b.id desc";
        hm.put("yr", currentYear);
        BillNumber billNumber = billNumberFacade.findFirstByJpql(jpql, hm);
        if (billNumber == null) {
            billNumber = new BillNumber();
            billNumber.setBillTypeAtomic(null);
            billNumber.setDepartment(department);
            // METHOD EXISTS: setOpdAndInpatientServiceBills(boolean) defined in BillNumber.java:215
            billNumber.setOpdAndInpatientServiceBills(true);
            billNumber.setBillYear(currentYear);
            jpql = "SELECT count(b) FROM Bill b "
                    + " where b.billTypeAtomic in :bTp "
                    + " AND b.billDate > :startOfYear ";
            if (department != null) {
                jpql += " AND b.department=:tDep";
                hm.put("tDep", department);
            }
            jpql += " ORDER BY b.id DESC";
            Calendar startOfYear = Calendar.getInstance();
            startOfYear.set(Calendar.DAY_OF_YEAR, 1);
            startOfYear.set(Calendar.HOUR_OF_DAY, 0);
            startOfYear.set(Calendar.MINUTE, 0);
            startOfYear.set(Calendar.SECOND, 0);
            startOfYear.set(Calendar.MILLISECOND, 0);
            hm = new HashMap<>();
            hm.put("bTp", billTypes);
            hm.put("tDep", department);
            hm.put("startOfYear", startOfYear.getTime());
            Long countOfBills = billFacade.findLongByJpql(jpql, hm);
            billNumber.setLastBillNumber(countOfBills + 1);
            billNumberFacade.createAndFlush(billNumber);
        }
        return billNumber;
    }

    public PatientFacade getPatientFacade() {
        return patientFacade;
    }

    public void setPatientFacade(PatientFacade patientFacade) {
        this.patientFacade = patientFacade;
    }

    /**
     * Counts existing final-bill versions for the admission. Must only be
     * called while holding the lock from {@link FinalBillLockBean#withFinalBillVersionLock}
     * — on its own this count-then-caller-increments pattern is racy.
     */
    public int computeNextFinalBillVersionSerial(com.divudi.core.entity.PatientEncounter pe) {
        String jpql = "select count(b) from Bill b where b.patientEncounter = :pe and b.billType = :billType"
                + " and b.billTypeAtomic = :atomic";
        HashMap<String, Object> params = new HashMap<>();
        params.put("pe", pe);
        params.put("billType", BillType.InwardFinalBill);
        params.put("atomic", BillTypeAtomic.INWARD_FINAL_BILL);
        long count = billFacade.findLongByJpql(jpql, params);
        return (int) count + 1;
    }

    public synchronized String institutionBillNumberGenerator(Institution ins, BillType billType, BillClassType billClassType, BillNumberSuffix billNumberSuffix) {
        BillNumber billNumber = fetchLastBillNumber(ins, billType, billClassType);
        StringBuilder result = new StringBuilder();
        Long b = billNumber.getLastBillNumber();
        result.append(ins.getInstitutionCode());
        result.append(billNumberSuffix.getSuffix());
        result.append(getBillNumberDelimiter());
        result.append(++b);
        billNumber.setLastBillNumber(b);
        billNumberFacade.edit(billNumber);
        return result.toString();
    }

    /**
     * Same as {@link #institutionBillNumberGenerator(Institution, BillType, BillClassType, BillNumberSuffix)}
     * but keeps a separate serial per {@link AdmissionType} (e.g. BHT vs OPD
     * Card admissions), for use only when the "Bill Number Generation
     * Strategy - Unique Serial Per Admission Type for Inward Payments"
     * config option is enabled. Does not alter the behavior of the existing
     * 4-argument overload above.
     */
    public synchronized String institutionBillNumberGenerator(Institution ins, BillType billType, BillClassType billClassType, BillNumberSuffix billNumberSuffix, AdmissionType admissionType) {
        BillNumber billNumber = fetchLastBillNumber(ins, billType, billClassType, admissionType);
        StringBuilder result = new StringBuilder();
        Long b = billNumber.getLastBillNumber();
        result.append(ins.getInstitutionCode());
        result.append(billNumberSuffix.getSuffix());
        result.append(getBillNumberDelimiter());
        result.append(admissionType.getCode());
        result.append(getBillNumberDelimiter());
        result.append(++b);
        billNumber.setLastBillNumber(b);
        billNumberFacade.edit(billNumber);
        return result.toString();
    }

    public synchronized String fetchPaymentSchemeCount(PaymentScheme paymentScheme, BillType billType, Institution institution) {
        if (paymentScheme == null) {
            return "";
        }
        String sql = "SELECT count(b) FROM PreBill b "
                + "  where  b.retired=false "
                + " and b.institution=:ins "
                + " and b.billType = :bt ";
        HashMap hm = new HashMap();
        hm.put("ins", institution);
        hm.put("bt", billType);
//        hm.put("f", CommonFunctions.getFirstDayOfYear(new Date()));
//        hm.put("t", CommonFunctions.getLastDayOfYear(new Date()));
        Long i = getBillFacade().findAggregateLong(sql, hm, TemporalType.DATE);

        return (i + 1) + "";
    }

    //institution is not use to take Bill Count to privent errors in Overloding
    private BillNumber fetchLastBillNumberSynchronized(Institution institution, Department fromDepartment, Department toDepartment, BillTypeAtomic billType) {
        int currentYear = Calendar.getInstance().get(Calendar.YEAR);

        String sql = "SELECT b FROM "
                + " BillNumber b "
                + " where b.retired=false "
                + " and b.billTypeAtomic=:bTp "
                + " and b.department=:fDept "
                + " AND b.toDepartment=:tDep"
                + " AND b.billYear=:yr";

        HashMap<String, Object> hm = new HashMap<>();
        hm.put("bTp", billType);
        hm.put("fDept", fromDepartment);
        hm.put("tDep", toDepartment);
        hm.put("yr", currentYear);

        BillNumber billNumber = billNumberFacade.findFreshByJpql(sql, hm);

        if (billNumber == null) {
            billNumber = new BillNumber();
            billNumber.setBillTypeAtomic(billType);
            billNumber.setDepartment(fromDepartment);
            billNumber.setToDepartment(toDepartment);
            billNumber.setBillYear(currentYear);  // Set the current year

            sql = "SELECT count(b) FROM Bill b "
                    + " where b.billTypeAtomic=:bTp "
                    + " and b.retired=false"
                    + " and b.department=:fDept "
                    + " and b.toDepartment=:tDep"
                    + " AND b.billDate BETWEEN :startOfYear AND :endOfYear";

            Calendar startOfYear = Calendar.getInstance();
            startOfYear.set(Calendar.DAY_OF_YEAR, 1);
            Calendar endOfYear = Calendar.getInstance();
            endOfYear.set(Calendar.MONTH, 11);  // December
            endOfYear.set(Calendar.DAY_OF_MONTH, 31);

            hm = new HashMap<>();
            hm.put("bTp", billType);
            hm.put("fDept", fromDepartment);
            hm.put("tDep", toDepartment);
            hm.put("startOfYear", startOfYear.getTime());
            hm.put("endOfYear", endOfYear.getTime());

            Long dd = getBillFacade().findAggregateLong(sql, hm, TemporalType.DATE);
            if (dd == null) {
                dd = 0L;
            }
            billNumber.setLastBillNumber(dd);
            billNumberFacade.createAndFlush(billNumber);
        } else {
            Long newBillNumberLong = billNumber.getLastBillNumber();
            if (newBillNumberLong == null) {
                newBillNumberLong = 0L;
            }
            billNumber.setLastBillNumber(newBillNumberLong);
            billNumberFacade.editAndFlush(billNumber);
        }

        return billNumber;
    }

    public synchronized String institutionChannelBillNumberGenerator(Institution ins, Bill bill) {
        BillType[] billTypes = {BillType.ChannelAgent, BillType.ChannelCash, BillType.ChannelOnCall, BillType.ChannelStaff};

        List<BillType> bts = Arrays.asList(billTypes);

        String sql = "SELECT count(b) FROM Bill b"
                + "  where type(b)=:type "
                + " and b.retired=false"
                + " AND b.institution=:ins "
                + " and b.billType in :bt "
                + " and b.createdAt is not null";
        String result = "";
        HashMap hm = new HashMap();
        hm.put("ins", ins);
        hm.put("bt", bts);
        hm.put("type", bill.getClass());
        Long i = getBillFacade().findAggregateLong(sql, hm, TemporalType.DATE);

        String suffix = "";

        if (bill instanceof BilledBill) {
            suffix = "CHANN";
        }

        if (bill instanceof CancelledBill) {
            suffix = "CHANNCAN";
        }

        if (bill instanceof RefundBill) {
            suffix = "CHANNREF";
        }

        String delimiter = getBillNumberDelimiter();
        if (i != null) {
            result = ins.getInstitutionCode() + suffix + delimiter + (i + 1);
        } else {
            result = ins.getInstitutionCode() + suffix + delimiter + 1;
        }

        return result;
    }

    public synchronized String institutionBillNumberGeneratorWithReference(Institution ins, Bill bill, BillType billType, BillNumberSuffix billNumberSuffix) {

        String sql = "SELECT count(b) "
                + " FROM Bill b"
                + " where type(b)=:type "
                + "and b.retired=false"
                + " AND  b.institution=:ins"
                + " AND b.billType=:btp"
                + " and b.createdAt is not null"
                + " and b.referenceBill is not null";
        StringBuilder result = new StringBuilder();
        HashMap hm = new HashMap();
        hm.put("ins", ins);
        hm.put("btp", billType);
        hm.put("type", bill.getClass());
        Long i = getBillFacade().findAggregateLong(sql, hm, TemporalType.DATE);

        result.append(ins.getInstitutionCode());
        result.append(billNumberSuffix.getSuffix());
        result.append(getBillNumberDelimiter());
        if (i != null) {
            result.append(i + 1);
        } else {
            result.append(1);
        }

        return result.toString();
    }

    public synchronized String institutionBillNumberGeneratorByPayment(Institution ins, Bill bill, BillType billType, BillNumberSuffix billNumberSuffix) {

        String sql = "SELECT count(b) FROM Bill b "
                + " where type(b)=:type "
                + " and b.retired=false "
                + " AND b.institution=:ins"
                + " AND b.billType=:btp "
                + " and b.createdAt is not null";
//                + " and (b.netTotal >0 or b.total >0)  ";
        StringBuilder result = new StringBuilder();
        HashMap hm = new HashMap();
        hm.put("ins", ins);
        hm.put("btp", billType);
        hm.put("type", bill.getClass());
        Long i = getBillFacade().findAggregateLong(sql, hm, TemporalType.DATE);

        result.append(ins.getInstitutionCode());
        result.append(billNumberSuffix.getSuffix());
        result.append(getBillNumberDelimiter());

        if (i != null) {
            result.append(i + 1);
        } else {
            result.append(1);
        }
        return result.toString();
    }

    public synchronized String institutionBillNumberGenerator(Department dep, BillType billType, BillClassType billClassType, BillNumberSuffix billNumberSuffix) {

        BillNumber billNumber = fetchLastBillNumber(dep, billType, billClassType);
        StringBuilder result = new StringBuilder();
        Long b = billNumber.getLastBillNumber();
        result.append(dep.getDepartmentCode());

        if (billNumberSuffix != BillNumberSuffix.NONE) {
            result.append(billNumberSuffix);
        }

        result.append(getBillNumberDelimiter());
        result.append(++b);

        billNumber.setLastBillNumber(b);
        billNumberFacade.edit(billNumber);

        return result.toString();
    }

    /**
     * Same as {@link #institutionBillNumberGenerator(Department, BillType, BillClassType, BillNumberSuffix)}
     * but keeps a separate serial per {@link AdmissionType} (e.g. BHT vs OPD
     * Card admissions), for use only when the "Bill Number Generation
     * Strategy - Unique Serial Per Admission Type for Inward Payments"
     * config option is enabled. Does not alter the behavior of the existing
     * 4-argument overload above.
     */
    public synchronized String institutionBillNumberGenerator(Department dep, BillType billType, BillClassType billClassType, BillNumberSuffix billNumberSuffix, AdmissionType admissionType) {

        BillNumber billNumber = fetchLastBillNumber(dep, billType, billClassType, admissionType);
        StringBuilder result = new StringBuilder();
        Long b = billNumber.getLastBillNumber();
        result.append(dep.getDepartmentCode());

        if (billNumberSuffix != BillNumberSuffix.NONE) {
            result.append(billNumberSuffix);
        }

        result.append(getBillNumberDelimiter());
        result.append(admissionType.getCode());
        result.append(getBillNumberDelimiter());
        result.append(++b);

        billNumber.setLastBillNumber(b);
        billNumberFacade.edit(billNumber);

        return result.toString();
    }

    public boolean checkBillNumberDeptId(Department dep, Bill bill, BillType billType, String number) {

        String sql = "SELECT b "
                + " FROM Bill b "
                + " where type(b)=:type "
                + " AND b.retired=false "
                + " AND b.department=:dep"
                + " and (b.deptId)=:str "
                + " AND b.billType=:btp ";

        HashMap hm = new HashMap();
        hm.put("dep", dep);
        hm.put("btp", billType);
        hm.put("type", bill.getClass());
        hm.put("str", number.toUpperCase());
        Bill result = getBillFacade().findFirstByJpql(sql, hm, TemporalType.DATE);

        return result != null;
    }

    public String institutionBillNumberGeneratorWithReference(Department dep, Bill bill, BillType billType, BillNumberSuffix billNumberSuffix) {

        String sql = "SELECT count(b) "
                + " FROM Bill b "
                + " where type(b)=:type "
                + " AND b.retired=false "
                + " AND b.department=:dep "
                + " AND b.createdAt is not null "
                + " AND b.billType=:btp "
                + " AND b.referenceBill is not null ";
        String result = "";
        HashMap hm = new HashMap();
        hm.put("dep", dep);
        hm.put("btp", billType);
        hm.put("type", bill.getClass());
        Long i = getBillFacade().findAggregateLong(sql, hm, TemporalType.DATE);

        result = createNumber(i, billNumberSuffix, dep);

        if (checkBillNumberDeptId(dep, bill, billType, result)) {
            result = createNumber(i + 1, billNumberSuffix, dep);
        }

        return result;
    }

    private String createNumber(Long i, BillNumberSuffix billNumberSuffix, Department dep) {
        String result = "";
        String delimiter = getBillNumberDelimiter();
        if (i != null) {
            if (billNumberSuffix != BillNumberSuffix.NONE) {
                result = dep.getDepartmentCode() + billNumberSuffix + delimiter + (i + 1);
            } else {
                result = dep.getDepartmentCode() + delimiter + (i + 1);
            }

        } else {
            if (billNumberSuffix != BillNumberSuffix.NONE) {
                result = dep.getDepartmentCode() + billNumberSuffix + delimiter + 1;
            } else {
                result = dep.getDepartmentCode() + delimiter + 1;
            }

        }

        return result;

    }

    public synchronized String institutionBillNumberGeneratorByPayment(Department dep, Bill bill, BillType billType, BillNumberSuffix billNumberSuffix) {

        String sql = "SELECT count(b) FROM Bill b "
                + " where type(b)=:type"
                + " and b.retired=false "
                + " AND b.department=:dep "
                + " and b.createdAt is not null "
                + " AND b.billType=:btp "
                + " and b.billDate is not null";
//                + " and (b.netTotal >0 or b.total >0) ";
        String result = "";
        HashMap hm = new HashMap();
        hm.put("dep", dep);
        hm.put("btp", billType);
        hm.put("type", bill.getClass());
        Long i = getBillFacade().findAggregateLong(sql, hm, TemporalType.DATE);
        String delimiter = getBillNumberDelimiter();

        if (i != null) {
            if (billNumberSuffix != BillNumberSuffix.NONE) {
                result = dep.getDepartmentCode() + billNumberSuffix + delimiter + (i + 1);
            } else {
                result = dep.getDepartmentCode() + delimiter + (i + 1);
            }

        } else {
            if (billNumberSuffix != BillNumberSuffix.NONE) {
                result = dep.getDepartmentCode() + billNumberSuffix + delimiter + 1;
            } else {
                result = dep.getDepartmentCode() + delimiter + 1;
            }

        }

        return result;
    }

    static String intToString(int num, int digits) {
        assert digits > 0 : "Invalid number of digits";
        // create variable length array of zeros
        char[] zeros = new char[digits];
        Arrays.fill(zeros, '0');
        // format number as String
        DecimalFormat df = new DecimalFormat(String.valueOf(zeros));
        return df.format(num);
    }

    public String patientCodeGenerator() {
        long pts = getPatientFacade().count();
        return intToString((int) pts, 6);
    }

    public String bookingIdGenerator(Institution institution, Bill bill) {
        BillType[] billTypes = BillType.ChannelCashFlow.allChildren();
        List<BillType> bts = Arrays.asList(billTypes);
        String sql = "SELECT count(b) FROM BillSession b "
                + " where b.bill.retired=false "
                + "  AND type(b.bill)=:class "
                + "  AND b.bill.billType in :bt ";
        String result;
        HashMap h = new HashMap();
        h.put("bt", bts);
        h.put("class", bill.getClass());

        String suff = "";

        if (bill instanceof CancelledBill) {
            suff = "CAN";
        }

        if (bill instanceof RefundBill) {
            suff = "REF";
        }

        Long b = getBillFacade().findAggregateLong(sql, h, TemporalType.DATE);
        String delimiter = getBillNumberDelimiter();

        if (b != 0) {
            result = institution.getInstitutionCode() + "CHANN" + suff + delimiter + (b + 1) + "";
            return result;
        } else {
            result = institution.getInstitutionCode() + "CHANN" + suff + delimiter + 1 + "";
            return result;
        }

    }

    public synchronized String institutionBillNumberGenerator(Institution institution, Department toDepartment, BillType billType, BillClassType billClassType, BillNumberSuffix billNumberSuffix) {
        BillNumber billNumber = fetchLastBillNumber(institution, toDepartment, billType, billClassType);
        StringBuilder result = new StringBuilder();
        Long b = billNumber.getLastBillNumber();
        if (institution == null) {
            return "";
        }
        if (toDepartment == null) {
            return "";
        }
        if (toDepartment.getInstitution() == null) {
            return "";
        }
        String insCode = "";
        if (toDepartment.getInstitution().equals(institution)) {
            if (institution.getInstitutionCode() == null) {
                insCode = institution.getInstitutionCode();
            } else if (institution.getCode() != null) {
                insCode = institution.getCode();
            }
        }
        result.append(insCode);
        String deptCode = "";
        if (toDepartment.getDepartmentCode() != null) {
            deptCode = toDepartment.getDepartmentCode();
        } else if (toDepartment.getCode() != null) {
            deptCode = toDepartment.getCode();
        }
        result.append(deptCode);

        if (BillNumberSuffix.NONE != billNumberSuffix) {
            result.append(billNumberSuffix);
        }
        result.append(getBillNumberDelimiter());
        b++;
        result.append(b);
        billNumber.setLastBillNumber(b);
        billNumberFacade.editAndFlush(billNumber);
        return result.toString();
    }

    public synchronized String institutionBillNumberGenerator(Institution institution, List<BillType> billTypes, BillClassType billClassType, String suffix) {
        BillNumber billNumber = fetchLastBillNumber(institution, billTypes, billClassType);
        StringBuilder result = new StringBuilder();
        Long b = billNumber.getLastBillNumber();

        result.append(suffix);

        result.append(getBillNumberDelimiter());

        result.append(++b);

        billNumber.setLastBillNumber(b);

        billNumberFacade.edit(billNumber);

        return result.toString();

    }

    public synchronized String institutionBillNumberGenerator(Institution institution, BillType billType, BillClassType billClassType, String suffix) {
        BillNumber billNumber = fetchLastBillNumber(institution, billType, billClassType);
        StringBuilder result = new StringBuilder();
        Long b = billNumber.getLastBillNumber();

        result.append(suffix);

        result.append(getBillNumberDelimiter());

        result.append(++b);

        billNumber.setLastBillNumber(b);

        billNumberFacade.edit(billNumber);

        return result.toString();

    }

    public synchronized String departmentBillNumberGenerator(Institution institution, Department department, List<BillType> billTypes, BillClassType billClassType, String suffix) {
        BillNumber billNumber = fetchLastBillNumber(institution, department, billTypes, billClassType);
        StringBuilder result = new StringBuilder();
        Long b = billNumber.getLastBillNumber();

        result.append(suffix);

        result.append(getBillNumberDelimiter());

        result.append(++b);

        billNumber.setLastBillNumber(b);

        billNumberFacade.edit(billNumber);

        return result.toString();

    }

    public synchronized String departmentBillNumberGenerator(Institution institution, Department department, BillType billType, BillClassType billClassType, String suffix) {
        BillNumber billNumber = fetchLastBillNumber(institution, billType, billClassType, department);
        StringBuilder result = new StringBuilder();
        Long b = billNumber.getLastBillNumber();

        result.append(suffix);

        result.append(getBillNumberDelimiter());

        result.append(++b);

        billNumber.setLastBillNumber(b);

        billNumberFacade.edit(billNumber);

        return result.toString();

    }

    private synchronized BillNumber fetchLastBillNumber(Department department, Department toDepartment, BillType billType, BillClassType billClassType) {
        String sql = "SELECT b FROM "
                + " BillNumber b "
                + " where b.retired=false "
                + " and b.billType=:bTp "
                + " and b.billClassType=:bcl"
                + " and b.department=:dep "
                + " and b.toDepartment=:tDep";
        HashMap hm = new HashMap();
        hm.put("bTp", billType);
        hm.put("bcl", billClassType);
        hm.put("dep", department);
        hm.put("tDep", toDepartment);
        BillNumber billNumber = billNumberFacade.findFreshByJpql(sql, hm);

        if (billNumber == null) {
            billNumber = new BillNumber();
            billNumber.setBillType(billType);
            billNumber.setBillClassType(billClassType);
            billNumber.setDepartment(department);
            billNumber.setToDepartment(toDepartment);

            sql = "SELECT count(b) FROM Bill b "
                    + " where b.billType=:bTp "
                    + " and b.retired=false"
                    + " and type(b)=:class"
                    + " and b.department=:dep "
                    + " and b.toDepartment=:tDep";
            hm = new HashMap();
            hm.put("bTp", billType);
            hm.put("dep", department);
            hm.put("tDep", toDepartment);

            switch (billClassType) {
                case BilledBill:
                    hm.put("class", BilledBill.class);
                    break;
                case CancelledBill:
                    hm.put("class", CancelledBill.class);
                    break;
                case RefundBill:
                    hm.put("class", RefundBill.class);
                    break;
                case PreBill:
                    hm.put("class", PreBill.class);
                    break;
            }
            Long dd = getBillFacade().findAggregateLong(sql, hm, TemporalType.DATE);
            if (dd == null) {
                dd = 0L;
            }
            billNumber.setLastBillNumber(dd);
            billNumberFacade.createAndFlush(billNumber);
        }
        if (billNumber.getLastBillNumber() == null) {
            billNumber.setLastBillNumber(0L);
        }
        billNumber.setLastBillNumber(billNumber.getLastBillNumber() + 1);
        billNumberFacade.editAndFlush(billNumber);
        return billNumber;

    }

    public String generateDailyBillNumberForOpdBatchBillPre(Department department) {
        return generateDailyBillNumberForOpdBatchBillPre(department, null, null);
    }

    public String generateDailyBillNumberForOpdBatchBillPre(Department department, Category cat, Staff fromStaff) {
        String sql = "SELECT count(b) FROM Bill b "
                + " where b.billType=:bTp1 "
                + " and b.billDate=:bd "
                + " and (type(b)=:class1 or type(b)=:class2) ";
        HashMap hm = new HashMap();

        if (department != null) {
            sql += " and b.department=:dep ";
            hm.put("dep", department);
        }

        if (cat != null) {
            sql += " and b.category=:cat ";
            hm.put("cat", cat);
        }

        if (fromStaff != null) {
            sql += " and b.fromStaff=:staff ";
            hm.put("staff", fromStaff);
        }

        hm.put("bTp1", BillType.OpdBathcBillPre);
        hm.put("bd", new Date());
        hm.put("class1", BilledBill.class);
        hm.put("class2", PreBill.class);

        Long dd = getBillFacade().findAggregateLong(sql, hm, TemporalType.DATE);
        return (dd != null) ? String.valueOf(dd) : "0";
    }

    public String generateDailyBillNumberForOpd(Department department, Category cat, Staff fromStaff) {
        String sql = "SELECT count(b) FROM Bill b "
                + " where (b.billType=:bTp1 or b.billType=:bTp2) "
                + " and b.billDate=:bd "
                + " and (type(b)=:class1 or type(b)=:class2) ";
        HashMap hm = new HashMap();

        if (department != null) {
            sql += " and b.department=:dep ";
            hm.put("dep", department);
        }

        if (cat != null) {
            sql += " and b.category=:cat ";
            hm.put("cat", cat);
        }

        if (fromStaff != null) {
            sql += " and b.fromStaff=:staff ";
            hm.put("staff", fromStaff);
        }

        hm.put("bTp1", BillType.OpdBill);
        hm.put("bTp2", BillType.OpdPreBill);
        hm.put("bd", new Date());
        hm.put("class1", BilledBill.class);
        hm.put("class2", PreBill.class);

        Long dd = getBillFacade().findAggregateLong(sql, hm, TemporalType.DATE);
        return (dd != null) ? String.valueOf(dd) : "0";
    }

    public String generateDailyTokenNumberCounterWise(Department department, Department counter, Category cat, Staff staff, TokenType tokenType) {
        String sql = "SELECT count(b) "
                + " FROM Token b "
                + " where b.tokenType=:tt "
                + " and b.tokenDate=:bd ";
        HashMap hm = new HashMap();

        if (department != null) {
            sql += " and b.department=:dep ";
            hm.put("dep", department);
        }

        if (counter != null) {
            sql += " and b.counter=:cun ";
            hm.put("cun", counter);
        }

        if (cat != null) {
            sql += " and b.category=:cat ";
            hm.put("cat", cat);
        }

        if (staff != null) {
            sql += " and b.staff=:staff ";
            hm.put("staff", staff);
        }

        hm.put("tt", tokenType);
        hm.put("bd", new Date());
        Long dd = getBillFacade().findAggregateLong(sql, hm, TemporalType.DATE);
        if (dd == null) {
            dd = 0L;
        } else {
            dd++;
        }
        return String.valueOf(dd);
    }

    public String generateDailyTokenNumber(Department department, Category cat, Staff staff, TokenType tokenType) {
        String sql = "SELECT count(b) "
                + " FROM Token b "
                + " where b.tokenType=:tt "
                + " and b.tokenDate=:bd "
                + " and b.retired = false";
        HashMap hm = new HashMap();

        if (department != null) {
            sql += " and b.department=:dep ";
            hm.put("dep", department);
        }

        if (cat != null) {
            sql += " and b.category=:cat ";
            hm.put("cat", cat);
        }

        if (staff != null) {
            sql += " and b.staff=:staff ";
            hm.put("staff", staff);
        }

        hm.put("tt", tokenType);
        hm.put("bd", new Date());
        Long dd = getBillFacade().findAggregateLong(sql, hm, TemporalType.DATE);
        if (dd == null) {
            dd = 0L;
        } else {
            dd++;
        }
        return String.valueOf(dd);
    }

// Overloaded methods
    public String generateDailyBillNumberForOpd(Department department) {
        return generateDailyBillNumberForOpd(department, null, null);
    }

    public String generateDailyBillNumberForOpd(Department department, Category cat) {
        return generateDailyBillNumberForOpd(department, cat, null);
    }

    public String generateDailyBillNumberForOpd(Department department, Staff fromStaff) {
        return generateDailyBillNumberForOpd(department, null, fromStaff);
    }

    public String generateDailyBillNumberForOpd(Category cat, Staff fromStaff) {
        return generateDailyBillNumberForOpd(null, cat, fromStaff);
    }

    public String generateDailyBillNumberForOpd(Category cat) {
        return generateDailyBillNumberForOpd(null, cat, null);
    }

    public String generateDailyBillNumberForOpd(Staff fromStaff) {
        return generateDailyBillNumberForOpd(null, null, fromStaff);
    }

    private BillNumber fetchLastBillNumber(Department department, BillType billType, BillClassType billClassType) {
        String sql = "SELECT b FROM "
                + " BillNumber b "
                + " where b.retired=false "
                + " and  b.billType=:bTp "
                + " and b.billClassType=:bcl "
                + " and b.department=:dep ";
        HashMap hm = new HashMap();
        hm.put("bTp", billType);
        hm.put("bcl", billClassType);
        hm.put("dep", department);
        BillNumber billNumber = billNumberFacade.findFirstByJpql(sql, hm);
        if (billNumber == null) {
            sql = "SELECT b FROM "
                    + " Bill b "
                    + " where b.retired=false "
                    + " and  b.billType=:bTp "
                    + " and b.billClassType=:bcl "
                    + " and b.department=:dep "
                    + " order by b.id desc ";
            hm = new HashMap();
            hm.put("bTp", BillType.StoreOrderApprove);
            hm.put("bcl", billClassType);
            hm.put("dep", department);
            Bill bill = billFacade.findFirstByJpql(sql, hm);
            if (bill != null) {
                String[] parts = splitByBillNumberDelimiter(bill.getDeptId());
                if (parts.length > 1) {
                    billNumber = new BillNumber();
                    billNumber.setBillType(billType);
                    billNumber.setBillClassType(billClassType);
                    billNumber.setDepartment(department);
                    billNumber.setLastBillNumber(Long.valueOf(parts[1]));
                    billNumberFacade.create(billNumber);
                    return billNumber;
                }
            }
        }
        if (billNumber == null) {
            billNumber = new BillNumber();
            billNumber.setBillType(billType);
            billNumber.setBillClassType(billClassType);
            billNumber.setDepartment(department);

            sql = "SELECT count(b) FROM Bill b "
                    + " where b.billType=:bTp "
                    + " and b.retired=false"
                    + " and b.deptId is not null "
                    + " and type(b)=:class"
                    + " and b.department=:dep ";
            hm = new HashMap();
            hm.put("bTp", billType);
            hm.put("dep", department);

            switch (billClassType) {
                case BilledBill:
                    hm.put("class", BilledBill.class);
                    break;
                case CancelledBill:
                    hm.put("class", CancelledBill.class);
                    break;
                case RefundBill:
                    hm.put("class", RefundBill.class);
                    break;
                case PreBill:
                    hm.put("class", PreBill.class);
                    break;
            }

            Long dd = getBillFacade().findAggregateLong(sql, hm, TemporalType.DATE);
            if (dd == null) {
                dd = 0L;
            }

            billNumber.setLastBillNumber(dd);

            billNumberFacade.create(billNumber);
        }

        return billNumber;

    }

    /**
     * Same as {@link #fetchLastBillNumber(Department, BillType, BillClassType)}
     * but keeps a separate serial per {@link AdmissionType}. Only used by the
     * new admission-type-aware {@code institutionBillNumberGenerator}
     * overload; the original 3-argument method above is untouched and keeps
     * driving all existing callers.
     */
    private BillNumber fetchLastBillNumber(Department department, BillType billType, BillClassType billClassType, AdmissionType admissionType) {
        String sql = "SELECT b FROM "
                + " BillNumber b "
                + " where b.retired=false "
                + " and  b.billType=:bTp "
                + " and b.billClassType=:bcl "
                + " and b.department=:dep "
                + " and b.admissionType=:admType ";
        HashMap hm = new HashMap();
        hm.put("bTp", billType);
        hm.put("bcl", billClassType);
        hm.put("dep", department);
        hm.put("admType", admissionType);
        BillNumber billNumber = billNumberFacade.findFirstByJpql(sql, hm);
        if (billNumber == null && billType == BillType.StoreOrderApprove) {
            sql = "SELECT b FROM "
                    + " Bill b "
                    + " where b.retired=false "
                    + " and  b.billType=:bTp "
                    + " and b.billClassType=:bcl "
                    + " and b.department=:dep "
                    + " order by b.id desc ";
            hm = new HashMap();
            hm.put("bTp", BillType.StoreOrderApprove);
            hm.put("bcl", billClassType);
            hm.put("dep", department);
            Bill bill = billFacade.findFirstByJpql(sql, hm);
            if (bill != null) {
                String[] parts = splitByBillNumberDelimiter(bill.getDeptId());
                if (parts.length > 1) {
                    billNumber = new BillNumber();
                    billNumber.setBillType(billType);
                    billNumber.setBillClassType(billClassType);
                    billNumber.setDepartment(department);
                    billNumber.setAdmissionType(admissionType);
                    billNumber.setLastBillNumber(Long.valueOf(parts[1]));
                    billNumberFacade.create(billNumber);
                    return billNumber;
                }
            }
        }
        if (billNumber == null) {
            billNumber = new BillNumber();
            billNumber.setBillType(billType);
            billNumber.setBillClassType(billClassType);
            billNumber.setDepartment(department);
            billNumber.setAdmissionType(admissionType);

            sql = "SELECT count(b) FROM Bill b "
                    + " where b.billType=:bTp "
                    + " and b.retired=false"
                    + " and b.deptId is not null "
                    + " and type(b)=:class"
                    + " and b.department=:dep "
                    + " and b.patientEncounter.admissionType=:admType ";
            hm = new HashMap();
            hm.put("bTp", billType);
            hm.put("dep", department);
            hm.put("admType", admissionType);

            switch (billClassType) {
                case BilledBill:
                    hm.put("class", BilledBill.class);
                    break;
                case CancelledBill:
                    hm.put("class", CancelledBill.class);
                    break;
                case RefundBill:
                    hm.put("class", RefundBill.class);
                    break;
                case PreBill:
                    hm.put("class", PreBill.class);
                    break;
            }

            Long dd = getBillFacade().findAggregateLong(sql, hm, TemporalType.DATE);
            if (dd == null) {
                dd = 0L;
            }

            billNumber.setLastBillNumber(dd);

            billNumberFacade.create(billNumber);
        }

        return billNumber;

    }

    private synchronized BillNumber fetchLastBillNumber(Institution institution, Department toDepartment, BillType billType, BillClassType billClassType) {
        String sql = "SELECT b FROM "
                + " BillNumber b "
                + " where b.retired=false "
                + " and b.billType=:bTp "
                + " and b.billClassType=:bcl"
                + " and b.institution=:ins "
                + " AND b.toDepartment=:tDep";
        HashMap hm = new HashMap();
        hm.put("bTp", billType);
        hm.put("bcl", billClassType);
        hm.put("ins", institution);
        hm.put("tDep", toDepartment);
        BillNumber billNumber = billNumberFacade.findFreshByJpql(sql, hm);
        if (billNumber == null) {
            billNumber = new BillNumber();
            billNumber.setBillType(billType);
            billNumber.setBillClassType(billClassType);
            billNumber.setInstitution(institution);
            billNumber.setToDepartment(toDepartment);
            sql = "SELECT count(b) FROM Bill b "
                    + " where b.billType=:bTp "
                    + " and b.retired=false"
                    + " and type(b)=:class"
                    + " and b.institution=:ins "
                    + " and b.toDepartment=:tDep";
            hm = new HashMap();
            hm.put("bTp", billType);
            hm.put("ins", institution);
            hm.put("tDep", toDepartment);

            switch (billClassType) {
                case BilledBill:
                    hm.put("class", BilledBill.class);
                    break;
                case CancelledBill:
                    hm.put("class", CancelledBill.class);
                    break;
                case RefundBill:
                    hm.put("class", RefundBill.class);
                    break;
                case PreBill:
                    hm.put("class", PreBill.class);
                    break;
            }
            Long dd = getBillFacade().findAggregateLong(sql, hm, TemporalType.DATE);
            if (dd == null) {
                dd = 0L;
            }
            billNumber.setLastBillNumber(dd);
            billNumberFacade.createAndFlush(billNumber);
        } else {
            Long newBillNumberLong = billNumber.getLastBillNumber();
            if (newBillNumberLong == null) {
                newBillNumberLong = 0L;
            }
            billNumber.setLastBillNumber(newBillNumberLong);
            billNumberFacade.editAndFlush(billNumber);
        }
        return billNumber;
    }

    private BillNumber fetchLastBillNumber(Institution institution, BillType billType, BillClassType billClassType) {
        String sql = "SELECT b FROM "
                + " BillNumber b "
                + " where b.retired=false "
                + " and b.billType=:bTp "
                + " and b.billClassType=:bcl"
                + " and b.institution=:ins "
                + " and b.toDepartment is null ";
        HashMap hm = new HashMap();
        hm.put("bTp", billType);
        hm.put("bcl", billClassType);
        hm.put("ins", institution);
        BillNumber billNumber = billNumberFacade.findFirstByJpql(sql, hm);

        if (billNumber == null && billType == BillType.StoreOrderApprove) {
            sql = "SELECT b FROM "
                    + " Bill b "
                    + " where b.retired=false "
                    + " and  b.billType=:bTp "
                    + " and b.billClassType=:bcl "
                    + " and b.institution=:ins "
                    + " order by b.id desc ";
            hm = new HashMap();
            hm.put("bTp", BillType.StoreOrderApprove);
            hm.put("bcl", billClassType);
            hm.put("ins", institution);
            Bill bill = billFacade.findFirstByJpql(sql, hm);

            if (bill != null) {
                String[] parts = splitByBillNumberDelimiter(bill.getInsId());
                if (parts.length > 1) {
                    billNumber = new BillNumber();
                    billNumber.setBillType(billType);
                    billNumber.setBillClassType(billClassType);
                    billNumber.setInstitution(institution);
                    billNumber.setLastBillNumber(Long.valueOf(parts[1]));
                    billNumberFacade.create(billNumber);
                    return billNumber;
                }
            }
        }
        if (billNumber == null) {
            billNumber = new BillNumber();
            billNumber.setBillType(billType);
            billNumber.setBillClassType(billClassType);
            billNumber.setInstitution(institution);

            sql = "SELECT count(b) FROM Bill b "
                    + " where b.billType=:bTp "
                    + " and b.retired=false"
                    + " and b.deptId is not null "
                    + " and type(b)=:class"
                    + " and b.institution=:ins "
                    + " and b.toDepartment is null  ";
            hm = new HashMap();
            hm.put("bTp", billType);
            hm.put("ins", institution);

            switch (billClassType) {
                case BilledBill:
                    hm.put("class", BilledBill.class);
                    break;
                case CancelledBill:
                    hm.put("class", CancelledBill.class);
                    break;
                case RefundBill:
                    hm.put("class", RefundBill.class);
                    break;
                case PreBill:
                    hm.put("class", PreBill.class);
                    break;
            }

            Long dd = getBillFacade().findAggregateLong(sql, hm, TemporalType.DATE);

            if (dd == null) {
                dd = 0L;
            }

            billNumber.setLastBillNumber(dd);

            billNumberFacade.create(billNumber);
        }

        return billNumber;

    }

    /**
     * Same as {@link #fetchLastBillNumber(Institution, BillType, BillClassType)}
     * but keeps a separate serial per {@link AdmissionType}. Only used by the
     * new admission-type-aware {@code institutionBillNumberGenerator}
     * overload; the original 3-argument method above is untouched and keeps
     * driving all existing callers.
     */
    private BillNumber fetchLastBillNumber(Institution institution, BillType billType, BillClassType billClassType, AdmissionType admissionType) {
        String sql = "SELECT b FROM "
                + " BillNumber b "
                + " where b.retired=false "
                + " and b.billType=:bTp "
                + " and b.billClassType=:bcl"
                + " and b.institution=:ins "
                + " and b.toDepartment is null "
                + " and b.admissionType=:admType ";
        HashMap hm = new HashMap();
        hm.put("bTp", billType);
        hm.put("bcl", billClassType);
        hm.put("ins", institution);
        hm.put("admType", admissionType);
        BillNumber billNumber = billNumberFacade.findFirstByJpql(sql, hm);

        if (billNumber == null && billType == BillType.StoreOrderApprove) {
            sql = "SELECT b FROM "
                    + " Bill b "
                    + " where b.retired=false "
                    + " and  b.billType=:bTp "
                    + " and b.billClassType=:bcl "
                    + " and b.institution=:ins "
                    + " order by b.id desc ";
            hm = new HashMap();
            hm.put("bTp", BillType.StoreOrderApprove);
            hm.put("bcl", billClassType);
            hm.put("ins", institution);
            Bill bill = billFacade.findFirstByJpql(sql, hm);

            if (bill != null) {
                String[] parts = splitByBillNumberDelimiter(bill.getInsId());
                if (parts.length > 1) {
                    billNumber = new BillNumber();
                    billNumber.setBillType(billType);
                    billNumber.setBillClassType(billClassType);
                    billNumber.setInstitution(institution);
                    billNumber.setAdmissionType(admissionType);
                    billNumber.setLastBillNumber(Long.valueOf(parts[1]));
                    billNumberFacade.create(billNumber);
                    return billNumber;
                }
            }
        }
        if (billNumber == null) {
            billNumber = new BillNumber();
            billNumber.setBillType(billType);
            billNumber.setBillClassType(billClassType);
            billNumber.setInstitution(institution);
            billNumber.setAdmissionType(admissionType);

            sql = "SELECT count(b) FROM Bill b "
                    + " where b.billType=:bTp "
                    + " and b.retired=false"
                    + " and b.deptId is not null "
                    + " and type(b)=:class"
                    + " and b.institution=:ins "
                    + " and b.toDepartment is null  "
                    + " and b.patientEncounter.admissionType=:admType ";
            hm = new HashMap();
            hm.put("bTp", billType);
            hm.put("ins", institution);
            hm.put("admType", admissionType);

            switch (billClassType) {
                case BilledBill:
                    hm.put("class", BilledBill.class);
                    break;
                case CancelledBill:
                    hm.put("class", CancelledBill.class);
                    break;
                case RefundBill:
                    hm.put("class", RefundBill.class);
                    break;
                case PreBill:
                    hm.put("class", PreBill.class);
                    break;
            }

            Long dd = getBillFacade().findAggregateLong(sql, hm, TemporalType.DATE);

            if (dd == null) {
                dd = 0L;
            }

            billNumber.setLastBillNumber(dd);

            billNumberFacade.create(billNumber);
        }

        return billNumber;

    }

    private BillNumber fetchLastBillNumber(Institution institution, BillType billType, BillClassType billClassType, Department department) {
        String sql = "SELECT b FROM "
                + " BillNumber b "
                + " where b.retired=false "
                + " and b.billType=:bTp "
                + " and b.billClassType=:bcl"
                + " and b.institution=:ins "
                + " and b.department=:dep ";
        HashMap hm = new HashMap();
        hm.put("bTp", billType);
        hm.put("bcl", billClassType);
        hm.put("ins", institution);
        hm.put("dep", department);
        BillNumber billNumber = billNumberFacade.findFirstByJpql(sql, hm);

        if (billNumber == null) {
            billNumber = new BillNumber();
            billNumber.setBillType(billType);
            billNumber.setBillClassType(billClassType);
            billNumber.setInstitution(institution);
            billNumber.setDepartment(department);

            sql = "SELECT count(b) FROM Bill b "
                    + " where b.billType=:bTp "
                    + " and b.retired=false "
                    + " and type(b)=:class "
                    + " and b.institution=:ins "
                    + " and b.department=:dep  ";
            hm = new HashMap();
            hm.put("bTp", billType);
            hm.put("ins", institution);
            hm.put("dep", department);

            switch (billClassType) {
                case BilledBill:
                    hm.put("class", BilledBill.class);
                    break;
                case CancelledBill:
                    hm.put("class", CancelledBill.class);
                    break;
                case RefundBill:
                    hm.put("class", RefundBill.class);
                    break;
                case PreBill:
                    hm.put("class", PreBill.class);
                    break;
            }

            Long dd = getBillFacade().findAggregateLong(sql, hm, TemporalType.DATE);

            if (dd == null) {
                dd = 0L;
            }

            billNumber.setLastBillNumber(dd);

            billNumberFacade.create(billNumber);
        }

        return billNumber;

    }

    private BillNumber fetchLastBillNumber(Institution institution, List<BillType> billTypes, BillClassType billClassType) {
        String sql = "SELECT b FROM "
                + " BillNumber b "
                + " where b.retired=false "
                + " and b.billClassType=:class "
                + " and b.institution=:ins "
                + " and b.billType is null ";
        HashMap hm = new HashMap();
        hm.put("class", billClassType);
        hm.put("ins", institution);
        BillNumber billNumber = billNumberFacade.findFirstByJpql(sql, hm);

        if (billNumber == null) {
            billNumber = new BillNumber();
            billNumber.setBillClassType(billClassType);
            billNumber.setInstitution(institution);
            HashMap m = new HashMap();

            sql = "SELECT count(b) FROM Bill b"
                    + "  where type(b)=:class "
                    + " and b.retired=false"
                    + " and b.institution=:ins "
                    + " and b.billType in :bt "
                    + " and b.createdAt is not null";

            hm.put("ins", institution);
            hm.put("bt", billTypes);

            switch (billClassType) {
                case BilledBill:
                    hm.put("class", BilledBill.class);
                    break;
                case CancelledBill:
                    hm.put("class", CancelledBill.class);
                    break;
                case RefundBill:
                    hm.put("class", RefundBill.class);
                    break;
                case PreBill:
                    hm.put("class", PreBill.class);
                    break;
            }

            Long dd = getBillFacade().findAggregateLong(sql, hm, TemporalType.DATE);

            if (dd == null) {
                dd = 0L;
            }

            billNumber.setLastBillNumber(dd);

            billNumberFacade.create(billNumber);
        }

        return billNumber;

    }

    private BillNumber fetchLastBillNumber(Institution institution, Department department, List<BillType> billTypes, BillClassType billClassType) {
        String sql = "SELECT b FROM "
                + " BillNumber b "
                + " where b.retired=false "
                + " and b.billClassType=:class "
                + " and b.institution=:ins "
                + " and b.department=:dep "
                + " and b.billType is null ";
        HashMap hm = new HashMap();
        hm.put("class", billClassType);
        hm.put("ins", institution);
        hm.put("dep", department);
        BillNumber billNumber = billNumberFacade.findFirstByJpql(sql, hm);

        if (billNumber == null) {
            billNumber = new BillNumber();
            billNumber.setBillClassType(billClassType);
            billNumber.setInstitution(institution);
            billNumber.setDepartment(department);
            HashMap m = new HashMap();

            sql = "SELECT count(b) FROM Bill b"
                    + "  where type(b)=:class "
                    + " and b.retired=false"
                    + " and b.institution=:ins "
                    + " and b.department=:dep "
                    + " and b.billType in :bt "
                    + " and b.createdAt is not null";

            hm.put("ins", institution);
            hm.put("bt", billTypes);
            hm.put("dep", department);

            switch (billClassType) {
                case BilledBill:
                    hm.put("class", BilledBill.class);
                    break;
                case CancelledBill:
                    hm.put("class", CancelledBill.class);
                    break;
                case RefundBill:
                    hm.put("class", RefundBill.class);
                    break;
                case PreBill:
                    hm.put("class", PreBill.class);
                    break;
            }

            Long dd = getBillFacade().findAggregateLong(sql, hm, TemporalType.DATE);

            if (dd == null) {
                dd = 0L;
            }

            billNumber.setLastBillNumber(dd);

            billNumberFacade.create(billNumber);
        }

        return billNumber;

    }

    public String departmentBillNumberGenerator(Department dep, Department toDept, BillType billType, BillClassType billClassType) {
        if (dep == null) {
            return "";
        }
        if (toDept == null) {
            return "";
        }

        String billSuffix = configOptionApplicationController.getLongTextValueByKey("Bill Number Sufix for " + billType, billType.getCode());
        String delimiter = getBillNumberDelimiter();

        boolean customFullBillNumberSuffix = configOptionApplicationController.getBooleanValueByKey("Enable Custom Full Bill Number Sufix");

        if (customFullBillNumberSuffix) {
            String template = "{{department_code}}" + delimiter + "{{to_department_code}}" + delimiter + billSuffix;
            String billSuffixTemplate = configOptionApplicationController.getLongTextValueByKey("Bill Number Sufix Template for " + billType, template);

            BillNumber billNumber = fetchLastBillNumber(dep, toDept, billType, billClassType);

            Long dd = billNumber.getLastBillNumber();

            String detpCode = dep.getDepartmentCode();
            String toDeptCode = toDept.getDepartmentCode();
            String insCode = dep.getInstitution().getInstitutionCode();

            String s = billSuffixTemplate.replace("{{department_code}}", detpCode)
                    .replace("{{to_department_code}}", toDeptCode)
                    .replace("{{ins_code}}", insCode);

            //        dd++;
            //
//        billNumber.setLastBillNumber(dd);
//        billNumberFacade.editAndFlush(billNumber);
            String result = s + dd;
            return result;
        } else {
            BillNumber billNumber = fetchLastBillNumber(dep, toDept, billType, billClassType);
            Long dd = billNumber.getLastBillNumber();
            String result = dep.getDepartmentCode() + toDept.getDepartmentCode() + delimiter + billSuffix + delimiter + dd;
            return result;
        }
    }

    public synchronized String generateBillNumber(Department fromDept, Department toDept, BillType billType, BillClassType billClassType) {
        String fromDeptCode = (fromDept == null) ? "" : fromDept.getCode();
        String toDeptCode = (toDept == null) ? "" : toDept.getCode();

        BillNumber billNumber = fetchLastBillNumber(fromDept, toDept, billType, billClassType);
        Long lastBillNumber = billNumber.getLastBillNumber() + 1;
        String delimiter = getBillNumberDelimiter();

        String result = fromDeptCode + toDeptCode + delimiter + lastBillNumber;

        billNumber.setLastBillNumber(lastBillNumber);
        billNumberFacade.edit(billNumber);

        return result;
    }

    public synchronized String generateBillNumber(Institution institution, BillType billType, BillClassType billClassType) {
        String insCode = (institution == null) ? "" : institution.getCode();
        BillNumber billNumber = fetchLastBillNumber(institution, billType, billClassType);
        Long lastBillNumber = billNumber.getLastBillNumber() + 1;
        String delimiter = getBillNumberDelimiter();
        String result = insCode + delimiter + lastBillNumber;

        billNumber.setLastBillNumber(lastBillNumber);
        billNumberFacade.edit(billNumber);
        return result;
    }

    public String departmentBillNumberGenerator(Institution ins, Department dep, BillType billType, BillClassType billClassType) {
        BillNumber billNumber = fetchLastBillNumber(ins, dep, billType, billClassType);
        Long dd = billNumber.getLastBillNumber();
        String delimiter = getBillNumberDelimiter();
        String result = dep.getDepartmentCode() + delimiter + ++dd;

        billNumber.setLastBillNumber(dd);
        billNumberFacade.edit(billNumber);
        return result;
    }

    /**
     * Same as {@link #departmentBillNumberGeneratorYearly(Department, BillTypeAtomic)}
     * but the counter is incremented and committed in its own transaction.
     * Callers already inside a container transaction would otherwise hold the
     * incremented counter uncommitted until their own transaction ends, and a
     * concurrent caller would read the old value and get a duplicate number (#24922).
     */
    @TransactionAttribute(TransactionAttributeType.REQUIRES_NEW)
    public String departmentBillNumberGeneratorYearlyInNewTransaction(Department dep, BillTypeAtomic billType) {
        return departmentBillNumberGeneratorYearly(dep, billType);
    }

    /** As above, with a suffix used when the bill type has no stored suffix (#25847). */
    @TransactionAttribute(TransactionAttributeType.REQUIRES_NEW)
    public String departmentBillNumberGeneratorYearlyInNewTransaction(Department dep, BillTypeAtomic billType, String suffixWhenBlank) {
        return departmentBillNumberGeneratorYearly(dep, billType, suffixWhenBlank);
    }

    /**
     * The counters below are incremented and committed in their own transaction,
     * for callers that run inside one container transaction (#17562). Inside the
     * caller's transaction the incremented counter would stay uncommitted until
     * that transaction ends, and a concurrent caller would read the old value and
     * get a duplicate number (#24922). A rollback of the caller may leave a gap in
     * the numbers; it never repeats one. Each one runs the method of the same name
     * without the suffix, unchanged.
     */
    @TransactionAttribute(TransactionAttributeType.REQUIRES_NEW)
    public String departmentBillNumberGeneratorYearlyByFromDepartmentAndToDepartmentInNewTransaction(Department dep, Department billingDepartment, BillTypeAtomic billType) {
        return departmentBillNumberGeneratorYearlyByFromDepartmentAndToDepartment(dep, billingDepartment, billType);
    }

    @TransactionAttribute(TransactionAttributeType.REQUIRES_NEW)
    public String departmentBillNumberGeneratorYearlyInNewTransaction(Department dep, List<BillTypeAtomic> billTypes) {
        return departmentBillNumberGeneratorYearly(dep, billTypes);
    }

    @TransactionAttribute(TransactionAttributeType.REQUIRES_NEW)
    public String departmentBillNumberGeneratorInNewTransaction(Department dep, Department toDept, BillType billType, BillClassType billClassType) {
        return departmentBillNumberGenerator(dep, toDept, billType, billClassType);
    }

    @TransactionAttribute(TransactionAttributeType.REQUIRES_NEW)
    public String institutionBillNumberGeneratorInNewTransaction(Institution institution, Department toDepartment, BillType billType, BillClassType billClassType, BillNumberSuffix billNumberSuffix) {
        return institutionBillNumberGenerator(institution, toDepartment, billType, billClassType, billNumberSuffix);
    }

    @TransactionAttribute(TransactionAttributeType.REQUIRES_NEW)
    public String departmentBatchBillNumberGeneratorYearlyForInpatientAndOpdServicesInNewTransaction(Department dep, List<BillTypeAtomic> billTypes) {
        return departmentBatchBillNumberGeneratorYearlyForInpatientAndOpdServices(dep, billTypes);
    }

    /**
     * Number for a credit company claim (#25847). Always its own counter per
     * institution, department, year and bill type, whatever the "Bill Number
     * Generation Strategy" options say, so claims never use up bill serials.
     * Format and suffix rule are as in departmentBillNumberGeneratorYearly.
     */
    @TransactionAttribute(TransactionAttributeType.REQUIRES_NEW)
    public String departmentClaimNumberGeneratorYearlyInNewTransaction(Department dep, BillTypeAtomic billType, String suffixWhenBlank) {
        if (dep == null || dep.getInstitution() == null) {
            return "";
        }
        String billSuffix = configOptionApplicationController.getLongTextValueByKey("Bill Number Suffix for " + billType, "");
        if (billSuffix == null || billSuffix.trim().isEmpty()) {
            billSuffix = suffixWhenBlank;
        }
        BillNumber billNumber = fetchLastBillNumberForYear(dep.getInstitution(), dep, billType);
        Long dd = billNumber.getLastBillNumber() + 1;
        billNumber.setLastBillNumber(dd);
        billNumberFacade.edit(billNumber);

        StringBuilder result = new StringBuilder();
        if (configOptionApplicationController.getBooleanValueByKey("Add the Institution Code to the Bill Number Generator", true)) {
            result.append(dep.getInstitution().getInstitutionCode());
        }
        result.append(dep.getDepartmentCode());
        result.append(getBillNumberDelimiter());
        result.append(billSuffix);
        int year = (billNumber.getBillYear() != null ? billNumber.getBillYear() : Calendar.getInstance().get(Calendar.YEAR)) % 100;
        result.append(getBillNumberDelimiter());
        result.append(String.format("%02d", year));
        result.append(getBillNumberDelimiter());
        result.append(formatSerialNumber(dd));
        return result.toString();
    }

    @TransactionAttribute(TransactionAttributeType.REQUIRES_NEW)
    public String departmentBillNumberGeneratorInNewTransaction(Department dep, BillType billType, BillClassType billClassType, BillNumberSuffix billNumberSuffix) {
        return departmentBillNumberGenerator(dep, billType, billClassType, billNumberSuffix);
    }

    /**
     * Inward final bill number without a department code, from ONE counter
     * shared by all admitting departments: "INWFINAL/serial". The counter row
     * has no department, institution or toDepartment. On first use it starts
     * at the highest per-department INWFINAL counter, so no printed number
     * repeats. The caller adds the version suffix.
     */
    @TransactionAttribute(TransactionAttributeType.REQUIRES_NEW)
    public synchronized String sharedInwardFinalBillNumberGeneratorInNewTransaction() {
        String sql = "SELECT b FROM BillNumber b where b.retired=false"
                + " and b.billType=:bTp and b.billClassType=:bcl and b.billTypeAtomic=:bta"
                + " and b.department is null and b.institution is null and b.toDepartment is null";
        HashMap<String, Object> hm = new HashMap<>();
        hm.put("bTp", BillType.InwardFinalBill);
        hm.put("bcl", BillClassType.BilledBill);
        hm.put("bta", BillTypeAtomic.INWARD_FINAL_BILL);
        BillNumber billNumber = billNumberFacade.findFreshByJpql(sql, hm);
        if (billNumber == null) {
            billNumber = new BillNumber();
            billNumber.setBillType(BillType.InwardFinalBill);
            billNumber.setBillClassType(BillClassType.BilledBill);
            billNumber.setBillTypeAtomic(BillTypeAtomic.INWARD_FINAL_BILL);
            String seedSql = "SELECT b.lastBillNumber FROM BillNumber b where b.retired=false"
                    + " and b.billType=:bTp and b.billClassType=:bcl and b.department is not null";
            HashMap<String, Object> sm = new HashMap<>();
            sm.put("bTp", BillType.InwardFinalBill);
            sm.put("bcl", BillClassType.BilledBill);
            List<?> existing = billNumberFacade.findLightsByJpqlStrict(seedSql, sm);
            List<Long> values = new ArrayList<>();
            if (existing != null) {
                for (Object o : existing) {
                    values.add((Long) o);
                }
            }
            billNumber.setLastBillNumber(seedForSharedInwardFinalCounter(values));
            billNumberFacade.createAndFlush(billNumber);
        }
        long next = (billNumber.getLastBillNumber() == null ? 0L : billNumber.getLastBillNumber()) + 1;
        billNumber.setLastBillNumber(next);
        billNumberFacade.editAndFlush(billNumber);
        return formatSharedInwardFinalBillNumber(next, getBillNumberDelimiter());
    }

    /** Highest of the given per-department counters; 0 when none. */
    static long seedForSharedInwardFinalCounter(List<Long> departmentCounters) {
        long max = 0L;
        if (departmentCounters != null) {
            for (Long v : departmentCounters) {
                if (v != null && v > max) {
                    max = v;
                }
            }
        }
        return max;
    }

    /** "INWFINAL" + delimiter + serial, no department code. */
    static String formatSharedInwardFinalBillNumber(long serial, String delimiter) {
        return BillNumberSuffix.INWFINAL + delimiter + serial;
    }

    @TransactionAttribute(TransactionAttributeType.REQUIRES_NEW)
    public String institutionBillNumberGeneratorInNewTransaction(Institution ins, BillType billType, BillClassType billClassType, BillNumberSuffix billNumberSuffix) {
        return institutionBillNumberGenerator(ins, billType, billClassType, billNumberSuffix);
    }

    @TransactionAttribute(TransactionAttributeType.REQUIRES_NEW)
    public String institutionBillNumberGeneratorInNewTransaction(Department dep, BillType billType, BillClassType billClassType, BillNumberSuffix billNumberSuffix) {
        return institutionBillNumberGenerator(dep, billType, billClassType, billNumberSuffix);
    }

    public String departmentBillNumberGeneratorYearly(Department dep, BillTypeAtomic billType) {
        return departmentBillNumberGeneratorYearly(dep, billType, "");
    }

    /**
     * @param suffixWhenBlank used when "Bill Number Suffix for &lt;billType&gt;" is blank, so a
     * bill type can stay distinct from others that share its serial pattern. A stored value
     * always wins.
     */
    public String departmentBillNumberGeneratorYearly(Department dep, BillTypeAtomic billType, String suffixWhenBlank) {
        return departmentBillNumberGeneratorYearly(dep, billType, suffixWhenBlank, false);
    }

    /**
     * @param delimiterAfterInstitutionCode when true, the delimiter goes between the
     * institution code and the department code (RO/OPD/OBB/26/serial). The old format
     * (false) joins them without a delimiter.
     */
    public String departmentBillNumberGeneratorYearly(Department dep, BillTypeAtomic billType, String suffixWhenBlank, boolean delimiterAfterInstitutionCode) {
        if (dep == null) {
            return "";
        }
        if (dep.getInstitution() == null) {
            return "";
        }
        BillNumber billNumber;
        String billSuffix = configOptionApplicationController.getLongTextValueByKey("Bill Number Suffix for " + billType, "");
        if (billSuffix == null || billSuffix.trim().isEmpty()) {
            billSuffix = suffixWhenBlank;
        }
        boolean commonBillNumberForAllDepartmentsInstitutionsBillTypeAtomic
                = configOptionApplicationController.getBooleanValueByKey("Bill Number Generation Strategy - Common Bill Number for All Departments, Institutions and Bill Types", false);
        boolean separateBillNumberForAllDepartmentsInstitutionsBillTypeAtomic
                = configOptionApplicationController.getBooleanValueByKey("Bill Number Generation Strategy - Separate Bill Number for All Departments, Institutions and Bill Types", false);
        boolean separateBillNumberForInstitutionsOnly
                = configOptionApplicationController.getBooleanValueByKey("Bill Number Generation Strategy - Separate Bill Number for Institutions Only", false);
        boolean separateBillNumberForDepartmentsOnly
                = configOptionApplicationController.getBooleanValueByKey("Bill Number Generation Strategy - Separate Bill Number for Departments Only", false);
        boolean separateBillNumberForBillTypesOnly
                = configOptionApplicationController.getBooleanValueByKey("Bill Number Generation Strategy - Separate Bill Number for Bill Types Only", false);

        if (commonBillNumberForAllDepartmentsInstitutionsBillTypeAtomic) {
            billNumber = fetchLastBillNumberForYear(dep.getInstitution(), null, (BillTypeAtomic) null);
        } else if (separateBillNumberForAllDepartmentsInstitutionsBillTypeAtomic) {
            billNumber = fetchLastBillNumberForYear(dep.getInstitution(), dep, billType);
        } else if (separateBillNumberForInstitutionsOnly) {
            billNumber = fetchLastBillNumberForYear(dep.getInstitution(), null, billType);
        } else if (separateBillNumberForDepartmentsOnly) {
            billNumber = fetchLastBillNumberForYear(null, dep, billType);
        } else if (separateBillNumberForBillTypesOnly) {
            billNumber = fetchLastBillNumberForYear(null, null, billType);
        } else {
            billNumber = fetchLastBillNumberForYear(dep.getInstitution());
        }

        // Get the last bill number
        Long dd = billNumber.getLastBillNumber();
        // Increment the bill number
        dd = dd + 1;

        // Set the updated bill number in the BillNumber entity
        billNumber.setLastBillNumber(dd);

        // Update the BillNumber entity in the database
        billNumberFacade.edit(billNumber);

        // Generate the bill number string
        StringBuilder result = new StringBuilder();

        // Append institution code
        if (configOptionApplicationController.getBooleanValueByKey("Add the Institution Code to the Bill Number Generator", true)) {
            result.append(dep.getInstitution().getInstitutionCode());
            if (delimiterAfterInstitutionCode) {
                result.append(getBillNumberDelimiter());
            }
        }

        // Append department code
        result.append(delimiterAfterInstitutionCode ? departmentCodeOrIdFallback(dep) : dep.getDepartmentCode());
        result.append(getBillNumberDelimiter());
        if (!delimiterAfterInstitutionCode) {
            result.append(billSuffix);
        } else if (!billSuffix.isEmpty()) {
            result.append(billSuffix);
            result.append(getBillNumberDelimiter());
        }

        // Append current year (last two digits)
        int year = Calendar.getInstance().get(Calendar.YEAR) % 100; // Get last two digits of year
        if (!delimiterAfterInstitutionCode) {
            result.append(getBillNumberDelimiter());
        }
        result.append(String.format("%02d", year)); // Ensure year is always two digits

        // Append formatted 6-digit bill number
        result.append(getBillNumberDelimiter());
        result.append(formatSerialNumber(dd)); // Ensure bill number is always six digits

        // Return the formatted bill number
        return result.toString();
    }

    public String institutionBillNumberGeneratorYearly(Institution ins, BillTypeAtomic billType) {
        if (ins == null) {
            return "";
        }
        Long dd = fetchNextSerialForYearInstitutionYearlyOnly(ins, billType);

        String billSuffix = configOptionApplicationController.getLongTextValueByKey("Bill Number Suffix for " + billType, "");
        if (billSuffix == null || billSuffix.trim().isEmpty()) {
            billSuffix = "";
        }

        StringBuilder result = new StringBuilder();
        if (configOptionApplicationController.getBooleanValueByKey("Add the Institution Code to the Bill Number Generator", true)) {
            result.append(ins.getInstitutionCode());
            result.append(getBillNumberDelimiter());
        }
        result.append(billSuffix);
        int year = Calendar.getInstance().get(Calendar.YEAR) % 100;
        result.append(getBillNumberDelimiter());
        result.append(String.format("%02d", year));
        result.append(getBillNumberDelimiter());
        result.append(formatSerialNumber(dd));
        return result.toString();
    }

    public String institutionBillNumberGeneratorYearly(Institution ins, BillTypeAtomic billType, AdmissionType admissionType) {
        if (ins == null) {
            return "";
        }
        Long dd = fetchNextSerialForYearInstitutionYearlyOnly(ins, billType, admissionType);

        String billSuffix = configOptionApplicationController.getLongTextValueByKey("Bill Number Suffix for " + billType, "");
        if (billSuffix == null || billSuffix.trim().isEmpty()) {
            billSuffix = "";
        }

        StringBuilder result = new StringBuilder();
        if (configOptionApplicationController.getBooleanValueByKey("Add the Institution Code to the Bill Number Generator", true)) {
            result.append(ins.getInstitutionCode());
            result.append(getBillNumberDelimiter());
        }
        result.append(billSuffix);
        result.append(getBillNumberDelimiter());
        result.append(admissionType.getCode());
        int year = Calendar.getInstance().get(Calendar.YEAR) % 100;
        result.append(getBillNumberDelimiter());
        result.append(String.format("%02d", year));
        result.append(getBillNumberDelimiter());
        result.append(formatSerialNumber(dd));
        return result.toString();
    }

    public String departmentBillNumberGeneratorYearly(Department dep, BillTypeAtomic billType, AdmissionType admissionType) {
        if (dep == null || dep.getInstitution() == null) {
            return "";
        }
        Long dd = fetchNextSerialForYear(dep, billType, admissionType);

        String billSuffix = configOptionApplicationController.getLongTextValueByKey("Bill Number Suffix for " + billType, "");
        if (billSuffix == null || billSuffix.trim().isEmpty()) {
            billSuffix = "";
        }

        StringBuilder result = new StringBuilder();
        if (configOptionApplicationController.getBooleanValueByKey("Add the Institution Code to the Bill Number Generator", true)) {
            result.append(dep.getInstitution().getInstitutionCode());
        }
        result.append(dep.getDepartmentCode());
        result.append(getBillNumberDelimiter());
        result.append(billSuffix);
        result.append(getBillNumberDelimiter());
        result.append(admissionType.getCode());
        int year = Calendar.getInstance().get(Calendar.YEAR) % 100;
        result.append(getBillNumberDelimiter());
        result.append(String.format("%02d", year));
        result.append(getBillNumberDelimiter());
        result.append(formatSerialNumber(dd));
        return result.toString();
    }

    /**
     * Department-level number for inward deposits, payments and post-final
     * payments, and for their cancellations and refunds (issue #23986).
     *
     * <p>With "Inward Payment Bill Numbers - Omit Year" and "Inward Payment
     * Bill Numbers - Omit Admission Type Code" both off, this returns exactly
     * what {@link #departmentBillNumberGeneratorYearly(Department, BillTypeAtomic)}
     * returns, or, when "Unique Serial Per Admission Type for Inward Payments"
     * is on,
     * {@link #departmentBillNumberGeneratorYearly(Department, BillTypeAtomic, AdmissionType)}.
     * Otherwise the number is
     * {@code [institution code]<department code>/<suffix>[/<admission type code>][/<yy>]/<serial>},
     * counted per department and bill type, and also per admission type when
     * its code is kept. Without the year the serial never restarts, so no
     * number is issued twice.</p>
     */
    public String departmentInwardPaymentBillNumberGenerator(Department dep, BillTypeAtomic billType, AdmissionType admissionType) {
        if (dep == null || dep.getInstitution() == null) {
            return "";
        }
        boolean perAdmissionType = isUniqueSerialPerAdmissionTypeForInwardPayments(admissionType);
        boolean omitYear = configOptionApplicationController.getBooleanValueByKey("Inward Payment Bill Numbers - Omit Year", false);
        boolean omitAdmissionTypeCode = configOptionApplicationController.getBooleanValueByKey("Inward Payment Bill Numbers - Omit Admission Type Code", false);
        if (!omitYear && !perAdmissionType) {
            return departmentBillNumberGeneratorYearly(dep, billType);
        }
        if (!omitYear && !omitAdmissionTypeCode) {
            return departmentBillNumberGeneratorYearly(dep, billType, admissionType);
        }
        AdmissionType serialAdmissionType = perAdmissionType && !omitAdmissionTypeCode ? admissionType : null;
        Long serial = fetchNextInwardPaymentSerial(dep, billType, serialAdmissionType, omitYear);

        StringBuilder result = new StringBuilder();
        if (configOptionApplicationController.getBooleanValueByKey("Add the Institution Code to the Bill Number Generator", true)) {
            result.append(dep.getInstitution().getInstitutionCode());
        }
        result.append(dep.getDepartmentCode());
        result.append(getBillNumberDelimiter());
        result.append(inwardPaymentBillNumberTail(billType, serialAdmissionType, omitYear, serial));
        return result.toString();
    }

    /**
     * Institution-level counterpart of
     * {@link #departmentInwardPaymentBillNumberGenerator(Department, BillTypeAtomic, AdmissionType)}:
     * {@code [institution code/]<suffix>[/<admission type code>][/<yy>]/<serial>}.
     */
    public String institutionInwardPaymentBillNumberGenerator(Institution ins, BillTypeAtomic billType, AdmissionType admissionType) {
        if (ins == null) {
            return "";
        }
        boolean perAdmissionType = isUniqueSerialPerAdmissionTypeForInwardPayments(admissionType);
        boolean omitYear = configOptionApplicationController.getBooleanValueByKey("Inward Payment Bill Numbers - Omit Year", false);
        boolean omitAdmissionTypeCode = configOptionApplicationController.getBooleanValueByKey("Inward Payment Bill Numbers - Omit Admission Type Code", false);
        if (!omitYear && !perAdmissionType) {
            return institutionBillNumberGeneratorYearly(ins, billType);
        }
        if (!omitYear && !omitAdmissionTypeCode) {
            return institutionBillNumberGeneratorYearly(ins, billType, admissionType);
        }
        AdmissionType serialAdmissionType = perAdmissionType && !omitAdmissionTypeCode ? admissionType : null;
        Long serial = fetchNextInwardPaymentSerial(ins, billType, serialAdmissionType, omitYear);

        StringBuilder result = new StringBuilder();
        if (configOptionApplicationController.getBooleanValueByKey("Add the Institution Code to the Bill Number Generator", true)) {
            result.append(ins.getInstitutionCode());
            result.append(getBillNumberDelimiter());
        }
        result.append(inwardPaymentBillNumberTail(billType, serialAdmissionType, omitYear, serial));
        return result.toString();
    }

    private boolean isUniqueSerialPerAdmissionTypeForInwardPayments(AdmissionType admissionType) {
        return admissionType != null
                && configOptionApplicationController.getBooleanValueByKey(
                        "Bill Number Generation Strategy - Unique Serial Per Admission Type for Inward Payments", false);
    }

    // "<suffix>[/<admission type code>][/<yy>]/<serial>"
    private String inwardPaymentBillNumberTail(BillTypeAtomic billType, AdmissionType admissionType, boolean omitYear, Long serial) {
        String billSuffix = configOptionApplicationController.getLongTextValueByKey("Bill Number Suffix for " + billType, "");
        if (billSuffix == null || billSuffix.trim().isEmpty()) {
            billSuffix = "";
        }
        String delimiter = getBillNumberDelimiter();
        StringBuilder tail = new StringBuilder(billSuffix);
        if (admissionType != null) {
            tail.append(delimiter).append(admissionType.getCode());
        }
        if (!omitYear) {
            int year = Calendar.getInstance().get(Calendar.YEAR) % 100;
            tail.append(delimiter).append(String.format("%02d", year));
        }
        tail.append(delimiter).append(formatSerialNumber(serial));
        return tail.toString();
    }

    public String departmentRequestNumberGeneratorYearly(Department dep, RequestType requestType ) {
        if (dep == null) {
            return "";
        }
        if (dep.getInstitution() == null) {
            return "";
        }
        if (requestType == null) {
            return "";
        }
        
        BillNumber billNumber;
        
        billNumber = fetchLastRequestNumberForYear(dep.getInstitution(), dep, requestType);
        
        
        // Get the last bill number
        Long dd = billNumber.getLastBillNumber();
        // Increment the bill number
        dd = dd + 1;

        // Set the updated bill number in the BillNumber entity
        billNumber.setLastBillNumber(dd);

        // Update the BillNumber entity in the database
        billNumberFacade.edit(billNumber);

        // Generate the Request number string
        StringBuilder result = new StringBuilder();
        
        
        result.append("REQ");
        result.append(getBillNumberDelimiter());

        // Append institution code
        if (configOptionApplicationController.getBooleanValueByKey("Add the Institution Code to the Request Number Generator", true)) {
            result.append(dep.getInstitution().getInstitutionCode());
            result.append(getBillNumberDelimiter());
        }

        // Append department code
        result.append(dep.getDepartmentCode());
        result.append(getBillNumberDelimiter());
        
        // Append RequestType code
        result.append(requestType.getCode());
        result.append(getBillNumberDelimiter());
        
        // Append current year (last two digits)
        int year = Calendar.getInstance().get(Calendar.YEAR) % 100; // Get last two digits of year
        result.append(String.format("%02d", year)); // Ensure year is always two digits
        result.append(getBillNumberDelimiter());
        
        // Append formatted 6-digit bill number
        result.append(formatSerialNumber(dd)); // Ensure bill number is always six digits

        // Return the formatted bill number
        return result.toString();
    }

    public String departmentBillNumberGeneratorYearlyWithPrefixDeptInsYearCount(Department dep, BillTypeAtomic billType) {
        if (dep == null) {
            return "";
        }
        if (dep.getInstitution() == null) {
            return "";
        }
        BillNumber billNumber;
        String billSuffix = configOptionApplicationController.getLongTextValueByKey("Bill Number Suffix for " + billType, "");
        if (billSuffix == null || billSuffix.trim().isEmpty()) {
            billSuffix = "";
        }
        billNumber = fetchLastBillNumberForYear(dep.getInstitution(), dep, billType);
        // Get the last bill number
        Long dd = billNumber.getLastBillNumber();
        // Increment the bill number
        dd = dd + 1;
        // Set the updated bill number in the BillNumber entity
        billNumber.setLastBillNumber(dd);
        // Update the BillNumber entity in the database
        billNumberFacade.edit(billNumber);
        // Generate the bill number string - Format: PREFIX{delimiter}INSTITUTION_CODE{delimiter}DEPARTMENT_CODE{delimiter}YEAR{delimiter}YEARLY_NUMBER
        StringBuilder result = new StringBuilder();
        // Append bill suffix as prefix
        result.append(billSuffix);
        result.append(getBillNumberDelimiter());
        // Append department code
        result.append(dep.getDepartmentCode());
        result.append(getBillNumberDelimiter());
        // Append institution code
        result.append(dep.getInstitution().getInstitutionCode());
        result.append(getBillNumberDelimiter());
        // Append current year (last two digits)
        int year = Calendar.getInstance().get(Calendar.YEAR) % 100; // Get last two digits of year
        result.append(String.format("%02d", year)); // Ensure year is always two digits
        result.append(getBillNumberDelimiter());
        // Append formatted 6-digit bill number
        result.append(formatSerialNumber(dd)); // Ensure bill number is always six digits
        // Return the formatted bill number
        return result.toString();
    }

    public String departmentBillNumberGeneratorYearlyWithPrefixInsDeptYearCount(Department dep, BillTypeAtomic billType) {
        if (dep == null) {
            return "";
        }
        if (dep.getInstitution() == null) {
            return "";
        }
        BillNumber billNumber;
        String billSuffix = configOptionApplicationController.getLongTextValueByKey("Bill Number Suffix for " + billType, "");
        if (billSuffix == null || billSuffix.trim().isEmpty()) {
            billSuffix = "";
        }
        billNumber = fetchLastBillNumberForYear(dep.getInstitution(), dep, billType);
        // Get the last bill number
        Long dd = billNumber.getLastBillNumber();
        // Increment the bill number
        dd = dd + 1;
        // Set the updated bill number in the BillNumber entity
        billNumber.setLastBillNumber(dd);
        // Update the BillNumber entity in the database
        billNumberFacade.edit(billNumber);
        // Generate the bill number string - Format: PREFIX{delimiter}INSTITUTION_CODE{delimiter}DEPARTMENT_CODE{delimiter}YEAR{delimiter}YEARLY_NUMBER
        StringBuilder result = new StringBuilder();
        // Append bill suffix as prefix
        result.append(billSuffix);
        result.append(getBillNumberDelimiter());
        // Append institution code
        result.append(dep.getInstitution().getInstitutionCode());
        result.append(getBillNumberDelimiter());
        // Append department code
        result.append(dep.getDepartmentCode());
        result.append(getBillNumberDelimiter());
        // Append current year (last two digits)
        int year = Calendar.getInstance().get(Calendar.YEAR) % 100; // Get last two digits of year
        result.append(String.format("%02d", year)); // Ensure year is always two digits
        result.append(getBillNumberDelimiter());
        // Append formatted 6-digit bill number
        result.append(formatSerialNumber(dd)); // Ensure bill number is always six digits
        // Return the formatted bill number
        return result.toString();
    }

    @Deprecated // This method uses existing logic. Use departmentBillNumberGeneratorYearlyWithPrefixInsYearCountInstitutionWide for true institution-wide counting
    public String departmentBillNumberGeneratorYearlyWithPrefixInsYearCount(Department dep, BillTypeAtomic billType) {
        if (dep == null) {
            return "";
        }
        if (dep.getInstitution() == null) {
            return "";
        }
        BillNumber billNumber;
        String billSuffix = configOptionApplicationController.getLongTextValueByKey("Bill Number Suffix for " + billType, "");
        if (billSuffix == null || billSuffix.trim().isEmpty()) {
            billSuffix = "";
        }
        billNumber = fetchLastBillNumberForYear(dep.getInstitution(), null, billType);
        // Get the last bill number
        Long dd = billNumber.getLastBillNumber();
        // Increment the bill number
        dd = dd + 1;
        // Set the updated bill number in the BillNumber entity
        billNumber.setLastBillNumber(dd);
        // Update the BillNumber entity in the database
        billNumberFacade.edit(billNumber);
        // Generate the bill number string - Format: PREFIX{delimiter}INSTITUTION_CODE{delimiter}YEAR{delimiter}YEARLY_NUMBER
        StringBuilder result = new StringBuilder();
        // Append bill suffix as prefix
        result.append(billSuffix);
        result.append(getBillNumberDelimiter());
        // Append institution code
        result.append(dep.getInstitution().getInstitutionCode());
        result.append(getBillNumberDelimiter());
        // Append current year (last two digits)
        int year = Calendar.getInstance().get(Calendar.YEAR) % 100; // Get last two digits of year
        result.append(String.format("%02d", year)); // Ensure year is always two digits
        result.append(getBillNumberDelimiter());
        // Append formatted 6-digit bill number
        result.append(formatSerialNumber(dd)); // Ensure bill number is always six digits
        // Return the formatted bill number
        return result.toString();
    }

    @Deprecated // This method uses existing logic. Use institutionBillNumberGeneratorYearlyWithPrefixInsYearCountInstitutionWide for true institution-wide counting
    public String institutionBillNumberGeneratorYearlyWithPrefixInsYearCount(Department dep, BillTypeAtomic billType) {
        if (dep == null) {
            return "";
        }
        if (dep.getInstitution() == null) {
            return "";
        }
        BillNumber billNumber;
        String billSuffix = configOptionApplicationController.getLongTextValueByKey("Bill Number Suffix for " + billType, "");
        if (billSuffix == null || billSuffix.trim().isEmpty()) {
            billSuffix = "";
        }
        billNumber = fetchLastBillNumberForYear(dep.getInstitution(), null, billType);
        // Get the last bill number
        Long dd = billNumber.getLastBillNumber();
        // Increment the bill number
        dd = dd + 1;
        // Set the updated bill number in the BillNumber entity
        billNumber.setLastBillNumber(dd);
        // Update the BillNumber entity in the database
        billNumberFacade.edit(billNumber);
        // Generate the bill number string - Format: PREFIX{delimiter}INSTITUTION_CODE{delimiter}YEAR{delimiter}YEARLY_NUMBER
        StringBuilder result = new StringBuilder();
        // Append bill suffix as prefix
        result.append(billSuffix);
        // Append institution code
        result.append(dep.getInstitution().getInstitutionCode());
        // Append current year (last two digits)
        int year = Calendar.getInstance().get(Calendar.YEAR) % 100; // Get last two digits of year
        result.append(String.format("%02d", year)); // Ensure year is always two digits
        // Append formatted 6-digit bill number
        result.append(formatSerialNumber(dd)); // Ensure bill number is always six digits
        // Return the formatted bill number
        return result.toString();
    }

    public BillNumber fetchLastBillNumberForYearInstitutionOnly(Institution institution, BillTypeAtomic billType) {
        String lockKey = getLockKey(institution, null, billType);
        ReentrantLock lock = lockMap.computeIfAbsent(lockKey, k -> new ReentrantLock());
        lock.lock();
        try {
            return fetchLastBillNumberSynchronizedInstitutionOnly(institution, billType);
        } finally {
            lock.unlock();
        }
    }

    private BillNumber fetchLastBillNumberSynchronizedInstitutionOnly(Institution institution, BillTypeAtomic billType) {
        int currentYear = Calendar.getInstance().get(Calendar.YEAR);

        // Find existing BillNumber for institution only (ignoring department)
        String sql = "SELECT b FROM "
                + " BillNumber b "
                + " where b.retired=false "
                + " and b.billTypeAtomic=:bTp "
                + " and b.institution=:ins "
                + " and b.toDepartment is null "
                + " AND b.billYear=:yr";
        HashMap<String, Object> hm = new HashMap<>();
        hm.put("bTp", billType);
        hm.put("ins", institution);
        hm.put("yr", currentYear);

        BillNumber billNumber = billNumberFacade.findFreshByJpql(sql, hm);

        if (billNumber == null) {
            // Create new BillNumber for institution-only counting
            billNumber = new BillNumber();
            billNumber.setBillTypeAtomic(billType);
            billNumber.setInstitution(institution);
            billNumber.setToDepartment(null); // This is institution-only counting
            billNumber.setBillYear(currentYear);

            // Count ALL bills for this institution and bill type, regardless of department
            sql = "SELECT count(b) FROM Bill b "
                    + " where b.billTypeAtomic=:bTp "
                    + " and b.retired=false"
                    + " and b.institution=:ins "
                    + " AND b.billDate BETWEEN :startOfYear AND :endOfYear";

            Calendar startOfYear = Calendar.getInstance();
            startOfYear.set(Calendar.DAY_OF_YEAR, 1);
            Calendar endOfYear = Calendar.getInstance();
            endOfYear.set(Calendar.MONTH, 11);  // December
            endOfYear.set(Calendar.DAY_OF_MONTH, 31);

            hm = new HashMap<>();
            hm.put("bTp", billType);
            hm.put("ins", institution);
            hm.put("startOfYear", startOfYear.getTime());
            hm.put("endOfYear", endOfYear.getTime());

            Long dd = getBillFacade().findAggregateLong(sql, hm, TemporalType.DATE);
            if (dd == null) {
                dd = 0L;
            }
            billNumber.setLastBillNumber(dd);
            billNumberFacade.createAndFlush(billNumber);
        } else {
            Long newBillNumberLong = billNumber.getLastBillNumber();
            if (newBillNumberLong == null) {
                newBillNumberLong = 0L;
            }
            billNumber.setLastBillNumber(newBillNumberLong);
            billNumberFacade.editAndFlush(billNumber);
        }

        return billNumber;
    }

    public String departmentBillNumberGeneratorYearlyWithPrefixInsYearCountInstitutionWide(Department dep, BillTypeAtomic billType) {
        if (dep == null) {
            return "";
        }
        if (dep.getInstitution() == null) {
            return "";
        }
        BillNumber billNumber;
        String billSuffix = configOptionApplicationController.getLongTextValueByKey("Bill Number Suffix for " + billType, "");
        if (billSuffix == null || billSuffix.trim().isEmpty()) {
            billSuffix = "";
        }
        // Use true institution-wide counting - count all bills for this institution regardless of department
        billNumber = fetchLastBillNumberForYearInstitutionOnly(dep.getInstitution(), billType);
        // Get the last bill number
        Long dd = billNumber.getLastBillNumber();
        // Increment the bill number
        dd = dd + 1;
        // Set the updated bill number in the BillNumber entity
        billNumber.setLastBillNumber(dd);
        // Update the BillNumber entity in the database
        billNumberFacade.edit(billNumber);
        // Generate the bill number string - Format: PREFIX{delimiter}INSTITUTION_CODE{delimiter}YEAR{delimiter}YEARLY_NUMBER
        StringBuilder result = new StringBuilder();
        // Append bill suffix as prefix
        result.append(billSuffix);
        result.append(getBillNumberDelimiter());
        // Append institution code
        result.append(dep.getInstitution().getInstitutionCode());
        result.append(getBillNumberDelimiter());
        // Append current year (last two digits)
        int year = Calendar.getInstance().get(Calendar.YEAR) % 100; // Get last two digits of year
        result.append(String.format("%02d", year)); // Ensure year is always two digits
        result.append(getBillNumberDelimiter());
        // Append formatted 6-digit bill number
        result.append(formatSerialNumber(dd)); // Ensure bill number is always six digits
        // Return the formatted bill number
        return result.toString();
    }

    public String institutionBillNumberGeneratorYearlyWithPrefixInsYearCountInstitutionWide(Department dep, BillTypeAtomic billType) {
        if (dep == null) {
            return "";
        }
        if (dep.getInstitution() == null) {
            return "";
        }
        BillNumber billNumber;
        String billSuffix = configOptionApplicationController.getLongTextValueByKey("Bill Number Suffix for " + billType, "");
        if (billSuffix == null || billSuffix.trim().isEmpty()) {
            billSuffix = "";
        }
        // Use true institution-wide counting - count all bills for this institution regardless of department
        billNumber = fetchLastBillNumberForYearInstitutionOnly(dep.getInstitution(), billType);
        // Get the last bill number
        Long dd = billNumber.getLastBillNumber();
        // Increment the bill number
        dd = dd + 1;
        // Set the updated bill number in the BillNumber entity
        billNumber.setLastBillNumber(dd);
        // Update the BillNumber entity in the database
        billNumberFacade.edit(billNumber);
        // Generate the bill number string - Format: PREFIX{delimiter}INSTITUTION_CODE{delimiter}YEAR{delimiter}YEARLY_NUMBER
        StringBuilder result = new StringBuilder();
        // Append bill suffix as prefix
        result.append(billSuffix);
        result.append(getBillNumberDelimiter());
        // Append institution code
        result.append(dep.getInstitution().getInstitutionCode());
        result.append(getBillNumberDelimiter());
        // Append current year (last two digits)
        int year = Calendar.getInstance().get(Calendar.YEAR) % 100; // Get last two digits of year
        result.append(String.format("%02d", year)); // Ensure year is always two digits
        result.append(getBillNumberDelimiter());
        // Append formatted 6-digit bill number
        result.append(formatSerialNumber(dd)); // Ensure bill number is always six digits
        // Return the formatted bill number
        return result.toString();
    }

    public String departmentBillNumberGeneratorYearly(Department dep, List<BillTypeAtomic> billTypes) {
        if (dep == null) {
            return "";
        }
        if (dep.getInstitution() == null) {
            return "";
        }
        if (billTypes == null || billTypes.isEmpty()) {
            return departmentBillNumberGeneratorYearly(dep, (BillTypeAtomic) null);
        }

        BillTypeAtomic sample = billTypes.get(0);
        BillNumber billNumber;
        String billSuffix = configOptionApplicationController.getLongTextValueByKey("Bill Number Suffix for " + sample, "");
        if (billSuffix == null || billSuffix.trim().isEmpty()) {
            billSuffix = "";
        }

        boolean commonBillNumberForAllDepartmentsInstitutionsBillTypeAtomic
                = configOptionApplicationController.getBooleanValueByKey("Bill Number Generation Strategy - Common Bill Number for All Departments, Institutions and Bill Types", false);

        boolean separateBillNumberForAllDepartmentsInstitutionsBillTypeAtomic
                = configOptionApplicationController.getBooleanValueByKey("Bill Number Generation Strategy - Separate Bill Number for All Departments, Institutions and Bill Types", false);

        boolean separateBillNumberForInstitutionsOnly
                = configOptionApplicationController.getBooleanValueByKey("Bill Number Generation Strategy - Separate Bill Number for Institutions Only", false);

        boolean separateBillNumberForDepartmentsOnly
                = configOptionApplicationController.getBooleanValueByKey("Bill Number Generation Strategy - Separate Bill Number for Departments Only", false);

        boolean separateBillNumberForBillTypesOnly
                = configOptionApplicationController.getBooleanValueByKey("Bill Number Generation Strategy - Separate Bill Number for Bill Types Only", false);

        boolean opdBillNumberGenerateStrategyForFromDepartmentAndToDepartmentCombination
                = configOptionApplicationController.getBooleanValueByKey("OPD Bill Number Generation Strategy - Separate Bill Number for fromDepartment, toDepartment and BillTypes", false);

        boolean opdBillNumberGenerateStrategySingleNumberForOpdAndInpatientInvestigationsAndServices
                = configOptionApplicationController.getBooleanValueByKey("OPD Bill Number Generation Strategy - Single Number for OPD and Inpatient Investigations and Services", false);

        Long dd;
        if (commonBillNumberForAllDepartmentsInstitutionsBillTypeAtomic) {
            billNumber = fetchLastBillNumberForYear(null, null, billTypes);
            dd = billNumber.getLastBillNumber() + 1;
            billNumber.setLastBillNumber(dd);
            billNumberFacade.edit(billNumber);
        } else if (separateBillNumberForAllDepartmentsInstitutionsBillTypeAtomic) {
            billNumber = fetchLastBillNumberForYear(dep.getInstitution(), dep, billTypes);
            dd = billNumber.getLastBillNumber() + 1;
            billNumber.setLastBillNumber(dd);
            billNumberFacade.edit(billNumber);
        } else if (separateBillNumberForInstitutionsOnly) {
            billNumber = fetchLastBillNumberForYear(dep.getInstitution(), null, billTypes);
            dd = billNumber.getLastBillNumber() + 1;
            billNumber.setLastBillNumber(dd);
            billNumberFacade.edit(billNumber);
        } else if (separateBillNumberForDepartmentsOnly) {
            billNumber = fetchLastBillNumberForYear(null, dep, billTypes);
            dd = billNumber.getLastBillNumber() + 1;
            billNumber.setLastBillNumber(dd);
            billNumberFacade.edit(billNumber);
        } else if (separateBillNumberForBillTypesOnly) {
            billNumber = fetchLastBillNumberForYear(null, null, billTypes);
            dd = billNumber.getLastBillNumber() + 1;
            billNumber.setLastBillNumber(dd);
            billNumberFacade.edit(billNumber);
        } else if (opdBillNumberGenerateStrategyForFromDepartmentAndToDepartmentCombination) {
            billNumber = fetchLastBillNumberForYear(null, dep, billTypes); //TODO: Correct this in a seperate issue
            dd = billNumber.getLastBillNumber() + 1;
            billNumber.setLastBillNumber(dd);
            billNumberFacade.edit(billNumber);
        } else if (opdBillNumberGenerateStrategySingleNumberForOpdAndInpatientInvestigationsAndServices) {
            // increment + flush happens inside the lock — no separate edit() needed
            dd = fetchNextSerialForYearSingleNumber(null, dep, billTypes);
        } else {
            billNumber = fetchLastBillNumberForYear(dep.getInstitution());
            dd = billNumber.getLastBillNumber() + 1;
            billNumber.setLastBillNumber(dd);
            billNumberFacade.edit(billNumber);
        }

        StringBuilder result = new StringBuilder();

        boolean addInstitutionCode = configOptionApplicationController.getBooleanValueByKey(
                "Add the Institution Code to the Bill Number Generator", true);

        if (addInstitutionCode) {
            String institutionCode = dep.getInstitution().getInstitutionCode();
            result.append(institutionCode);
        }

        String departmentCode = dep.getDepartmentCode();
        result.append(departmentCode);
        result.append(getBillNumberDelimiter());

        result.append(billSuffix);

        int year = Calendar.getInstance().get(Calendar.YEAR) % 100;

        result.append(getBillNumberDelimiter());
        result.append(String.format("%02d", year));
        result.append(getBillNumberDelimiter());
        result.append(formatSerialNumber(dd));

        String finalResult = result.toString();
        return finalResult;
    }

    public BillNumber fetchLastBillNumberSynchronizedForOpdAndInpatientBatchBillForYear(Department department, List<BillTypeAtomic> billTypes) {
        String lockKey = getLockKey(department, billTypes);
        ReentrantLock lock = lockMap.computeIfAbsent(lockKey, k -> new ReentrantLock());

        lock.lock();
        try {
            return fetchLastBillNumberSynchronizedForOpdAndInpatientBatchBills(department, billTypes);
        } finally {
            lock.unlock();
        }
    }

    public String departmentBatchBillNumberGeneratorYearlyForInpatientAndOpdServices(Department dep, List<BillTypeAtomic> billTypes) {
        // increment + flush happen inside the lock via fetchNextSerialForYearOpdAndInpatientServiceBatchBills
        Long dd = fetchNextSerialForYearOpdAndInpatientServiceBatchBills(dep, billTypes);

        StringBuilder result = new StringBuilder();

        boolean addInstitutionCode = configOptionApplicationController.getBooleanValueByKey(
                "Add the Institution Code to the Bill Number Generator", true);

        if (addInstitutionCode) {
            String institutionCode = dep.getInstitution().getInstitutionCode();
            result.append(institutionCode);
        }

        String departmentCode = dep.getDepartmentCode();
        result.append(departmentCode);
        result.append(getBillNumberDelimiter());
        String billSuffix = configOptionApplicationController.getLongTextValueByKey("Bill Number Suffix for OPD and Inpatient Service Batch Bills", "");
        if (billSuffix == null || billSuffix.trim().isEmpty()) {
            billSuffix = "";
        }
        result.append(billSuffix);

        int year = Calendar.getInstance().get(Calendar.YEAR) % 100;

        result.append(getBillNumberDelimiter());
        result.append(String.format("%02d", year));
        result.append(getBillNumberDelimiter());
        result.append(formatSerialNumber(dd));

        String finalResult = result.toString();
        return finalResult;
    }

    public BillNumber fetchLastdepartmentIndividualBillNumberGeneratorYearlyForInpatientAndOpdServices(Department department, List<BillTypeAtomic> billTypes) {
        String lockKey = getLockKey(department, billTypes);
        ReentrantLock lock = lockMap.computeIfAbsent(lockKey, k -> new ReentrantLock());

        lock.lock();
        try {
            return fetchLastBillNumberSynchronizedForOpdAndInpatientIndividualBills(department, billTypes);
        } finally {
            lock.unlock();
        }
    }

    public String departmentIndividualBillNumberGeneratorYearlyForInpatientAndOpdServices(Department dep, List<BillTypeAtomic> billTypes) {
        BillNumber billNumber = fetchLastdepartmentIndividualBillNumberGeneratorYearlyForInpatientAndOpdServices(dep, billTypes);

        Long dd = billNumber.getLastBillNumber();
        dd = dd + 1;
        billNumber.setLastBillNumber(dd);

        billNumberFacade.edit(billNumber);

        StringBuilder result = new StringBuilder();

        boolean addInstitutionCode = configOptionApplicationController.getBooleanValueByKey(
                "Add the Institution Code to the Bill Number Generator", true);

        if (addInstitutionCode) {
            String institutionCode = dep.getInstitution().getInstitutionCode();
            result.append(institutionCode);
        }

        String departmentCode = dep.getDepartmentCode();
        result.append(departmentCode);
        result.append(getBillNumberDelimiter());
        String billSuffix = configOptionApplicationController.getLongTextValueByKey("Bill Number Suffix for OPD and Inpatient Service Batch Bills", "");
        if (billSuffix == null || billSuffix.trim().isEmpty()) {
            billSuffix = "";
        }
        result.append(billSuffix);

        int year = Calendar.getInstance().get(Calendar.YEAR) % 100;

        result.append(getBillNumberDelimiter());
        result.append(String.format("%02d", year));
        result.append(getBillNumberDelimiter());
        result.append(formatSerialNumber(dd));

        String finalResult = result.toString();
        return finalResult;
    }

    public String departmentBillNumberGeneratorYearly(Department dep, Department billingDepartment, BillTypeAtomic billType) {
        if (dep == null) {
            return "";
        }
        if (dep.getInstitution() == null) {
            return "";
        }
        BillNumber billNumber;
        String billSuffix = configOptionApplicationController.getLongTextValueByKey("Bill Number Suffix for " + billType, "");

        if (billSuffix == null || billSuffix.trim().isEmpty()) {
            billSuffix = "";
        }
        boolean commonBillNumberForAllDepartmentsInstitutionsBillTypeAtomic
                = configOptionApplicationController.getBooleanValueByKey("Bill Number Generation Strategy - Common Bill Number for All Departments, Institutions and Bill Types", false);
        boolean separateBillNumberForAllDepartmentsInstitutionsBillTypeAtomic
                = configOptionApplicationController.getBooleanValueByKey("Bill Number Generation Strategy - Separate Bill Number for All Departments, Institutions and Bill Types", false);
        boolean separateBillNumberForInstitutionsOnly
                = configOptionApplicationController.getBooleanValueByKey("Bill Number Generation Strategy - Separate Bill Number for Institutions Only", false);
        boolean separateBillNumberForDepartmentsOnly
                = configOptionApplicationController.getBooleanValueByKey("Bill Number Generation Strategy - Separate Bill Number for Departments Only", false);
        boolean separateBillNumberForBillTypesOnly
                = configOptionApplicationController.getBooleanValueByKey("Bill Number Generation Strategy - Separate Bill Number for Bill Types Only", false);
        boolean separateBillNumberForFromDepartmentToDepaertmentAndBillTypeAtomic
                = configOptionApplicationController.getBooleanValueByKey("Bill Number Generation Strategy - Separate Bill Number for fromDepartment, toDepartment and BillTypes", false);

        if (commonBillNumberForAllDepartmentsInstitutionsBillTypeAtomic) {
            billNumber = fetchLastBillNumberForYear(null, null, (BillTypeAtomic) null);
        } else if (separateBillNumberForAllDepartmentsInstitutionsBillTypeAtomic) {
            billNumber = fetchLastBillNumberForYear(dep.getInstitution(), dep, billType);
        } else if (separateBillNumberForInstitutionsOnly) {
            billNumber = fetchLastBillNumberForYear(dep.getInstitution(), null, billType);
        } else if (separateBillNumberForDepartmentsOnly) {
            billNumber = fetchLastBillNumberForYear(null, dep, billType);
        } else if (separateBillNumberForBillTypesOnly) {
            billNumber = fetchLastBillNumberForYear(null, null, billType);
        } else if (separateBillNumberForFromDepartmentToDepaertmentAndBillTypeAtomic) {
            billNumber = fetchLastBillNumberForYear(null, billingDepartment, dep, billType);
        } else {
            billNumber = fetchLastBillNumberForYear(dep.getInstitution());
        }

        // Get the last bill number
        Long dd = billNumber.getLastBillNumber();
        // Increment the bill number
        dd = dd + 1;

        // Set the updated bill number in the BillNumber entity
        billNumber.setLastBillNumber(dd);

        // Update the BillNumber entity in the database
        billNumberFacade.edit(billNumber);

        // Generate the bill number string
        StringBuilder result = new StringBuilder();

        // Append institution code
        if (configOptionApplicationController.getBooleanValueByKey("Add the Institution Code to the Bill Number Generator", true)) {
            result.append(dep.getInstitution().getInstitutionCode());
        }

        if (billingDepartment.getDepartmentCode() != null) {
            result.append(billingDepartment.getDepartmentCode());
            result.append(getBillNumberDelimiter());
        }

        // Append department code
        result.append(dep.getDepartmentCode());
        result.append(getBillNumberDelimiter());

        if (!billSuffix.isEmpty()) {
            result.append(getBillNumberDelimiter());
            result.append(billSuffix);
        }

        // Append current year (last two digits)
        int year = Calendar.getInstance().get(Calendar.YEAR) % 100; // Get last two digits of year

        result.append(String.format("%02d", year)); // Ensure year is always two digits

        // Append formatted 6-digit bill number
        result.append(getBillNumberDelimiter());
        result.append(formatSerialNumber(dd)); // Ensure bill number is always six digits

        // Return the formatted bill number
        return result.toString();
    }

    /**
     * Returns the department code for a bill number. When the code is null or
     * blank, returns "D" + the department id and logs a warning on each call, so billing
     * never stops because of a missing code.
     */
    private String departmentCodeOrIdFallback(Department department) {
        if (department == null) {
            LOGGER.log(Level.WARNING, "Bill number: department is null; using D0 as its code part.");
            return "D0";
        }
        String code = department.getDepartmentCode();
        if (code != null && !code.trim().isEmpty()) {
            return code;
        }
        LOGGER.log(Level.WARNING, "Bill number: department id {0} has an empty department code; using D{0} instead.", String.valueOf(department.getId()));
        return "D" + department.getId();
    }

    public String departmentBillNumberGeneratorYearlyByFromDepartmentAndToDepartment(Department dep, Department billingDepartment, BillTypeAtomic billType) {
        if (dep == null) {
            return "";
        }
        if (dep.getInstitution() == null) {
            return "";
        }
        BillNumber billNumber;
        String billSuffix = configOptionApplicationController.getLongTextValueByKey("Bill Number Suffix for " + billType, "");
        if (billSuffix == null || billSuffix.trim().isEmpty()) {
            billSuffix = "";
        }

        billNumber = fetchLastBillNumberForYear(null, billingDepartment, dep, billType);

        // Get the last bill number
        Long dd = billNumber.getLastBillNumber();
        // Increment the bill number
        dd = dd + 1;

        // Set the updated bill number in the BillNumber entity
        billNumber.setLastBillNumber(dd);

        // Update the BillNumber entity in the database
        billNumberFacade.edit(billNumber);

        // Generate the bill number string
        StringBuilder result = new StringBuilder();

        // Append institution code
        if (configOptionApplicationController.getBooleanValueByKey("Add the Institution Code to the Bill Number Generator", true)) {
            result.append(dep.getInstitution().getInstitutionCode());
        }

        if (billingDepartment.getDepartmentCode() != null) {
            result.append(billingDepartment.getDepartmentCode());
            result.append(getBillNumberDelimiter());
        }

        // Append department code
        result.append(dep.getDepartmentCode());
        result.append(getBillNumberDelimiter());

        if (!billSuffix.isEmpty()) {
            result.append(billSuffix);
            result.append(getBillNumberDelimiter());
        }

        // Append current year (last two digits)
        int year = Calendar.getInstance().get(Calendar.YEAR) % 100; // Get last two digits of year

        result.append(String.format("%02d", year)); // Ensure year is always two digits

        // Append formatted 6-digit bill number
        result.append(getBillNumberDelimiter());
        result.append(formatSerialNumber(dd)); // Ensure bill number is always six digits

        // Return the formatted bill number
        return result.toString();
    }

    /**
     * OPD format: delimiter after the institution code, and "D" + id when a
     * department code is empty. Used only by the OPD bill paths. Other callers use
     * departmentBillNumberGeneratorYearlyByFromDepartmentAndToDepartment, whose output is unchanged.
     */
    public String departmentBillNumberGeneratorYearlyByFromDepartmentAndToDepartmentWithDelimiters(Department dep, Department billingDepartment, BillTypeAtomic billType) {
        if (dep == null) {
            return "";
        }
        if (dep.getInstitution() == null) {
            return "";
        }
        BillNumber billNumber;
        String billSuffix = configOptionApplicationController.getLongTextValueByKey("Bill Number Suffix for " + billType, "");
        if (billSuffix == null || billSuffix.trim().isEmpty()) {
            billSuffix = "";
        }

        billNumber = fetchLastBillNumberForYear(null, billingDepartment, dep, billType);

        // Get the last bill number
        Long dd = billNumber.getLastBillNumber();
        // Increment the bill number
        dd = dd + 1;

        // Set the updated bill number in the BillNumber entity
        billNumber.setLastBillNumber(dd);

        // Update the BillNumber entity in the database
        billNumberFacade.edit(billNumber);

        // Generate the bill number string
        StringBuilder result = new StringBuilder();

        // Append institution code
        if (configOptionApplicationController.getBooleanValueByKey("Add the Institution Code to the Bill Number Generator", true)) {
            result.append(dep.getInstitution().getInstitutionCode());
            result.append(getBillNumberDelimiter());
        }

        // Billing department code (falls back to "D" + id when empty)
        result.append(departmentCodeOrIdFallback(billingDepartment));
        result.append(getBillNumberDelimiter());

        // Append department code (falls back to "D" + id when empty)
        result.append(departmentCodeOrIdFallback(dep));
        result.append(getBillNumberDelimiter());

        if (!billSuffix.isEmpty()) {
            result.append(billSuffix);
            result.append(getBillNumberDelimiter());
        }

        // Append current year (last two digits)
        int year = Calendar.getInstance().get(Calendar.YEAR) % 100; // Get last two digits of year

        result.append(String.format("%02d", year)); // Ensure year is always two digits

        // Append formatted 6-digit bill number
        result.append(getBillNumberDelimiter());
        result.append(formatSerialNumber(dd)); // Ensure bill number is always six digits

        // Return the formatted bill number
        return result.toString();
    }

    public String departmentBillNumberGeneratorYearly(Department dep, BillTypeAtomic billType, PaymentMethod paymentMethod) {
        if (dep == null) {
            return "";
        }
        if (dep.getInstitution() == null) {
            return "";
        }
        if (paymentMethod == null) {
            return "";
        }
        BillNumber billNumber;
        String billSuffix = configOptionApplicationController.getLongTextValueByKey("Bill Number Suffix for " + billType, "");
        if (billSuffix == null || billSuffix.trim().isEmpty()) {
            billSuffix = "";
        }

        billNumber = fetchLastBillNumberForYear(dep.getInstitution(), dep, billType);

        // Get the last bill number
        Long dd = billNumber.getLastBillNumber();
        // Increment the bill number
        dd = dd + 1;

        // Set the updated bill number in the BillNumber entity
        billNumber.setLastBillNumber(dd);

        // Update the BillNumber entity in the database
        billNumberFacade.edit(billNumber);

        // Generate the bill number string
        StringBuilder result = new StringBuilder();

        // Append institution code
        if (configOptionApplicationController.getBooleanValueByKey("Add the Institution Code to the Bill Number Generator", true)) {
            result.append(dep.getInstitution().getInstitutionCode());
        }

        // Append department code
        result.append(dep.getDepartmentCode());
        result.append(getBillNumberDelimiter());
        result.append(billSuffix);

        // AppendPaymentMethod
        result.append(paymentMethod);
        result.append(getBillNumberDelimiter());
        result.append(billSuffix);
        // Append current year (last two digits)
        int year = Calendar.getInstance().get(Calendar.YEAR) % 100; // Get last two digits of year
        result.append(getBillNumberDelimiter());
        result.append(String.format("%02d", year)); // Ensure year is always two digits

        // Append formatted 6-digit bill number
        result.append(getBillNumberDelimiter());
        result.append(formatSerialNumber(dd)); // Ensure bill number is always six digits

        // Return the formatted bill number
        return result.toString();
    }

    @Deprecated //Use public String departmentBillNumberGeneratorYearly(Department dep, BillTypeAtomic billType)
    public String departmentBillNumberGeneratorYearly(Institution ins, Department dep, BillType billType, BillClassType billClassType) {
        BillNumber billNumber = fetchLastBillNumberForYear(ins);
        String billSuffix = configOptionApplicationController.getLongTextValueByKey("Bill Number Suffix for " + billType + billClassType, billType.getCode());
        String delimiter = getBillNumberDelimiter();

        // Get the last bill number
        Long dd = billNumber.getLastBillNumber();

        // Increment the bill number
        dd++;

        // Set the updated bill number in the BillNumber entity
        billNumber.setLastBillNumber(dd);

        // Update the BillNumber entity in the database
        billNumberFacade.edit(billNumber);

        if (configOptionApplicationController.getBooleanValueByKey("Enable Custom Full Bill Number Sufix")) {
            String template = "{{department_code}}" + delimiter + "{{to_department_code}}" + delimiter + billSuffix;
            String billSuffixTemplate = configOptionApplicationController.getLongTextValueByKey("Bill Number Sufix Template for " + billType, template);
            String detpCode = dep.getDepartmentCode();
            String insCode = dep.getInstitution().getInstitutionCode();
            String s = billSuffixTemplate.replace("{{department_code}}", detpCode)
                    .replace("{{ins_code}}", insCode);

            StringBuilder result = new StringBuilder();
            result.append(s);
//        dd++;
            // Append current year (last two digits)
            int year = Calendar.getInstance().get(Calendar.YEAR) % 100; // Get last two digits of year
            result.append(getBillNumberDelimiter());
            result.append(String.format("%02d", year)); // Ensure year is always two digits

            // Append formatted 6-digit bill number
            result.append(getBillNumberDelimiter());
            result.append(formatSerialNumber(dd));
//        billNumber.setLastBillNumber(dd);
//        billNumberFacade.editAndFlush(billNumber);
            // Ensure bill number is always six digits

            return result.toString();

        } else {

            // Generate the bill number string
            StringBuilder result = new StringBuilder();

            // Append institution code
            result.append(ins.getInstitutionCode());

            // Append department code
            result.append(dep.getDepartmentCode());
            result.append(getBillNumberDelimiter());
            result.append(billSuffix);

            // Append current year (last two digits)
            int year = Calendar.getInstance().get(Calendar.YEAR) % 100; // Get last two digits of year
            result.append(getBillNumberDelimiter());
            result.append(String.format("%02d", year)); // Ensure year is always two digits

            // Append formatted 6-digit bill number
            result.append(getBillNumberDelimiter());
            result.append(formatSerialNumber(dd)); // Ensure bill number is always six digits

            // Return the formatted bill number
            return result.toString();
        }
    }

    @Deprecated //Use public String departmentBillNumberGeneratorYearly(Department dep, BillTypeAtomic billType)
    public String departmentBillNumberGenerator(Department dep, Department toDept, BillType billType, BillClassType billClassType, BillNumberSuffix billNumberSuffix) {
        BillNumber billNumber = fetchLastBillNumber(dep, toDept, billType, billClassType);
        Long dd = billNumber.getLastBillNumber();
        StringBuilder result = new StringBuilder();

        result.append(dep.getDepartmentCode());

        if (toDept != null) {
            result.append(toDept.getDepartmentCode());
        }

        if (billNumberSuffix != BillNumberSuffix.NONE) {
            result.append(billNumberSuffix);
        }

        result.append(getBillNumberDelimiter());
        result.append(++dd);

        billNumber.setLastBillNumber(dd);
        billNumberFacade.edit(billNumber);

        return result.toString();
    }

    public String departmentBillNumberGenerator(Department dep, BillType billType, BillClassType billClassType, BillNumberSuffix billNumberSuffix) {
        BillNumber billNumber = fetchLastBillNumber(dep, billType, billClassType);
        Long dd = billNumber.getLastBillNumber();
        StringBuilder result = new StringBuilder();

        result.append(dep.getDepartmentCode());

        result.append(getBillNumberDelimiter());

        if (billNumberSuffix != BillNumberSuffix.NONE) {
            result.append(billNumberSuffix);
        }

        result.append(getBillNumberDelimiter());
        result.append(++dd);

        billNumber.setLastBillNumber(dd);
        billNumberFacade.edit(billNumber);

        return result.toString();
    }

//    public String departmentBillNumberGenerator(Bill bill, Department toDepartment, BillClassType billClassType) {
//        BillNumber billNumber = fetchLastBillNumber(bill.getDepartment(), toDepartment, bill.getBillType(), billClassType);
//        Long dd = billNumber.getLastBillNumber();
//        String result = "";
//
//        result += bill.getDepartment().getDepartmentCode();
//
//        if (toDepartment != null) {
//            result += bill.getToDepartment().getDepartmentCode();
//        }
//
//        result += "/";
//
//        dd++;
//
//        result += dd;
//
//        billNumber.setLastBillNumber(dd);
//        billNumberFacade.edit(billNumber);
//
//        return result;
//    }
//    public String departmentBillNumberGenerator(Department department, BillType billType, BillClassType billClassType, BillNumberSuffix billNumberSuffix) {
//        BillNumber billNumber = fetchLastBillNumber(department, billType, billClassType);
//        Long dd = billNumber.getLastBillNumber();
//        String result = "";
//
//        result += bill.getDepartment().getDepartmentCode();
//
//        if (billNumberSuffix != BillNumberSuffix.NONE) {
//            result += billNumberSuffix;
//        }
//
//        result += "/";
//
//        dd++;
//
//        result += dd;
//
//        billNumber.setLastBillNumber(dd);
//        billNumberFacade.edit(billNumber);
//
//        return result;
//    }
//    public String departmentCancelledBill(Department dep, BillType type, BillNumberSuffix billNumberSuffix) {
//        if (dep == null || dep.getId() == null) {
//            return "";
//        }
//        String sql = "SELECT count(b) FROM CancelledBill b where "
//                + " b.retired=false AND b.department=:dp AND b.billType= :btp";
//        String result;
//        HashMap h = new HashMap();
//        h.put("btp", type);
//        h.put("dp", dep);
//        Long b = getBillFacade().findAggregateLong(sql, h, TemporalType.TIMESTAMP);
//
//        if (b != 0) {
//            result = dep.getDepartmentCode() + billNumberSuffix + (b + 1);
//            return result;
//        } else {
//            result = dep.getDepartmentCode() + billNumberSuffix + 1;
//            return result;
//        }
//
//    }
//    public String departmentCancelledBill(Department dep, Department toDept, BillNumberSuffix billNumberSuffix) {
//        if (dep == null || dep.getId() == null) {
//            return "";
//        }
//        String sql = "SELECT count(b) FROM CancelledBill b where b.retired=false "
//                + " AND b.department=:dep AND b.toDepartment=:tDep";
//        String result;
//        HashMap hm = new HashMap();
//        hm.put("dep", dep);
//        hm.put("tDep", toDept);
//        Long b = getBillFacade().findAggregateLong(sql, hm, TemporalType.DATE);
//
//        if (b != 0) {
//            result = dep.getDepartmentCode() + toDept.getDepartmentCode() + billNumberSuffix + (b + 1);
//            return result;
//        } else {
//            result = dep.getDepartmentCode() + toDept.getDepartmentCode() + billNumberSuffix + 1;
//            return result;
//        }
//
//    }
//    public String departmentReturnBill(Department dep, BillType billType, BillNumberSuffix billNumberSuffix) {
//
//        String sql = "SELECT count(b) FROM RefundBill b where b.retired=false "
//                + " AND b.department=:dep and b.billType = :bTp ";
//        String result;
//        HashMap hash = new HashMap();
//        hash.put("bTp", billType);
//        hash.put("dep", dep);
//        Long b = getBillFacade().findAggregateLong(sql, hash, TemporalType.TIMESTAMP);
//
//        if (b != 0) {
//            result = dep.getDepartmentCode() + billNumberSuffix + (b + 1);
//            return result;
//        } else {
//            result = dep.getDepartmentCode() + billNumberSuffix + 1;
//            return result;
//        }
//    }
//    public String departmentRefundBill(Department dep, Department toDept, BillNumberSuffix billNumberSuffix) {
//
//        String sql = "SELECT count(b) FROM RefundBill b where b.retired=false "
//                + " AND b.department=:dep AND b.toDepartment=:tDep";
//        String result;
//        HashMap hm = new HashMap();
//        hm.put("dep", dep);
//        hm.put("tDep", toDept);
//        Long b = getBillFacade().findAggregateLong(sql, hm, TemporalType.DATE);
//
//        if (b != 0) {
//            result = dep.getDepartmentCode() + toDept.getDepartmentCode() + billNumberSuffix + (b + 1);
//            return result;
//        } else {
//            result = dep.getDepartmentCode() + toDept.getDepartmentCode() + billNumberSuffix + 1;
//            return result;
//        }
//
//    }
    public boolean itemCodeExistsInPharmacyOrStoreItems(String code) {
        HashMap hm = new HashMap();
        String sql = "SELECT count(b) FROM Amp b where b.code!=:code ";
        hm.put("code", code);
        long l = getItemFacade().findLongByJpql(sql, hm);
        return l != 0;
    }

    public String pharmacyItemNumberGenerator() {
        for (int i = 1; i < 100000; i++) {
            if (!itemCodeExistsInPharmacyOrStoreItems(i + "")) {
                return i + "";
            }
        }
        return "";
    }

    public String storeItemNumberGenerator() {
        HashMap hm = new HashMap();
        String sql = "SELECT count(b) FROM Amp b where b.retired=false"
                + " and b.departmentType=:dep ";
        hm.put("dep", DepartmentType.Store);
        String result;
        Long dd = getBillFacade().findAggregateLong(sql, hm, TemporalType.TIMESTAMP);
        dd = dd + 1;
        result = "MS" + dd.toString();
        return result;

    }

    public String storeInventryItemNumberGenerator() {
        HashMap hm = new HashMap();
        String sql = "SELECT count(b) FROM Amp b where b.retired=false and b.departmentType=:dep ";
        hm.put("dep", DepartmentType.Inventry);
        String result;
        Long dd = getBillFacade().findAggregateLong(sql, hm, TemporalType.TIMESTAMP);
        dd = dd + 1;
        result = "ASS" + dd.toString();
        return result;

    }

//    public String storeInventryItemNumberGenerator() {
//        HashMap hm = new HashMap();
//        String sql = "SELECT count(b) FROM Amp b where b.retired=false and b.departmentType=:dep ";
//        hm.put("dep", DepartmentType.Inventry);
//        String result;
//        Long dd = getBillFacade().findAggregateLong(sql, hm, TemporalType.TIMESTAMP);
//
//        result = dd.toString();
//
//        return result;
//
//    }
    public String serialNumberGenerater(Institution ins, Department toDept, Item item) {
        if (ins == null) {
            return "";
        }

        String sql = "SELECT count(b) FROM BillItem b where "
                + " b.bill.institution=:ins "
                + " and b.bill.department=:tDep "
                + " and b.item=:item "
                + " and (b.bill.billType=:btp1 or b.bill.billType=:btp2)";

        HashMap hm = new HashMap();
        hm.put("ins", ins);
        hm.put("tDep", toDept);
        hm.put("item", item);
        hm.put("btp1", BillType.PharmacyPurchaseBill);
        hm.put("btp2", BillType.PharmacyGrnBill);
        Long b = getItemFacade().findAggregateLong(sql, hm, TemporalType.DATE);

        String result;
        String delimiter = getBillNumberDelimiter();
        if (b != null && b != 0) {
            b = b + 1;
            if (toDept != null) {
                result = ins.getInstitutionCode() + toDept.getDepartmentCode() + delimiter + b;
            } else {
                result = ins.getInstitutionCode() + delimiter + b;
            }
        } else {
            if (toDept != null) {
                result = ins.getInstitutionCode() + toDept.getDepartmentCode() + delimiter + 1;
            } else {
                result = ins.getInstitutionCode() + delimiter + 1;
            }
        }

        return result;
    }

    public DepartmentFacade getDepFacade() {
        return depFacade;
    }

    public void setDepFacade(DepartmentFacade depFacade) {
        this.depFacade = depFacade;
    }

    public InstitutionFacade getInsFacade() {
        return insFacade;
    }

    public void setInsFacade(InstitutionFacade insFacade) {
        this.insFacade = insFacade;
    }

    public BillFacade getBillFacade() {
        return billFacade;
    }

    public void setBillFacade(BillFacade billFacade) {
        this.billFacade = billFacade;
    }

    public ItemFacade getItemFacade() {
        return itemFacade;
    }

    public void setItemFacade(ItemFacade itemFacade) {
        this.itemFacade = itemFacade;
    }

    public Long inventoryItemSerialNumberGenerater(Institution ins, Item item) {
        if (ins == null) {
            return 0L;
        }
        String sql = "SELECT count(b) FROM BillItem b where "
                + " b.bill.institution=:ins "
                + " and b.item=:item "
                + " and (b.bill.billType=:btp1 or b.bill.billType=:btp2)";

        HashMap hm = new HashMap();
        hm.put("ins", ins);
        hm.put("item", item);
        hm.put("btp1", BillType.StoreGrnBill);
        hm.put("btp2", BillType.StorePurchase);
        Long b = getItemFacade().findAggregateLong(sql, hm, TemporalType.DATE);
        return b;
    }

    public Long inventoryItemSerialNumberGeneraterForYear(Institution ins, Item item) {
        if (ins == null) {
            return 0L;
        }
        Calendar c = Calendar.getInstance();
        int y = c.get(Calendar.YEAR);
        c.set(y, 3, 1, 0, 0, 0);
        Date fd = c.getTime();
        c.set(y + 1, 2, 31, 23, 59, 59);
        Date td = c.getTime();

        String sql = "SELECT count(b) FROM BillItem b where "
                + " b.bill.institution=:ins "
                + " and b.item=:item "
                + " and (b.bill.billType=:btp1 or b.bill.billType=:btp2) "
                + " and b.bill.createdAt between :fd and :td ";

        HashMap hm = new HashMap();
        hm.put("ins", ins);
        hm.put("item", item);
        hm.put("btp1", BillType.StoreGrnBill);
        hm.put("btp2", BillType.StorePurchase);
        hm.put("fd", fd);
        hm.put("td", td);

        return getItemFacade().findAggregateLong(sql, hm, TemporalType.DATE);
    }

    // ***** CASHIER SETTLEMENT BILL NUMBER GENERATION HELPER METHODS *****

    /**
     * Cashier settlement bill number generation - Strategy 1: Prefix + Department Code + Institution Code + Year + Yearly Number
     * Format: CSB/DEPT_CODE/INS_CODE/YY/NNNNNN
     */
    public String cashierSettlementBillNumberGeneratorYearlyWithPrefixDeptInsYearCount(Department dep, BillTypeAtomic billType) {
        if (dep == null || dep.getInstitution() == null) {
            return "";
        }

        BillNumber billNumber;
        String billSuffix = configOptionApplicationController.getShortTextValueByKey("Bill Number Suffix for " + billType, "CSB");
        if (billSuffix == null || billSuffix.trim().isEmpty()) {
            // Use custom prefix as fallback
            billSuffix = configOptionApplicationController.getShortTextValueByKey("Cashier Settlement Bill Number Custom Prefix", "CS");
            if (billSuffix == null || billSuffix.trim().isEmpty()) {
                billSuffix = "CSB";
            }
        }

        billNumber = fetchLastBillNumberForYear(dep.getInstitution(), dep, billType);

        // Get and increment the bill number
        Long dd = billNumber.getLastBillNumber() + 1;
        billNumber.setLastBillNumber(dd);
        billNumberFacade.edit(billNumber);

        // Generate the bill number string - Format: PREFIX/DEPT_CODE/INS_CODE/YY/NNNNNN
        StringBuilder result = new StringBuilder();
        result.append(billSuffix);
        result.append(getBillNumberDelimiter());
        result.append(dep.getDepartmentCode());
        result.append(getBillNumberDelimiter());
        result.append(dep.getInstitution().getInstitutionCode());
        result.append(getBillNumberDelimiter());
        int year = Calendar.getInstance().get(Calendar.YEAR) % 100;
        result.append(String.format("%02d", year));
        result.append(getBillNumberDelimiter());
        result.append(formatSerialNumber(dd));

        return result.toString();
    }

    /**
     * Cashier settlement bill number generation - Strategy 2: Prefix + Institution Code + Department Code + Year + Yearly Number
     * Format: CSB/INS_CODE/DEPT_CODE/YY/NNNNNN
     */
    public String cashierSettlementBillNumberGeneratorYearlyWithPrefixInsDeptYearCount(Department dep, BillTypeAtomic billType) {
        if (dep == null || dep.getInstitution() == null) {
            return "";
        }

        BillNumber billNumber;
        String billSuffix = configOptionApplicationController.getShortTextValueByKey("Bill Number Suffix for " + billType, "CSB");
        if (billSuffix == null || billSuffix.trim().isEmpty()) {
            // Use custom prefix as fallback
            billSuffix = configOptionApplicationController.getShortTextValueByKey("Cashier Settlement Bill Number Custom Prefix", "CS");
            if (billSuffix == null || billSuffix.trim().isEmpty()) {
                billSuffix = "CSB";
            }
        }

        billNumber = fetchLastBillNumberForYear(dep.getInstitution(), dep, billType);

        // Get and increment the bill number
        Long dd = billNumber.getLastBillNumber() + 1;
        billNumber.setLastBillNumber(dd);
        billNumberFacade.edit(billNumber);

        // Generate the bill number string - Format: PREFIX/INS_CODE/DEPT_CODE/YY/NNNNNN
        StringBuilder result = new StringBuilder();
        result.append(billSuffix);
        result.append(getBillNumberDelimiter());
        result.append(dep.getInstitution().getInstitutionCode());
        result.append(getBillNumberDelimiter());
        result.append(dep.getDepartmentCode());
        result.append(getBillNumberDelimiter());
        int year = Calendar.getInstance().get(Calendar.YEAR) % 100;
        result.append(String.format("%02d", year));
        result.append(getBillNumberDelimiter());
        result.append(formatSerialNumber(dd));

        return result.toString();
    }

    /**
     * Cashier settlement bill number generation - Strategy 3: Prefix + Institution Code + Year + Yearly Number (Institution-wide)
     * Format: CSB/INS_CODE/YY/NNNNNN
     */
    public String cashierSettlementBillNumberGeneratorYearlyWithPrefixInsYearCountInstitutionWide(Department dep, BillTypeAtomic billType) {
        if (dep == null || dep.getInstitution() == null) {
            return "";
        }

        BillNumber billNumber;
        String billSuffix = configOptionApplicationController.getShortTextValueByKey("Bill Number Suffix for " + billType, "CSB");
        if (billSuffix == null || billSuffix.trim().isEmpty()) {
            // Use custom prefix as fallback
            billSuffix = configOptionApplicationController.getShortTextValueByKey("Cashier Settlement Bill Number Custom Prefix", "CS");
            if (billSuffix == null || billSuffix.trim().isEmpty()) {
                billSuffix = "CSB";
            }
        }

        // Use institution-wide numbering (department = null)
        billNumber = fetchLastBillNumberForYear(dep.getInstitution(), null, billType);

        // Get and increment the bill number
        Long dd = billNumber.getLastBillNumber() + 1;
        billNumber.setLastBillNumber(dd);
        billNumberFacade.edit(billNumber);

        // Generate the bill number string - Format: PREFIX/INS_CODE/YY/NNNNNN
        StringBuilder result = new StringBuilder();
        result.append(billSuffix);
        result.append(getBillNumberDelimiter());
        result.append(dep.getInstitution().getInstitutionCode());
        result.append(getBillNumberDelimiter());
        int year = Calendar.getInstance().get(Calendar.YEAR) % 100;
        result.append(String.format("%02d", year));
        result.append(getBillNumberDelimiter());
        result.append(formatSerialNumber(dd));

        return result.toString();
    }

    /**
     * Institution-wide InsId generator for cashier settlement bills (separate counter)
     * Format: CSB/INS_CODE/YY/NNNNNN
     */
    public String cashierSettlementInsIdGeneratorYearlyWithPrefixInsYearCountInstitutionWide(Department dep, BillTypeAtomic billType) {
        if (dep == null || dep.getInstitution() == null) {
            return "";
        }

        BillNumber billNumber;
        String billSuffix = configOptionApplicationController.getShortTextValueByKey("Bill Number Suffix for " + billType, "CSB");
        if (billSuffix == null || billSuffix.trim().isEmpty()) {
            // Use custom prefix as fallback
            billSuffix = configOptionApplicationController.getShortTextValueByKey("Cashier Settlement Bill Number Custom Prefix", "CS");
            if (billSuffix == null || billSuffix.trim().isEmpty()) {
                billSuffix = "CSB";
            }
        }

        // Use institution-wide numbering for InsId (different counter from DeptId)
        billNumber = fetchLastBillNumberForYearInstitutionOnly(dep.getInstitution(), billType);

        // Get and increment the bill number
        Long dd = billNumber.getLastBillNumber() + 1;
        billNumber.setLastBillNumber(dd);
        billNumberFacade.edit(billNumber);

        // Generate the institution ID string - Format: PREFIX/INS_CODE/YY/NNNNNN
        StringBuilder result = new StringBuilder();
        result.append(billSuffix);
        result.append(getBillNumberDelimiter());
        result.append(dep.getInstitution().getInstitutionCode());
        result.append(getBillNumberDelimiter());
        int year = Calendar.getInstance().get(Calendar.YEAR) % 100;
        result.append(String.format("%02d", year));
        result.append(getBillNumberDelimiter());
        result.append(formatSerialNumber(dd));

        return result.toString();
    }

    // ========== BHT (Admission) Number Generation ==========

    private static final String BHT_SHARED_SERIES_KEY = "BHT Number Series Is Shared Across Admission Types";
    private static final String BHT_YEARLY_RESET_KEY = "Reset BHT Number Series Every Year";
    private static final String BHT_YEAR_AND_NUMBER_ONLY_KEY = "BHT Number Shows Only Year And Number";
    private static final Logger LOGGER = Logger.getLogger(BillNumberGenerator.class.getName());

    /**
     * True when every admission type draws from one BHT counter (#22142).
     * Default false, so a hospital that has not switched the key on keeps one
     * counter per admission type (or per admission type enum) as before.
     */
    private boolean isBhtSeriesShared() {
        return configOptionApplicationController.getBooleanValueByKey(BHT_SHARED_SERIES_KEY, false)
                || isBhtYearAndNumberOnly();
    }

    /**
     * True when the BHT text is only the year and the number (no admission type
     * code). That text cannot tell admission types apart, so the series is
     * always shared across admission types while it is on.
     */
    private boolean isBhtYearAndNumberOnly() {
        return configOptionApplicationController.getBooleanValueByKey(BHT_YEAR_AND_NUMBER_ONLY_KEY, false);
    }

    /**
     * True when the printed BHT text carries the year: the year-and-number
     * format always does, otherwise it follows the "Bht Number With Year"
     * preference (read fresh, so a change on the preferences page applies at once).
     */
    public boolean isYearInBhtText() {
        if (isBhtYearAndNumberOnly()) {
            return true;
        }
        UserPreference p = userPreferenceFacade.findFreshByJpql(
                "select p from UserPreference p where p.institution is null and p.department is null"
                + " and p.webUser is null order by p.id desc", new HashMap<String, Object>());
        return p != null && p.isBhtNumberWithYear();
    }

    /**
     * The year part of the counter key: the current calendar year when the
     * yearly reset is on, otherwise null (the single, never-resetting series).
     */
    private Integer currentBhtCounterYear() {
        return bhtCounterYearFor(Calendar.getInstance().get(Calendar.YEAR));
    }

    /**
     * The yearly reset applies only when the year is in the BHT text. Without
     * the year, the series would restart in January and print numbers already
     * issued, so the key is ignored (and a line logged).
     */
    private Integer bhtCounterYearFor(int year) {
        if (!configOptionApplicationController.getBooleanValueByKey(BHT_YEARLY_RESET_KEY, false)) {
            return null;
        }
        if (!isYearInBhtText()) {
            LOGGER.warning("'" + BHT_YEARLY_RESET_KEY + "' is on but the BHT number text has no year; "
                    + "ignoring the yearly reset. Switch on 'Bht Number With Year' or '"
                    + BHT_YEAR_AND_NUMBER_ONLY_KEY + "'.");
            return null;
        }
        return year;
    }

    private String getBhtLockKey(AdmissionType admissionType, Institution institution, boolean institutionBased,
            boolean shared, Integer year) {
        String typeKey;
        if (shared) {
            typeKey = "SHARED";
        } else if (admissionType != null && admissionType.isGenerateSeparateAdmissionNumber()) {
            typeKey = "AT-" + (admissionType.getId() != null ? admissionType.getId().toString() : "null");
        } else if (admissionType == null || admissionType.getAdmissionTypeEnum() == null) {
            // The untyped row is the shared row, so it uses the shared lock key in both modes.
            typeKey = "SHARED";
        } else {
            typeKey = "ATE-" + admissionType.getAdmissionTypeEnum().name();
        }
        String insKey = (institutionBased && institution != null) ? institution.getId().toString() : "global";
        return "BHT-" + typeKey + "-" + insKey + (year != null ? "-Y" + year : "");
    }

    public AdmissionNumber fetchNextAdmissionNumber(AdmissionType admissionType, Institution institution, boolean institutionBased) {
        if (institutionBased && institution == null) {
            throw new IllegalArgumentException("Institution is required when institutionBased is true.");
        }
        boolean shared = isBhtSeriesShared();
        Integer year = currentBhtCounterYear();
        String lockKey = getBhtLockKey(admissionType, institution, institutionBased, shared, year);
        ReentrantLock lock = lockMap.computeIfAbsent(lockKey, k -> new ReentrantLock());

        lock.lock();
        try {
            return fetchNextAdmissionNumberSynchronized(admissionType, institution, institutionBased, shared, year);
        } finally {
            lock.unlock();
        }
    }

    public Long peekNextAdmissionNumber(AdmissionType admissionType, Institution institution, boolean institutionBased) {
        if (institutionBased && institution == null) {
            throw new IllegalArgumentException("Institution is required when institutionBased is true.");
        }
        boolean shared = isBhtSeriesShared();
        Integer year = currentBhtCounterYear();
        String lockKey = getBhtLockKey(admissionType, institution, institutionBased, shared, year);
        ReentrantLock lock = lockMap.computeIfAbsent(lockKey, k -> new ReentrantLock());

        lock.lock();
        try {
            AdmissionNumber an = findAdmissionNumberRecord(admissionType, institution, institutionBased, shared, year);
            if (an == null) {
                // No counter yet: compute what the first number would be
                return seedLastAdmissionNumber(admissionType, institution, institutionBased, shared, year) + 1;
            } else {
                return effectiveLast(an, institution, institutionBased, shared, year) + 1;
            }
        } finally {
            lock.unlock();
        }
    }

    private AdmissionNumber newAdmissionNumberRow(AdmissionType admissionType, Institution institution,
            boolean institutionBased, boolean shared, Integer year) {
        AdmissionNumber an = new AdmissionNumber();
        if (!shared) {
            if (admissionType != null && admissionType.isGenerateSeparateAdmissionNumber()) {
                an.setAdmissionType(admissionType);
            }
            if (admissionType != null) {
                an.setAdmissionTypeEnum(admissionType.getAdmissionTypeEnum());
            }
        }
        if (institutionBased && institution != null) {
            an.setInstitution(institution);
        }
        an.setCounterYear(year);
        return an;
    }

    /**
     * The counter value to count on from. In a shared series it is never below
     * the highest counter in scope, whichever row was found: an old row with no
     * type and no enum (written by the per-type code) can match the shared
     * lookup while another counter is far ahead of it (#22142).
     */
    private Long effectiveLast(AdmissionNumber an, Institution institution, boolean institutionBased,
            boolean shared, Integer year) {
        Long last = an.getLastAdmissionNumber();
        if (last == null) {
            last = 0L;
        }
        if (shared) {
            Long max = findHighestExistingCounter(institution, institutionBased, year);
            if (max != null && max > last) {
                last = max;
            }
        }
        return last;
    }

    private AdmissionNumber fetchNextAdmissionNumberSynchronized(AdmissionType admissionType, Institution institution,
            boolean institutionBased, boolean shared, Integer year) {
        AdmissionNumber an = findAdmissionNumberRecord(admissionType, institution, institutionBased, shared, year);

        if (an == null) {
            // Self-initialize from the existing counters or admissions
            an = newAdmissionNumberRow(admissionType, institution, institutionBased, shared, year);
            an.setLastAdmissionNumber(seedLastAdmissionNumber(admissionType, institution, institutionBased, shared, year));
            admissionNumberFacade.createAndFlush(an);
        }

        // Database row lock, so another app server on the same database waits (#26694).
        an = lockCounterRow(an);
        if (an == null) {
            throw new IllegalStateException("The BHT counter row could not be read. Try again.");
        }

        // Increment
        Long last = effectiveLast(an, institution, institutionBased, shared, year);
        an.setLastAdmissionNumber(last + 1);
        admissionNumberFacade.editAndFlush(an);

        return an;
    }

    /**
     * Resets the stored counter for an admission-number series to an explicit
     * value (e.g. after staff manually correct a printed BHT/OPD-card number
     * and need the next auto-generated number to continue from the correction).
     * Uses the same lock as the generator methods so it serializes against an
     * in-flight fetchNextAdmissionNumber on this JVM, and the same cache-bypass
     * read (findAdmissionNumberRecord -> findFreshByJpql) / immediate-flush write
     * (createAndFlush/editAndFlush) already relied on elsewhere in this class, so
     * every app instance sees the correction on its very next generation call.
     * Acts on the series the generator would draw from now (shared and/or
     * current year, per the two BHT series keys).
     *
     * @param expectedLastAdmissionNumber compare-and-set precondition: the
     *        value the caller last observed (e.g. via {@link #peekNextAdmissionNumber}
     *        minus 1, or this method's own previous-value result). If non-null
     *        and it no longer matches the counter's current effective value
     *        (checked inside the same lock a normal generation call would use),
     *        the reset is rejected with a {@link java.util.ConcurrentModificationException}
     *        instead of silently rewinding the sequence past numbers already
     *        issued by a concurrent admission. Pass null to skip the check.
     * @return a two-element result: [0] = the previous effective lastAdmissionNumber
     *         value (Long, the self-initialized value when no counter
     *         row exists yet, matching what peekNextAdmissionNumber would report),
     *         [1] = the AdmissionNumber row's id (Long) so the caller can audit-log
     *         against the actual entity, not the AdmissionType.
     * @throws java.util.ConcurrentModificationException if expectedLastAdmissionNumber
     *         is supplied and does not match the counter's current effective value
     */
    public Object[] resetAdmissionNumber(AdmissionType admissionType, Institution institution,
            boolean institutionBased, Long newLastAdmissionNumber, Long expectedLastAdmissionNumber) {
        if (institutionBased && institution == null) {
            throw new IllegalArgumentException("Institution is required when institutionBased is true.");
        }
        boolean shared = isBhtSeriesShared();
        Integer year = currentBhtCounterYear();
        String lockKey = getBhtLockKey(admissionType, institution, institutionBased, shared, year);
        ReentrantLock lock = lockMap.computeIfAbsent(lockKey, k -> new ReentrantLock());
        lock.lock();
        try {
            AdmissionNumber an = lockCounterRow(
                    findAdmissionNumberRecord(admissionType, institution, institutionBased, shared, year));
            Long previous;
            if (an == null) {
                previous = seedLastAdmissionNumber(admissionType, institution, institutionBased, shared, year);
            } else {
                previous = effectiveLast(an, institution, institutionBased, shared, year);
            }

            if (expectedLastAdmissionNumber != null && !expectedLastAdmissionNumber.equals(previous)) {
                throw new java.util.ConcurrentModificationException(
                        "Counter changed since it was last read: expected " + expectedLastAdmissionNumber
                        + " but current value is " + previous);
            }

            if (an == null) {
                an = newAdmissionNumberRow(admissionType, institution, institutionBased, shared, year);
                an.setLastAdmissionNumber(newLastAdmissionNumber);
                admissionNumberFacade.createAndFlush(an);
            } else {
                an.setLastAdmissionNumber(newLastAdmissionNumber);
                admissionNumberFacade.editAndFlush(an);
            }
            return new Object[]{previous, an.getId()};
        } finally {
            lock.unlock();
        }
    }

    /**
     * Gives a cancelled admission's BHT number back to its series, so the next
     * admission reuses it (#24672). Only the last number issued can be given
     * back: if a later number has already been drawn, the counter is left alone
     * so the sequence never rewinds past a BHT in use.
     * Uses the current calendar year to pick the series when the yearly reset
     * is on; see the overload taking the admission's year.
     *
     * @param bhtLong the cancelled admission's counter value (0 when staff typed
     *        the BHT in by hand, which never came from the counter)
     * @return true when the counter was moved back by one
     */
    public boolean returnAdmissionNumber(AdmissionType admissionType, Institution institution,
            boolean institutionBased, long bhtLong) {
        return returnAdmissionNumber(admissionType, institution, institutionBased, bhtLong, null);
    }

    /**
     * As {@link #returnAdmissionNumber(AdmissionType, Institution, boolean, long)},
     * for an admission made in {@code admissionYear} (null means the current
     * year). When "Reset BHT Number Series Every Year" is on, the number goes
     * back to that year's series, never to the current year's.
     */
    public boolean returnAdmissionNumber(AdmissionType admissionType, Institution institution,
            boolean institutionBased, long bhtLong, Integer admissionYear) {
        if (bhtLong <= 0 || (institutionBased && institution == null)) {
            return false;
        }
        boolean shared = isBhtSeriesShared();
        Integer year = admissionYear != null ? bhtCounterYearFor(admissionYear) : currentBhtCounterYear();
        String lockKey = getBhtLockKey(admissionType, institution, institutionBased, shared, year);
        ReentrantLock lock = lockMap.computeIfAbsent(lockKey, k -> new ReentrantLock());
        lock.lock();
        try {
            AdmissionNumber an = lockCounterRow(
                    findAdmissionNumberRecord(admissionType, institution, institutionBased, shared, year));
            if (an == null || an.getLastAdmissionNumber() == null
                    || an.getLastAdmissionNumber() != bhtLong) {
                return false;
            }
            an.setLastAdmissionNumber(bhtLong - 1);
            admissionNumberFacade.editAndFlush(an);
            return true;
        } finally {
            lock.unlock();
        }
    }

    /**
     * Compare-and-set reset of an existing counter row, for the BHT Number
     * Management page. Rows there may carry only an admission type enum and/or
     * an institution, so the lock key is built from the row itself, in the same
     * format as {@link #getBhtLockKey}. A row with neither an admission type nor
     * an enum is the shared series.
     *
     * @return the previous lastAdmissionNumber
     * @throws java.util.ConcurrentModificationException if the counter no longer
     *         holds expectedLastAdmissionNumber
     */
    public Long resetAdmissionNumberRecord(AdmissionNumber row, Long newLastAdmissionNumber,
            Long expectedLastAdmissionNumber) {
        String typeKey;
        if (row.getAdmissionType() != null) {
            typeKey = "AT-" + (row.getAdmissionType().getId() != null ? row.getAdmissionType().getId().toString() : "null");
        } else if (row.getAdmissionTypeEnum() != null) {
            typeKey = "ATE-" + row.getAdmissionTypeEnum().name();
        } else {
            typeKey = "SHARED";
        }
        String insKey = row.getInstitution() != null ? row.getInstitution().getId().toString() : "global";
        String lockKey = "BHT-" + typeKey + "-" + insKey + (row.getCounterYear() != null ? "-Y" + row.getCounterYear() : "");
        ReentrantLock lock = lockMap.computeIfAbsent(lockKey, k -> new ReentrantLock());
        lock.lock();
        try {
            HashMap<String, Object> hm = new HashMap<>();
            hm.put("id", row.getId());
            AdmissionNumber an = lockCounterRow(admissionNumberFacade.findFreshByJpql(
                    "SELECT an FROM AdmissionNumber an WHERE an.id=:id", hm));
            if (an == null) {
                throw new java.util.ConcurrentModificationException("Counter record no longer exists.");
            }
            Long previous = an.getLastAdmissionNumber();
            if (expectedLastAdmissionNumber != null && !expectedLastAdmissionNumber.equals(previous)) {
                throw new java.util.ConcurrentModificationException(
                        "Counter changed since it was last read: expected " + expectedLastAdmissionNumber
                        + " but current value is " + previous);
            }
            an.setLastAdmissionNumber(newLastAdmissionNumber);
            admissionNumberFacade.editAndFlush(an);
            return previous;
        } finally {
            lock.unlock();
        }
    }

    /**
     * Takes a database row lock (PESSIMISTIC_WRITE) on a counter row and returns
     * the row read fresh under that lock (#26694). The JVM lock above serializes
     * callers on one app server only; this lock also makes another app server on
     * the same database wait. Each public counter method runs in its own
     * transaction (the callers are CDI beans), so the lock is released when the
     * method returns. A new row that is not yet saved has nothing to lock.
     *
     * @return the locked row, the same row when it has no id, null when the row
     *         is null or no longer exists
     */
    AdmissionNumber lockCounterRow(AdmissionNumber an) {
        if (an == null || an.getId() == null) {
            return an;
        }
        return admissionNumberFacade.findWithLock(an.getId());
    }

    private AdmissionNumber findAdmissionNumberRecord(AdmissionType admissionType, Institution institution,
            boolean institutionBased, boolean shared, Integer year) {
        StringBuilder sql = new StringBuilder("SELECT an FROM AdmissionNumber an WHERE an.retired=false");
        HashMap<String, Object> hm = new HashMap<>();

        appendSeriesScope(sql, hm, admissionType, shared);

        if (institutionBased && institution != null) {
            sql.append(" AND an.institution=:ins");
            hm.put("ins", institution);
        } else {
            sql.append(" AND an.institution IS NULL");
        }

        if (year != null) {
            sql.append(" AND an.counterYear=:yr");
            hm.put("yr", year);
        } else {
            sql.append(" AND an.counterYear IS NULL");
        }

        return admissionNumberFacade.findFreshByJpql(sql.toString(), hm);
    }

    private void appendSeriesScope(StringBuilder sql, HashMap<String, Object> hm,
            AdmissionType admissionType, boolean shared) {
        if (shared) {
            // One series for every admission type: the row carries neither a type nor an enum.
            sql.append(" AND an.admissionType IS NULL AND an.admissionTypeEnum IS NULL");
        } else if (admissionType != null && admissionType.isGenerateSeparateAdmissionNumber()) {
            sql.append(" AND an.admissionType=:adType");
            hm.put("adType", admissionType);
        } else {
            sql.append(" AND an.admissionType IS NULL");
            if (admissionType != null && admissionType.getAdmissionTypeEnum() != null) {
                sql.append(" AND an.admissionTypeEnum=:adTypeEnum");
                hm.put("adTypeEnum", admissionType.getAdmissionTypeEnum());
            } else {
                sql.append(" AND an.admissionTypeEnum IS NULL");
            }
        }
    }

    /**
     * True when the series (same type scope and institution scope) already has
     * a row for some calendar year, i.e. the yearly reset has been running.
     */
    private boolean hasYearlyRow(AdmissionType admissionType, Institution institution,
            boolean institutionBased, boolean shared) {
        StringBuilder sql = new StringBuilder("SELECT an FROM AdmissionNumber an WHERE an.retired=false"
                + " AND an.counterYear IS NOT NULL");
        HashMap<String, Object> hm = new HashMap<>();
        if (!shared) {
            appendSeriesScope(sql, hm, admissionType, false);
        }
        // Shared: a yearly row of any admission type counts, as the shared
        // series takes the highest counter in scope.
        if (institutionBased && institution != null) {
            sql.append(" AND an.institution=:ins");
            hm.put("ins", institution);
        } else {
            sql.append(" AND an.institution IS NULL");
        }
        return admissionNumberFacade.findFreshByJpql(sql.toString(), hm) != null;
    }

    /**
     * The lastAdmissionNumber a series starts from when it has no counter row.
     * <ul>
     * <li>Per-type, no yearly reset: the existing admission count plus the
     * admission type's addition (unchanged behaviour).</li>
     * <li>Shared, no yearly reset: the highest existing counter in the same
     * institution scope, so numbers never go lower; with no counter yet, the
     * admission count.</li>
     * <li>Yearly reset: the higher of the admissions already made this year (0 in
     * a new year) and, when the number is printed as before (type code or BHT,
     * then year, then number), the lifetime counter of the same scope. The
     * lifetime counter is used only for the first yearly row of the scope (the
     * key was switched on mid-year, and this year's numbers were issued from the
     * lifetime counter under the same text prefix); once a yearly row exists, a
     * new year starts from its admission count, so the series resets. In the
     * year-and-number format the text prefix is new, so only this year's
     * admissions count. The type's addition is not applied (it belongs to the
     * lifetime count).</li>
     * </ul>
     */
    private Long seedLastAdmissionNumber(AdmissionType admissionType, Institution institution,
            boolean institutionBased, boolean shared, Integer year) {
        if (year == null) {
            if (shared) {
                Long max = findHighestExistingCounter(institution, institutionBased, null);
                if (max != null) {
                    return max;
                }
            }
            Long count = computeAdmissionCount(admissionType, institution, institutionBased, shared, null);
            long addition = (!shared && admissionType != null) ? admissionType.getAdditionToCount() : 0;
            return count + addition;
        }

        long seed = computeAdmissionCount(admissionType, institution, institutionBased, shared, year);
        if (shared) {
            Long sameYear = findHighestExistingCounter(institution, institutionBased, year);
            if (sameYear != null && sameYear > seed) {
                seed = sameYear;
            }
        }
        if (!isBhtYearAndNumberOnly() && !hasYearlyRow(admissionType, institution, institutionBased, shared)) {
            Long lifetime;
            if (shared) {
                lifetime = findHighestExistingCounter(institution, institutionBased, null);
            } else {
                AdmissionNumber row = findAdmissionNumberRecord(admissionType, institution, institutionBased, false, null);
                lifetime = row != null ? row.getLastAdmissionNumber() : null;
            }
            if (lifetime != null && lifetime > seed) {
                seed = lifetime;
            }
        }
        return seed;
    }

    private Long findHighestExistingCounter(Institution institution, boolean institutionBased, Integer year) {
        StringBuilder sql = new StringBuilder("SELECT an FROM AdmissionNumber an WHERE an.retired=false"
                + " AND an.lastAdmissionNumber IS NOT NULL");
        HashMap<String, Object> hm = new HashMap<>();
        if (institutionBased && institution != null) {
            sql.append(" AND an.institution=:ins");
            hm.put("ins", institution);
        } else {
            sql.append(" AND an.institution IS NULL");
        }
        if (year != null) {
            sql.append(" AND an.counterYear=:yr");
            hm.put("yr", year);
        } else {
            sql.append(" AND an.counterYear IS NULL");
        }
        sql.append(" ORDER BY an.lastAdmissionNumber DESC");
        AdmissionNumber highest = admissionNumberFacade.findFreshByJpql(sql.toString(), hm);
        return highest != null ? highest.getLastAdmissionNumber() : null;
    }

    private Long computeAdmissionCount(AdmissionType admissionType, Institution institution,
            boolean institutionBased, boolean shared, Integer year) {
        StringBuilder sql = new StringBuilder("SELECT count(a.id) FROM Admission a WHERE 1=1");
        HashMap<String, Object> hm = new HashMap<>();

        if (!shared) {
            if (admissionType != null) {
                if (admissionType.isGenerateSeparateAdmissionNumber()) {
                    sql.append(" AND a.admissionType=:adType");
                    hm.put("adType", admissionType);
                } else {
                    sql.append(" AND a.admissionType.admissionTypeEnum=:adTypeEnum");
                    hm.put("adTypeEnum", admissionType.getAdmissionTypeEnum());
                }
            } else {
                sql.append(" AND a.admissionType.admissionTypeEnum IS NULL");
            }
        }

        if (institutionBased && institution != null) {
            sql.append(" AND a.institution=:ins");
            hm.put("ins", institution);
        }

        if (year != null) {
            Calendar c = Calendar.getInstance();
            c.clear();
            c.set(year, Calendar.JANUARY, 1, 0, 0, 0);
            Date from = c.getTime();
            c.set(year + 1, Calendar.JANUARY, 1, 0, 0, 0);
            Date to = c.getTime();
            sql.append(" AND a.createdAt>=:fromDate AND a.createdAt<:toDate");
            hm.put("fromDate", from);
            hm.put("toDate", to);
        }

        Long count = admissionFacade.countByJpql(sql.toString(), hm, TemporalType.TIMESTAMP);
        return (count != null) ? count : 0L;
    }

}
