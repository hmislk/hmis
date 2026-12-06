package com.divudi.service;

import com.divudi.bean.common.ConfigOptionApplicationController;
import com.divudi.core.util.JsfUtil;
import com.divudi.core.data.HistoryType;
import com.divudi.core.entity.Bill;
import com.divudi.core.entity.Department;
import com.divudi.core.entity.Institution;
import com.divudi.core.entity.Patient;
import com.divudi.core.entity.PatientDeposit;
import com.divudi.core.entity.PatientDepositHistory;
import com.divudi.core.entity.Payment;
import com.divudi.core.entity.WebUser;
import com.divudi.core.facade.PatientDepositFacade;
import com.divudi.core.facade.PatientDepositHistoryFacade;
import com.divudi.core.facade.PatientFacade;
import java.util.Date;
import java.util.HashMap;
import java.util.Map;
import javax.ejb.EJB;
import javax.ejb.Stateless;
import javax.inject.Inject;

/**
 *
 * @author M H Buddhika Ariyaratne, buddhika.ari@gmail.com
 *
 */
@Stateless
public class PatientDepositService {

    @EJB
    private PatientDepositFacade patientDepositFacade;
    @EJB
    private PatientFacade patientFacade;
    @EJB
    PatientDepositHistoryFacade patientDepositHistoryFacade;
    @Inject
    ConfigOptionApplicationController configOptionApplicationController;

    /**
     * True when each department has its own deposit row; false when a patient
     * has one deposit row. Same setting as getDepositOfThePatient.
     */
    public boolean isDepartmentSpecificDeposits() {
        return configOptionApplicationController.getBooleanValueByKey(
                "Patient Deposits are Department Specific", false);
    }

    /**
     * Writes a history row for a move of deposit balance between two patients
     * (patient merge or unmerge). No bill. Uses the department and institution
     * of the deposit row.
     */
    public PatientDepositHistory writeTransferHistory(PatientDeposit pd, WebUser creater,
            double before, double after, double value) {
        PatientDepositHistory row = buildTransferHistory(pd, creater, before, after, value);
        // Flush at once: the caller needs the generated id.
        patientDepositHistoryFacade.createAndFlush(row);
        return row;
    }

    /** Builds the transfer history row; it is not saved. */
    public PatientDepositHistory buildTransferHistory(PatientDeposit pd, WebUser creater,
            double before, double after, double value) {
        Institution institution = pd.getInstitution();
        if (institution == null && pd.getDepartment() != null) {
            institution = pd.getDepartment().getInstitution();
        }
        return buildHistoryRow(HistoryType.PatientDepositTransfer, pd, null, creater,
                pd.getDepartment(), institution, before, after, value);
    }

    public PatientDeposit getDepositOfThePatient(Patient p, Department d) {
        Map m = new HashMap<>();
        boolean departmentSpecificDeposits = configOptionApplicationController.getBooleanValueByKey(
                "Patient Deposits are Department Specific", false
        );

        String jpql = "select pd from PatientDeposit pd"
                + " where pd.patient.id=:pt "
                + (departmentSpecificDeposits ? " and pd.department.id=:dep " : "")
                + " and pd.retired=:ret order by pd.id";

        m.put("pt", p.getId());
        if (departmentSpecificDeposits) {
            m.put("dep", d.getId());
        }
        m.put("ret", false);

        PatientDeposit pd = patientDepositFacade.findFirstByJpql(jpql, m);

        save(p);

        // Refresh patient to ensure it's in current UnitOfWork
        Patient managedPatient = patientFacade.find(p.getId());

        if (pd == null) {
            pd = new PatientDeposit();
            pd.setBalance(0.0);
            pd.setPatient(managedPatient);
            pd.setDepartment(d);
            pd.setInstitution(d.getInstitution());
            pd.setSite(d.getSite());
            pd.setCreatedAt(new Date());
            patientDepositFacade.create(pd);
        }
        return pd;
    }

    private void save(Patient p) {
        if (p == null) {
            return;
        }
        if (p.getId() == null) {
            patientFacade.create(p);
        } else {
            patientFacade.edit(p);
        }
    }

    public void updateBalance(Payment p, PatientDeposit pd) {
        switch (p.getBill().getBillTypeAtomic()) {
            case PATIENT_DEPOSIT:
                handleInPayment(p, pd);
                break;

            case PATIENT_DEPOSIT_REFUND:
                handleOutPayment(p, pd);
                break;

            case OPD_BATCH_BILL_WITH_PAYMENT:
            case PACKAGE_OPD_BATCH_BILL_WITH_PAYMENT:
            case INWARD_APPOINTMENT_BILL:
                handleOutPayment(p, pd);
                break;

            case PHARMACY_RETAIL_SALE:
            case PHARMACY_WHOLESALE:
                handleOutPayment(p, pd);
                break;

            case PHARMACY_RETAIL_SALE_PREBILL_SETTLED_AT_CASHIER:
                handleOutPayment(p, pd);
                break;

            case PHARMACY_RETAIL_SALE_CANCELLED:
            case PHARMACY_WHOLESALE_CANCELLED:
                handleInPayment(p, pd);
                break;

            case PHARMACY_RETAIL_SALE_REFUND:
            case PHARMACY_RETAIL_SALE_RETURN_ITEMS_AND_PAYMENTS:
            case PHARMACY_RETAIL_SALE_RETURN_ITEM_PAYMENTS:
            case PHARMACY_WHOLESALE_REFUND:
                handleInPayment(p, pd);
                break;

            case OPD_BATCH_BILL_CANCELLATION:
            case PACKAGE_OPD_BATCH_BILL_CANCELLATION:
            case PACKAGE_OPD_BILL_CANCELLATION:
            case PACKAGE_OPD_BILL_REFUND:
            case INWARD_APPOINTMENT_CANCEL_BILL:
                handleInPayment(p, pd);
                break;

            case OPD_BILL_CANCELLATION:
                handleInPayment(p, pd);
                break;

            case OPD_BILL_REFUND:
                handleInPayment(p, pd);
                break;

            case PATIENT_DEPOSIT_CANCELLED:
                handleOutPayment(p, pd);
                break;

            case INWARD_PAYMENT:
            case INWARD_DEPOSIT:
                handleOutPayment(p, pd);
                break;

            case INWARD_PAYMENT_CANCELLATION:
            case INWARD_DEPOSIT_CANCELLATION:
                handleInPayment(p, pd);
                break;
                
            default:
                throw new AssertionError();
        }
    }

    public void updateBalance(Bill b, PatientDeposit pd) {
        switch (b.getBillTypeAtomic()) {
            case PATIENT_DEPOSIT:
                handlePatientDepositBill(b, pd);
                break;

            case PATIENT_DEPOSIT_REFUND:
                handlePatientDepositBillReturn(b, pd);
                break;

            case OPD_BATCH_BILL_WITH_PAYMENT:
            case PACKAGE_OPD_BATCH_BILL_WITH_PAYMENT:
                handleOPDBill(b, pd);
                break;

            case PHARMACY_RETAIL_SALE:
            case PHARMACY_WHOLESALE:
                handleOPDBill(b, pd);
                break;

            case PHARMACY_RETAIL_SALE_PREBILL_SETTLED_AT_CASHIER:
                handleOPDBill(b, pd);
                break;

            case PHARMACY_RETAIL_SALE_CANCELLED:
            case PHARMACY_WHOLESALE_CANCELLED:
                handleOPDBillCancel(b, pd);
                break;

            case PHARMACY_RETAIL_SALE_REFUND:
            case PHARMACY_WHOLESALE_REFUND:
                handleOPDBillCancel(b, pd);
                break;

            case OPD_BATCH_BILL_CANCELLATION:
            case PACKAGE_OPD_BATCH_BILL_CANCELLATION:
            case PACKAGE_OPD_BILL_CANCELLATION:
            case PACKAGE_OPD_BILL_REFUND:
                handleOPDBillCancel(b, pd);
                break;

            case OPD_BILL_CANCELLATION:
                handleOPDBillCancel(b, pd);
                break;

            case OPD_BILL_REFUND:
                handleOPDBillCancel(b, pd);
                break;

            case PATIENT_DEPOSIT_CANCELLED:
                handlePatientDepositBillCancel(b, pd);
                break;
                
            default:
                throw new AssertionError();
        }
    }

    public void handlePatientDepositBill(Bill b, PatientDeposit pd) {
        double[] ba = new double[2];
        PatientDeposit locked = applyToStoredBalance(pd, (b.getNetTotal()), ba);
        Double beforeBalance = ba[0];
        Double afterBalance = ba[1];
        JsfUtil.addSuccessMessage("Balance Updated.");
        createPatientDepositHitory(HistoryType.PatientDeposit, locked, b, beforeBalance, afterBalance, Math.abs(b.getNetTotal()));
    }

    public void handlePatientDepositBillReturn(Bill b, PatientDeposit pd) {
        double[] ba = new double[2];
        PatientDeposit locked = applyToStoredBalance(pd, 0 - (Math.abs(b.getNetTotal())), ba);
        Double beforeBalance = ba[0];
        Double afterBalance = ba[1];
        JsfUtil.addSuccessMessage("Balance Updated.");
        createPatientDepositHitory(HistoryType.PatientDepositReturn, locked, b, beforeBalance, afterBalance, 0 - Math.abs(b.getNetTotal()));
    }

    public void handlePatientDepositBillCancel(Bill b, PatientDeposit pd) {
        double[] ba = new double[2];
        PatientDeposit locked = applyToStoredBalance(pd, 0 - (Math.abs(b.getNetTotal())), ba);
        Double beforeBalance = ba[0];
        Double afterBalance = ba[1];
        JsfUtil.addSuccessMessage("Balance Updated.");
        createPatientDepositHitory(HistoryType.PatientDepositCancel, locked, b, beforeBalance, afterBalance, 0 - Math.abs(b.getNetTotal()));
    }

    public void handleOPDBill(Bill b, PatientDeposit pd) {
        double[] ba = new double[2];
        PatientDeposit locked = applyToStoredBalance(pd, 0 - (Math.abs(b.getNetTotal())), ba);
        Double beforeBalance = ba[0];
        Double afterBalance = ba[1];
        JsfUtil.addSuccessMessage("Balance Updated.");
        createPatientDepositHitory(HistoryType.PatientDepositUtilization, locked, b, beforeBalance, afterBalance, 0 - Math.abs(b.getNetTotal()));
    }

    /**
     * Takes an amount of the stated size from the deposit and writes the history
     * row. Used where the amount is known from the payment screen, not from the
     * bill total (OPD pre-bill settle, #26260).
     */
    public void handleUtilization(Bill b, PatientDeposit pd, double amount) {
        double[] ba = new double[2];
        PatientDeposit locked = applyToStoredBalance(pd, 0 - (Math.abs(amount)), ba);
        Double beforeBalance = ba[0];
        Double afterBalance = ba[1];
        createPatientDepositHitory(HistoryType.PatientDepositUtilization, locked, b, beforeBalance, afterBalance, 0 - Math.abs(amount));
    }

    /**
     * Re-reads the stored deposit row under a lock, adds the delta to the stored balance, saves it,
     * and copies the new balance to the page object. A stale page copy cannot overwrite the stored
     * balance. ba receives the balance before and after. Returns the locked row.
     */
    PatientDeposit applyToStoredBalance(PatientDeposit pd, double delta, double[] ba) {
        PatientDeposit locked = lockedCopyOf(pd);
        double before = balanceOf(locked);
        double after = before + delta;
        locked.setBalance(after);
        patientDepositFacade.edit(locked);
        pd.setBalance(after);
        ba[0] = before;
        ba[1] = after;
        return locked;
    }

    static final double TOLERANCE = 0.01;

    /**
     * Hardening, tracked under #26265.
     *
     * @throws PatientDepositException when the balance does not cover the amount
     */
    public PatientDepositTake takeFromDepositLocked(Patient patient, Department department, double amount,
            double creditLimit, WebUser creater, Institution institution) {
        return takeLocked(getDepositOfThePatient(patient, department), amount, creditLimit, creater, department, institution);
    }

    PatientDepositTake takeLocked(PatientDeposit found, double amount, double creditLimit,
            WebUser creater, Department department, Institution institution) {
        PatientDeposit pd = lockedCopyOf(found);
        double taken = Math.abs(amount);
        requireCover(pd, taken, creditLimit);
        double before = balanceOf(pd);
        pd.setBalance(before - taken);
        patientDepositFacade.edit(pd);
        PatientDepositTake take = new PatientDepositTake(pd, taken, before, before - taken, creditLimit);
        take.setWriter(creater, department, institution);
        take.setHistoryRow(writeHistoryRow(HistoryType.PatientDepositUtilization, pd, null, creater, department,
                institution, before, before - taken, 0 - taken));
        return take;
    }

    /**
     * Hardening, tracked under #26265.
     */
    public void linkTakeHistory(PatientDepositTake take, Bill bill) {
        PatientDepositHistory row = take.getHistoryRow();
        if (row == null) {
            return;
        }
        row.setBill(bill);
        patientDepositHistoryFacade.edit(row);
        take.setHistoryBill(bill);
    }

    /**
     * Hardening, tracked under #26265.
     */
    public double reconcileTake(PatientDepositTake take, double billTotal) {
        double total = Math.abs(billTotal);
        double delta = total - take.getAmount();
        if (Math.abs(delta) <= TOLERANCE) {
            return 0.0;
        }
        PatientDeposit pd = lockedCopyOf(take.getDeposit());
        double shortfall = 0.0;
        if (delta > 0) {
            double room = Math.max(0.0, balanceOf(pd) + Math.abs(take.getCreditLimit()));
            if (delta > room) {
                shortfall = delta - room;
                delta = room;
            }
        }
        if (delta == 0.0) {
            return shortfall;
        }
        pd.setBalance(balanceOf(pd) - delta);
        patientDepositFacade.edit(pd);
        take.setAmount(take.getAmount() + delta);
        take.setBalanceAfter(take.getBalanceAfter() - delta);
        PatientDepositHistory row = take.getHistoryRow();
        if (row != null) {
            row.setTransactionValue(0 - take.getAmount());
            row.setBalanceAfterTransaction(take.getBalanceAfter());
            patientDepositHistoryFacade.edit(row);
        }
        return shortfall;
    }

    /**
     * Hardening, tracked under #26265.
     */
    public void giveBackLocked(PatientDepositTake take) {
        if (take == null || !take.canGiveBack()) {
            return;
        }
        PatientDeposit pd = lockedCopyOf(take.getDeposit());
        double before = balanceOf(pd);
        double after = before + take.getAmount();
        pd.setBalance(after);
        patientDepositFacade.edit(pd);
        writeHistoryRow(HistoryType.PatientDepositUtilizationCancel, pd, take.getHistoryBill(), take.getCreater(),
                take.getDepartment(), take.getInstitution(), before, after, take.getAmount());
        take.setGivenBack(true);
    }

    private static double balanceOf(PatientDeposit pd) {
        return pd.getBalance() == null ? 0.0 : pd.getBalance();
    }

    /**
     * Loads the deposit record. Hardening, tracked under #26265.
     */
    public PatientDeposit lockedCopyOf(PatientDeposit found) {
        if (found == null || found.getId() == null) {
            return found;
        }
        PatientDeposit pd = patientDepositFacade.findWithLock(found.getId());
        return pd == null ? found : pd;
    }

    void requireCover(PatientDeposit pd, double amount, double creditLimit) {
        if (amount > balanceOf(pd) + Math.abs(creditLimit) + TOLERANCE) {
            throw new PatientDepositException("No Sufficient Patient Deposit");
        }
    }

    public void handleInPayment(Payment p, PatientDeposit pd) {
        double[] ba = new double[2];
        PatientDeposit locked = applyToStoredBalance(pd, (Math.abs(p.getPaidValue())), ba);
        Double beforeBalance = ba[0];
        Double afterBalance = ba[1];
        JsfUtil.addSuccessMessage("Balance Updated.");
        createPatientDepositHitory(HistoryType.PatientDepositUtilization, locked, p.getBill(), beforeBalance, afterBalance,  Math.abs(p.getPaidValue()));
    }

    public void handleOutPayment(Payment p, PatientDeposit pd) {
        double[] ba = new double[2];
        PatientDeposit locked = applyToStoredBalance(pd, 0 - (Math.abs( p.getPaidValue())), ba);
        Double beforeBalance = ba[0];
        Double afterBalance = ba[1];
        JsfUtil.addSuccessMessage("Balance Updated.");
        createPatientDepositHitory(HistoryType.PatientDepositUtilization, locked, p.getBill(), beforeBalance, afterBalance,  0 - Math.abs(p.getPaidValue()));
    }

    /**
     * Gives back to Patient.runningBalance what an OPD bill paid by a single
     * Patient Deposit method took from it at settle (#26260). Call it with the
     * cancellation bill, beside updateBalance, which restores the deposit record.
     */
    public void restoreRunningBalanceOnCancel(Bill cancellationBill) {
        if (cancellationBill == null || cancellationBill.getPatient() == null || cancellationBill.getPatient().getId() == null) {
            return;
        }
        Patient pt = patientFacade.findWithoutCache(cancellationBill.getPatient().getId());
        if (pt == null) {
            return;
        }
        double amount = Math.abs(cancellationBill.getNetTotal());
        double before = pt.getRunningBalance() == null ? 0.0 : pt.getRunningBalance();
        pt.setRunningBalance(before + amount);
        patientFacade.edit(pt);
    }

    public void handleOPDBillCancel(Bill b, PatientDeposit pd) {
        double[] ba = new double[2];
        PatientDeposit locked = applyToStoredBalance(pd, (Math.abs(b.getNetTotal())), ba);
        Double beforeBalance = ba[0];
        Double afterBalance = ba[1];
        JsfUtil.addSuccessMessage("Balance Updated.");
        createPatientDepositHitory(HistoryType.PatientDepositUtilizationCancel, locked, b, beforeBalance, afterBalance, Math.abs(b.getNetTotal()));
    }

    public void handleOPDBillRefund(Bill b, PatientDeposit pd) {
        double[] ba = new double[2];
        PatientDeposit locked = applyToStoredBalance(pd, (Math.abs(b.getNetTotal())), ba);
        Double beforeBalance = ba[0];
        Double afterBalance = ba[1];
        JsfUtil.addSuccessMessage("Balance Updated.");
        createPatientDepositHitory(HistoryType.PatientDepositUtilizationReturn, locked, b, beforeBalance, afterBalance, Math.abs(b.getNetTotal()));
    }

    public void createPatientDepositHitory(HistoryType ht, PatientDeposit pd, Bill b, Double beforeBalance, Double afterBalance, Double transactionValue) {
        writeHistoryRow(ht, pd, b, b.getCreater(), b.getDepartment(), b.getInstitution(), beforeBalance, afterBalance, transactionValue);
    }

    PatientDepositHistory writeHistoryRow(HistoryType ht, PatientDeposit pd, Bill b, WebUser creater,
            Department department, Institution institution,
            Double beforeBalance, Double afterBalance, Double transactionValue) {
        PatientDepositHistory pdh = buildHistoryRow(ht, pd, b, creater, department, institution,
                beforeBalance, afterBalance, transactionValue);
        patientDepositHistoryFacade.create(pdh);
        return pdh;
    }

    private PatientDepositHistory buildHistoryRow(HistoryType ht, PatientDeposit pd, Bill b, WebUser creater,
            Department department, Institution institution,
            Double beforeBalance, Double afterBalance, Double transactionValue) {
        PatientDepositHistory pdh = new PatientDepositHistory();
        pdh.setPatientDeposit(pd);
        pdh.setBill(b);
        pdh.setHistoryType(ht);
        pdh.setBalanceBeforeTransaction(beforeBalance);
        pdh.setTransactionValue(transactionValue);
        pdh.setBalanceAfterTransaction(afterBalance);
        pdh.setCreater(creater);
        pdh.setCreatedAt(new Date());
        pdh.setDepartment(department);
        pdh.setInstitution(institution);

        // Set site from department
        Institution site = null;
        if (department != null && department.getSite() != null) {
            site = department.getSite();
        }
        pdh.setSite(site);

        // Calculate and set this patient's aggregate balances
        Patient patient = pd.getPatient();
        pdh.setPatientDepositBalanceForSite(calculatePatientBalanceForSite(patient, site));
        pdh.setPatientDepositBalanceForInstitution(calculatePatientBalanceForInstitution(patient, institution));
        pdh.setPatientDepositBalanceForAllInstitutions(calculatePatientBalanceGlobal(patient));

        // Calculate and set all patients' aggregate balances
        pdh.setAllPatientsDepositBalanceForDepartment(calculateAllPatientsBalanceForDepartment(department));
        pdh.setAllPatientsDepositBalanceForSite(calculateAllPatientsBalanceForSite(site));
        pdh.setAllPatientsDepositBalanceForInstitution(calculateAllPatientsBalanceForInstitution(institution));
        pdh.setAllPatientsDepositBalanceForAllInstitutions(calculateAllPatientsBalanceGlobal());

        return pdh;
    }

    // ============================================
    // THIS PATIENT'S BALANCE CALCULATION METHODS
    // ============================================

    /**
     * Calculate this patient's total deposit balance across all departments in a site.
     */
    private Double calculatePatientBalanceForSite(Patient patient, Institution site) {
        if (patient == null || site == null) {
            return 0.0;
        }
        String jpql = "SELECT COALESCE(SUM(pd.balance), 0) FROM PatientDeposit pd "
                + "WHERE pd.patient = :patient "
                + "AND pd.site = :site "
                + "AND pd.retired = false";
        Map<String, Object> m = new HashMap<>();
        m.put("patient", patient);
        m.put("site", site);
        return patientDepositFacade.findDoubleByJpql(jpql, m);
    }

    /**
     * Calculate this patient's total deposit balance across all departments in an institution.
     */
    private Double calculatePatientBalanceForInstitution(Patient patient, Institution institution) {
        if (patient == null || institution == null) {
            return 0.0;
        }
        String jpql = "SELECT COALESCE(SUM(pd.balance), 0) FROM PatientDeposit pd "
                + "WHERE pd.patient = :patient "
                + "AND pd.institution = :institution "
                + "AND pd.retired = false";
        Map<String, Object> m = new HashMap<>();
        m.put("patient", patient);
        m.put("institution", institution);
        return patientDepositFacade.findDoubleByJpql(jpql, m);
    }

    /**
     * Calculate this patient's total deposit balance globally (no filter).
     */
    private Double calculatePatientBalanceGlobal(Patient patient) {
        if (patient == null) {
            return 0.0;
        }
        String jpql = "SELECT COALESCE(SUM(pd.balance), 0) FROM PatientDeposit pd "
                + "WHERE pd.patient = :patient "
                + "AND pd.retired = false";
        Map<String, Object> m = new HashMap<>();
        m.put("patient", patient);
        return patientDepositFacade.findDoubleByJpql(jpql, m);
    }

    // ============================================
    // ALL PATIENTS' BALANCE CALCULATION METHODS
    // ============================================

    /**
     * Calculate sum of ALL patients' deposit balances for a department.
     */
    private Double calculateAllPatientsBalanceForDepartment(Department department) {
        if (department == null) {
            return 0.0;
        }
        String jpql = "SELECT COALESCE(SUM(pd.balance), 0) FROM PatientDeposit pd "
                + "WHERE pd.department = :department "
                + "AND pd.retired = false";
        Map<String, Object> m = new HashMap<>();
        m.put("department", department);
        return patientDepositFacade.findDoubleByJpql(jpql, m);
    }

    /**
     * Calculate sum of ALL patients' deposit balances for a site.
     */
    private Double calculateAllPatientsBalanceForSite(Institution site) {
        if (site == null) {
            return 0.0;
        }
        String jpql = "SELECT COALESCE(SUM(pd.balance), 0) FROM PatientDeposit pd "
                + "WHERE pd.site = :site "
                + "AND pd.retired = false";
        Map<String, Object> m = new HashMap<>();
        m.put("site", site);
        return patientDepositFacade.findDoubleByJpql(jpql, m);
    }

    /**
     * Calculate sum of ALL patients' deposit balances for an institution.
     */
    private Double calculateAllPatientsBalanceForInstitution(Institution institution) {
        if (institution == null) {
            return 0.0;
        }
        String jpql = "SELECT COALESCE(SUM(pd.balance), 0) FROM PatientDeposit pd "
                + "WHERE pd.institution = :institution "
                + "AND pd.retired = false";
        Map<String, Object> m = new HashMap<>();
        m.put("institution", institution);
        return patientDepositFacade.findDoubleByJpql(jpql, m);
    }

    /**
     * Calculate sum of ALL patients' deposit balances globally.
     */
    private Double calculateAllPatientsBalanceGlobal() {
        String jpql = "SELECT COALESCE(SUM(pd.balance), 0) FROM PatientDeposit pd "
                + "WHERE pd.retired = false";
        Map<String, Object> m = new HashMap<>();
        return patientDepositFacade.findDoubleByJpql(jpql, m);
    }

}
