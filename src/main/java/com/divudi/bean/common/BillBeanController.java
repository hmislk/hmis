/*
 * Dr M H B Ariyaratne
 * buddhika.ari@gmail.com
 */
package com.divudi.bean.common;

import com.divudi.core.util.JsfUtil;
import com.divudi.bean.collectingCentre.CollectingCentreBillController;
import com.divudi.bean.inward.InwardBeanController;
import com.divudi.bean.lab.LabTestHistoryController;
import com.divudi.core.data.BillFeeBundleEntry;
import com.divudi.core.data.BillType;
import com.divudi.core.data.BillTypeAtomic;
import com.divudi.core.data.FeeType;
import com.divudi.core.data.InstitutionType;
import com.divudi.core.data.OpdBillingStrategy;
import com.divudi.core.data.PaymentMethod;
import com.divudi.core.data.PaymentType;
import static com.divudi.core.data.SessionNumberType.ByCategory;
import com.divudi.core.data.dataStructure.ComponentDetail;
import com.divudi.core.data.dataStructure.PaymentMethodData;
import com.divudi.core.data.dto.BillItemDTO;
import com.divudi.core.data.inward.InwardChargeType;
import com.divudi.core.data.inward.SurgeryBillType;
import com.divudi.core.data.lab.PatientInvestigationStatus;
import com.divudi.ejb.ServiceSessionBean;
import com.divudi.service.StaffService;
import com.divudi.core.entity.Bill;
import com.divudi.core.entity.BillComponent;
import com.divudi.core.entity.BillEntry;
import com.divudi.core.entity.BillFee;
import com.divudi.core.entity.BillItem;
import com.divudi.core.entity.BillSession;
import com.divudi.core.entity.BilledBill;
import com.divudi.core.entity.CancelledBill;
import com.divudi.core.entity.Category;
import com.divudi.core.entity.Department;
import com.divudi.core.entity.Fee;
import com.divudi.core.entity.Institution;
import com.divudi.core.entity.Item;
import com.divudi.core.entity.ItemFee;
import com.divudi.core.entity.PackageFee;
import com.divudi.core.entity.PackageItem;
import com.divudi.core.entity.Packege;
import com.divudi.core.entity.PatientEncounter;
import com.divudi.core.entity.Payment;
import com.divudi.core.entity.PaymentScheme;
import com.divudi.core.entity.PreBill;
import com.divudi.core.entity.PriceMatrix;
import com.divudi.core.entity.RefundBill;
import com.divudi.core.entity.Staff;
import com.divudi.core.entity.WebUser;
import com.divudi.core.entity.inward.AdmissionType;
import com.divudi.core.entity.inward.EncounterComponent;
import com.divudi.core.entity.lab.Investigation;
import com.divudi.core.entity.lab.PatientInvestigation;
import com.divudi.core.entity.membership.AllowedPaymentMethod;
import com.divudi.core.entity.membership.PaymentSchemeDiscount;
import com.divudi.core.facade.AllowedPaymentMethodFacade;
import com.divudi.core.facade.BillComponentFacade;
import com.divudi.core.facade.BillFacade;
import com.divudi.core.facade.BillFeeFacade;
import com.divudi.core.facade.BillFeePaymentFacade;
import com.divudi.core.facade.BillItemFacade;
import com.divudi.core.facade.BillSessionFacade;
import com.divudi.core.facade.CategoryFacade;
import com.divudi.core.facade.DepartmentFacade;
import com.divudi.core.facade.EncounterComponentFacade;
import com.divudi.core.facade.FeeFacade;
import com.divudi.core.facade.ItemFacade;
import com.divudi.core.facade.ItemFeeFacade;
import com.divudi.core.facade.PackageFeeFacade;
import com.divudi.core.facade.PackageItemFacade;
import com.divudi.core.facade.PackegeFacade;
import com.divudi.core.facade.PatientInvestigationFacade;
import com.divudi.core.facade.PaymentFacade;
import com.divudi.core.facade.lab.LabTestHistoryFacade;
import com.divudi.service.BillService;
import com.divudi.service.DepartmentResolver;
import com.divudi.service.SerialNumberGeneratorService;
import java.io.Serializable;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Calendar;
import java.util.Date;
import java.util.LinkedHashMap;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import javax.ejb.EJB;
import javax.enterprise.context.SessionScoped;
import javax.inject.Inject;
import javax.inject.Named;
import javax.persistence.TemporalType;
import org.apache.commons.collections.map.HashedMap;

/**
 *
 * @author Buddhika
 */
@Named
@SessionScoped
public class BillBeanController implements Serializable {

    @EJB
    private PatientInvestigationFacade patientInvestigationFacade;
    @EJB
    BillFacade billFacade;
    @EJB
    private ItemFacade itemFacade;
    @EJB
    private PackegeFacade packegeFacade;
    @EJB
    PackageItemFacade packageItemFacade;
    @EJB
    private BillItemFacade billItemFacade;
    @EJB
    private BillComponentFacade billComponentFacade;
    @EJB
    private BillFeeFacade billFeeFacade;
    @EJB
    private BillSessionFacade billSessionFacade;
    @EJB
    private ItemFeeFacade itemFeeFacade;
    @EJB
    DepartmentFacade departmentFacade;
    @EJB
    private FeeFacade feeFacade;
    @EJB
    PackageFeeFacade packageFeeFacade;
    @EJB
    ServiceSessionBean serviceSessionBean;
    @EJB
    BillFeePaymentFacade billFeePaymentFacade;
    @EJB
    CategoryFacade categoryFacade;
    @EJB
    PaymentFacade paymentFacade;
    @EJB
    AllowedPaymentMethodFacade allowedPaymentMethodFacade;
    @EJB
    LabTestHistoryFacade labTestHistoryFacade;
    @EJB
    StaffService staffBean;
    @EJB
    BillService billService;
    @EJB
    DepartmentResolver departmentResolver;

    @Inject
    DepartmentController departmentController;
    @Inject
    CollectingCentreBillController collectingCentreBillController;
    @Inject
    ItemFeeManager itemFeeManager;
    @Inject
    SessionController sessionController;
    @Inject
    LabTestHistoryController labTestHistoryController;
    @Inject
    ConfigOptionApplicationController configOptionApplicationController;
    @Inject
    SerialNumberGeneratorService serialNumberGeneratorService;

    public boolean checkAllowedPaymentMethod(PaymentScheme paymentScheme, PaymentMethod paymentMethod) {
        String sql = "Select s From AllowedPaymentMethod s"
                + " where s.retired=false "
                + " and  s.paymentScheme=:ps "
                + " and s.paymentMethod=:pm ";
        HashMap hm = new HashMap();
        hm.put("ps", paymentScheme);
        hm.put("pm", paymentMethod);

        AllowedPaymentMethod allowedPaymentMethod = getAllowedPaymentMethodFacade().findFirstByJpql(sql, hm);

        if (allowedPaymentMethod != null) {
            return true;
        } else {
            return false;
        }
    }

//    public boolean checkAllowedPaymentMethod(MembershipScheme membershipScheme, PaymentMethod paymentMethod) {
//        String sql = "Select s From AllowedPaymentMethod s"
//                + " where s.retired=false "
//                + " and  s.membershipScheme=:ms "
//                + " and s.paymentMethod=:pm ";
//        HashMap hm = new HashMap();
//        hm.put("ms", membershipScheme);
//        hm.put("pm", paymentMethod);
//
//        AllowedPaymentMethod allowedPaymentMethod = getAllowedPaymentMethodFacade().findFirstByJpql(sql, hm);
//
//        if (allowedPaymentMethod != null) {
//            return true;
//        } else {
//            return false;
//        }
//    }
    public DepartmentFacade getDepartmentFacade() {
        return departmentFacade;
    }

    public void setDepartmentFacade(DepartmentFacade departmentFacade) {
        this.departmentFacade = departmentFacade;
    }

    public BillItem fetchBillItem(PatientEncounter patientEncounter, BillType billType, InwardChargeType inwardChargeType) {
        String sql = "select b from BillItem b "
                + " where b.retired=false "
                + " and b.bill.billType=:btp"
                + " and b.bill.patientEncounter=:pe "
                + " and b.inwardChargeType=:inw"
                + " order by b.id desc ";
        HashMap hm = new HashMap();
        hm.put("pe", patientEncounter);
        hm.put("btp", billType);
        hm.put("inw", inwardChargeType);

        BillItem b = getBillItemFacade().findFirstByJpql(sql, hm);
//        System.err.println("BillItem " + b);
        return b;
    }

    public BillItem fetchBillItem(Bill bill, InwardChargeType inwardChargeType) {
        String sql = "select b from BillItem b "
                + " where b.retired=false "
                + " and b.inwardChargeType=:inw"
                + " and b.bill=:b"
                + " order by b.id desc ";
        HashMap hm = new HashMap();
        hm.put("b", bill);
        hm.put("inw", inwardChargeType);

        BillItem b = getBillItemFacade().findFirstByJpql(sql, hm);
//        System.err.println("BillItem " + b);
        return b;
    }

    public List<Bill> fetchInwardPaymentBills(AdmissionType admissionType, PaymentMethod paymentMethod, Date fromDate, Date toDate, Institution institution) {
        String sql;
        sql = "SELECT b FROM Bill b"
                + " WHERE b.retired=false "
                + " and b.billType = :bTp "
                + " and b.patientEncounter.admissionType=:adm "
                + " and b.patientEncounter.paymentMethod=:pm  "
                + " and b.institution=:ins"
                + " and b.createdAt between :fromDate and :toDate "
                + " order by b.id";
        Map temMap = new HashMap();
        temMap.put("fromDate", fromDate);
        temMap.put("toDate", toDate);
        temMap.put("bTp", BillType.InwardPaymentBill);
        temMap.put("pm", paymentMethod);
        temMap.put("adm", admissionType);
        temMap.put("ins", institution);
        return getBillFacade().findByJpql(sql, temMap, TemporalType.TIMESTAMP);
    }

    public double calFeeValue(FeeType feeType, Date fromDate,
            Date toDate, Institution institution) {
        String sql = "SELECT sum(bf.feeValue)"
                + " FROM BillFee bf "
                + " WHERE bf.bill.billType=:bTp"
                + " and (bf.collectedByDoctorAtBilling = false or bf.collectedByDoctorAtBilling is null)"
                + " and bf.fee.feeType=:ftp "
                + " and bf.bill.institution=:ins"
                + " and bf.bill.toInstitution=:ins"
                + " and bf.bill.createdAt between :fromDate and :toDate "
                + " and ( bf.bill.paymentMethod = :pm1 "
                + " or  bf.bill.paymentMethod = :pm2"
                + " or  bf.bill.paymentMethod = :pm3 "
                + " or  bf.bill.paymentMethod = :pm4)";

        HashMap temMap = new HashMap();
        temMap.put("toDate", toDate);
        temMap.put("fromDate", fromDate);
        temMap.put("ins", institution);
        temMap.put("bTp", BillType.OpdBill);
        temMap.put("ftp", feeType);
        temMap.put("pm1", PaymentMethod.Cash);
        temMap.put("pm2", PaymentMethod.Card);
        temMap.put("pm3", PaymentMethod.Cheque);
        temMap.put("pm4", PaymentMethod.Slip);
        return getBillFeeFacade().findDoubleByJpql(sql, temMap, TemporalType.TIMESTAMP);

    }

    public double calFeeValue(List<FeeType> feeTypes, Date fromDate,
            Date toDate, Institution institution) {
        String sql = "SELECT sum(bf.feeValue)"
                + " FROM BillFee bf "
                + " WHERE bf.bill.billType=:bTp"
                + " and (bf.collectedByDoctorAtBilling = false or bf.collectedByDoctorAtBilling is null)"
                + " and bf.fee.feeType in :fts "
                + " and bf.bill.institution=:ins "
                + " and bf.bill.toInstitution=:ins "
                + " and bf.department.institution=:ins "
                + " and bf.bill.createdAt between :fromDate and :toDate "
                + " and ( bf.bill.paymentMethod = :pm1 "
                + " or  bf.bill.paymentMethod = :pm2"
                + " or  bf.bill.paymentMethod = :pm3 "
                + " or  bf.bill.paymentMethod = :pm4)";

        HashMap temMap = new HashMap();
        temMap.put("toDate", toDate);
        temMap.put("fromDate", fromDate);
        temMap.put("ins", institution);
        temMap.put("bTp", BillType.OpdBill);
        temMap.put("fts", feeTypes);
        temMap.put("pm1", PaymentMethod.Cash);
        temMap.put("pm2", PaymentMethod.Card);
        temMap.put("pm3", PaymentMethod.Cheque);
        temMap.put("pm4", PaymentMethod.Slip);
        return getBillFeeFacade().findDoubleByJpql(sql, temMap, TemporalType.TIMESTAMP);

    }

    public double calFeeValue(FeeType feeType, BillItem billItem) {
        String sql = "SELECT sum(bf.feeValue)"
                + " FROM BillFee bf "
                + " WHERE bf.fee.feeType=:ftp "
                + " and bf.billItem=:bt ";

        HashMap temMap = new HashMap();
        temMap.put("ftp", feeType);
        temMap.put("bt", billItem);
        return getBillFeeFacade().findDoubleByJpql(sql, temMap, TemporalType.TIMESTAMP);

    }

    public double calFeeValue(FeeType feeType, Bill bill) {
        String sql = "SELECT sum(bf.feeValue)"
                + " FROM BillFee bf "
                + " WHERE bf.fee.feeType=:ftp "
                + " and bf.bill=:b ";

        HashMap temMap = new HashMap();
        temMap.put("ftp", feeType);
        temMap.put("b", bill);
        return getBillFeeFacade().findDoubleByJpql(sql, temMap, TemporalType.TIMESTAMP);

    }

    public double calFeeValueCredit(FeeType feeType, Date fromDate,
            Date toDate, Institution institution) {
        String sql = "SELECT sum(bf.feeValue)"
                + " FROM BillFee bf "
                + " WHERE bf.bill.billType=:bTp"
                + " and (bf.collectedByDoctorAtBilling = false or bf.collectedByDoctorAtBilling is null)"
                + " and bf.fee.feeType=:ftp "
                + " and bf.bill.institution=:ins"
                + " and bf.bill.creditCompany is not null "
                + " and bf.bill.createdAt between :fromDate and :toDate "
                + " and bf.bill.paymentMethod = :pm ";

        HashMap temMap = new HashMap();
        temMap.put("toDate", toDate);
        temMap.put("fromDate", fromDate);
        temMap.put("ins", institution);
        temMap.put("bTp", BillType.OpdBill);
        temMap.put("ftp", feeType);
        temMap.put("pm", PaymentMethod.Credit);
        return getBillFeeFacade().findDoubleByJpql(sql, temMap, TemporalType.TIMESTAMP);

    }

    public double calFeeValue(Date fromDate, Date toDate, Institution institution, Institution creditCompany, List<PaymentMethod> paymentMethods) {
        String sql = "SELECT sum(bf.feeValue)"
                + " FROM BillFee bf "
                + " WHERE bf.bill.billType=:bTp"
                + " and (bf.collectedByDoctorAtBilling = false or bf.collectedByDoctorAtBilling is null)"
                + " and ( bf.fee.feeType=:ftp1 "
                + " or bf.fee.feeType=:ftp2 ) "
                + " and bf.bill.institution=:ins"
                + " and bf.bill.toInstitution=:ins"
                + " and bf.bill.createdAt between :fromDate and :toDate "
                + " and bf.bill.paymentMethod in :pms";

        HashMap temMap = new HashMap();
        if (creditCompany != null) {
            sql += " and bf.bill.creditCompany=:cd ";
            temMap.put("cd", creditCompany);

        }

        temMap.put("toDate", toDate);
        temMap.put("fromDate", fromDate);
        temMap.put("ins", institution);
        temMap.put("bTp", BillType.OpdBill);
        temMap.put("ftp1", FeeType.OwnInstitution);
        temMap.put("ftp2", FeeType.Staff);
        temMap.put("pms", paymentMethods);
        return getBillFeeFacade().findDoubleByJpql(sql, temMap, TemporalType.TIMESTAMP);

    }

    public List<ItemFee> fillFees(Item item) {
        List<ItemFee> itemFees;
        String sql;
        Map<String, Object> m = new HashMap<>();
        sql = "Select f "
                + " from ItemFee f "
                + " where f.retired=false "
                + " and f.item =:item "
                + " order by f.id";
        m.put("item", item);
        itemFees = itemFeeFacade.findByJpql(sql, m);
        return itemFees;
    }

    public double calFeeValue(Date fromDate, Date toDate, FeeType feetype, Institution institution, Institution creditCompany, List<PaymentMethod> paymentMethods) {
        String sql = "SELECT sum(bf.feeValue)"
                + " FROM BillFee bf "
                + " WHERE bf.bill.billType=:bTp"
                + " and (bf.collectedByDoctorAtBilling = false or bf.collectedByDoctorAtBilling is null)"
                + " and bf.fee.feeType=:ftp1 "
                + " and bf.bill.institution=:ins"
                + " and bf.bill.toInstitution=:ins"
                + " and bf.bill.createdAt between :fromDate and :toDate "
                + " and bf.bill.paymentMethod in :pms";

        HashMap temMap = new HashMap();
        if (creditCompany != null) {
            sql += " and bf.bill.creditCompany=:cd ";
            temMap.put("cd", creditCompany);

        }

        temMap.put("toDate", toDate);
        temMap.put("fromDate", fromDate);
        temMap.put("ins", institution);
        temMap.put("bTp", BillType.OpdBill);
        temMap.put("ftp1", feetype);
        //temMap.put("ftp2", FeeType.Staff);
        temMap.put("pms", paymentMethods);
        return getBillFeeFacade().findDoubleByJpql(sql, temMap, TemporalType.TIMESTAMP);

    }

    public double calFeeValue(Date fromDate, Date toDate, List<FeeType> feetypes, Institution institution, Institution creditCompany, List<PaymentMethod> paymentMethods) {
        String sql = "SELECT sum(bf.feeValue)"
                + " FROM BillFee bf "
                + " WHERE bf.bill.billType=:bTp"
                + " and (bf.collectedByDoctorAtBilling = false or bf.collectedByDoctorAtBilling is null)"
                + " and bf.fee.feeType in :ftps "
                + " and bf.bill.institution=:ins"
                + " and bf.bill.toInstitution=:ins"
                + " and bf.bill.createdAt between :fromDate and :toDate "
                + " and bf.bill.paymentMethod in :pms "
                + " and bf.billItem.retired=false "
                + " and bf.bill.retired=false "
                + " and bf.retired=false ";

        HashMap temMap = new HashMap();
        if (creditCompany != null) {
            sql += " and bf.bill.creditCompany=:cd ";
            temMap.put("cd", creditCompany);

        }

        temMap.put("toDate", toDate);
        temMap.put("fromDate", fromDate);
        temMap.put("ins", institution);
        temMap.put("bTp", BillType.OpdBill);
        temMap.put("ftps", feetypes);
        //temMap.put("ftp2", FeeType.Staff);
        temMap.put("pms", paymentMethods);
        return getBillFeeFacade().findDoubleByJpql(sql, temMap, TemporalType.TIMESTAMP);

    }

    public double calFeeValue(Date fromDate, Date toDate, FeeType feetype, Institution institution, List<PaymentMethod> paymentMethods) {
        String sql = "SELECT sum(bf.feeValue)"
                + " FROM BillFee bf "
                + " WHERE bf.bill.billType=:bTp"
                + " and bf.fee.feeType=:ftp1 "
                //                + " and bf.bill.institution=:ins"
                + " and bf.billItem.item.department.institution=:ins"
                + " and bf.bill.createdAt between :fromDate and :toDate "
                + " and bf.bill.paymentMethod in :pms"
                + " and (bf.collectedByDoctorAtBilling = false or bf.collectedByDoctorAtBilling is null)";

        HashMap temMap = new HashMap();

        temMap.put("toDate", toDate);
        temMap.put("fromDate", fromDate);
        temMap.put("ins", institution);
        temMap.put("bTp", BillType.OpdBill);
        temMap.put("ftp1", feetype);
        //temMap.put("ftp2", FeeType.Staff);
        temMap.put("pms", paymentMethods);
        return getBillFeeFacade().findDoubleByJpql(sql, temMap, TemporalType.TIMESTAMP);

    }

//    public double calTotalCount(Date fromDate, Date toDate, FeeType feetype, Institution institution, List<PaymentMethod> paymentMethods) {
//        String sql = " SELECT sum(count(bi)) "
//                + " FROM BillItem bi "
//                + " WHERE bi.bill.billType=:bTp"
//                + " and bf.fee.feeType=:ftp1 "
//                //                + " and bf.bill.institution=:ins"
//                + " and bi.item.department.institution=:ins"
//                + " and bi.bill.createdAt between :fromDate and :toDate "
//                + " and bi.bill.paymentMethod in :pms";
//
//
//        HashMap temMap = new HashMap();
//
//        temMap.put("toDate", toDate);
//        temMap.put("fromDate", fromDate);
//        temMap.put("ins", institution);
//        temMap.put("bTp", BillType.OpdBill);
//        temMap.put("ftp1", feetype);
//        //temMap.put("ftp2", FeeType.Staff);
//        temMap.put("pms", paymentMethods);
//        return getBillFeeFacade().findDoubleByJpql(sql, temMap, TemporalType.TIMESTAMP);
//
//    }
    public double calFeeValueChannel(Date fromDate, Date toDate, FeeType feetype, Institution institution, List<PaymentMethod> paymentMethods) {

        BillType[] billTypes = {BillType.ChannelAgent, BillType.ChannelCash, BillType.ChannelOnCall, BillType.ChannelStaff};
        List<BillType> bts = Arrays.asList(billTypes);

        String sql = "SELECT sum(bf.feeValue)"
                + " FROM BillFee bf "
                + " WHERE bf.bill.billType in :bTp"
                + " and bf.fee.feeType=:ftp1 "
                //                + " and bf.bill.institution=:ins"
                + " and bf.billItem.item.department.institution=:ins"
                + " and bf.bill.createdAt between :fromDate and :toDate "
                + " and bf.bill.paymentMethod in :pms";

        HashMap temMap = new HashMap();

        temMap.put("toDate", toDate);
        temMap.put("fromDate", fromDate);
        temMap.put("ins", institution);
        temMap.put("bTp", bts);
        temMap.put("ftp1", feetype);
        //temMap.put("ftp2", FeeType.Staff);
        temMap.put("pms", paymentMethods);
        return getBillFeeFacade().findDoubleByJpql(sql, temMap, TemporalType.TIMESTAMP);

    }

    public double calFeeValueInward(Date fromDate, Date toDate, FeeType feetype, Institution institution, Department de) {
        String sql = "SELECT sum(bf.feeGrossValue)"
                + " FROM BillFee bf "
                + " WHERE bf.bill.billType=:bTp"
                + " and bf.fee.feeType=:ftp1 "
                + " and bf.bill.department=:dep"
                + " and bf.bill.institution=:ins"
                //+ " and bf.billItem.item.department.institution=:ins"
                + " and bf.bill.createdAt between :fromDate and :toDate "
                + " and (bf.collectedByDoctorAtBilling = false or bf.collectedByDoctorAtBilling is null)";
        //+ " and bf.bill.paymentMethod in :pms";

        HashMap temMap = new HashMap();

        temMap.put("toDate", toDate);
        temMap.put("fromDate", fromDate);
        temMap.put("ins", institution);
        temMap.put("dep", de);
        temMap.put("bTp", BillType.InwardBill);
        temMap.put("ftp1", feetype);
        //temMap.put("ftp2", FeeType.Staff);
        //temMap.put("pms", paymentMethods);
        return getBillFeeFacade().findDoubleByJpql(sql, temMap, TemporalType.TIMESTAMP);

    }

    public double calFeeValue(Date fromDate, Date toDate, FeeType feetype, Institution institution, PaymentMethod paymentMethod) {
        String sql = "SELECT sum(bf.feeValue)"
                + " FROM BillFee bf "
                + " WHERE bf.bill.billType=:bTp"
                + " and (bf.collectedByDoctorAtBilling = false or bf.collectedByDoctorAtBilling is null)"
                + " and bf.fee.feeType=:ftp1 "
                //                + " and bf.bill.institution=:ins"
                + " and bf.billItem.item.department.institution=:ins"
                + " and bf.bill.createdAt between :fromDate and :toDate "
                + " and bf.bill.paymentMethod=:pms";

        HashMap temMap = new HashMap();

        temMap.put("toDate", toDate);
        temMap.put("fromDate", fromDate);
        temMap.put("ins", institution);
        temMap.put("bTp", BillType.OpdBill);
        temMap.put("ftp1", feetype);
        //temMap.put("ftp2", FeeType.Staff);
        temMap.put("pms", paymentMethod);
        return getBillFeeFacade().findDoubleByJpql(sql, temMap, TemporalType.TIMESTAMP);

    }

    public double calFeeValue(Date fromDate, Date toDate, Institution institution, Institution creditCompany) {
        HashMap temMap = new HashMap();
        String sql = "SELECT sum(bf.feeValue)"
                + " FROM BillFee bf "
                + " WHERE bf.bill.billType=:bTp"
                + " and (bf.collectedByDoctorAtBilling = false or bf.collectedByDoctorAtBilling is null)"
                + " and ( bf.fee.feeType=:ftp1 "
                + " or bf.fee.feeType=:ftp2 ) "
                + " and bf.bill.institution=:ins"
                + " and bf.bill.toInstitution=:ins "
                + " and bf.bill.id in"
                + " (select paidBillItem.referenceBill.id "
                + " from BillItem paidBillItem"
                + "  where paidBillItem.retired=false"
                + "  and  paidBillItem.createdAt between :fromDate and :toDate "
                + " and paidBillItem.bill.billType=:paidBtp)";

        if (creditCompany != null) {
            sql += " and bf.bill.creditCompany=:cd ";
            temMap.put("cd", creditCompany);

        }

        temMap.put("toDate", toDate);
        temMap.put("fromDate", fromDate);
        temMap.put("ins", institution);
        temMap.put("bTp", BillType.OpdBill);
        temMap.put("paidBtp", BillType.CashRecieveBill);
        temMap.put("ftp1", FeeType.OwnInstitution);
        temMap.put("ftp2", FeeType.Staff);
        return getBillFeeFacade().findDoubleByJpql(sql, temMap, TemporalType.TIMESTAMP);

    }

    public double calOutSideInstitutionFees(Date fromDate, Date toDate, Institution institution) {
        String sql = "SELECT sum(bf.performInstitutionFee) "
                + " FROM Bill bf"
                + " WHERE bf.institution=:ins "
                + " and bf.toInstitution!=:ins "
                + " and bf.billType=:bt "
                + " and bf.createdAt between :fromDate and :toDate "
                + " and (bf.paymentMethod = :pm1 "
                + " or bf.paymentMethod = :pm2 "
                + " or bf.paymentMethod = :pm3 "
                + " or bf.paymentMethod = :pm4)";

        HashMap temMap = new HashMap();
        temMap.put("toDate", toDate);
        temMap.put("fromDate", fromDate);
        temMap.put("ins", institution);
        temMap.put("bt", BillType.OpdBill);
        //   temMap.put("ftp", feeType);
        temMap.put("pm1", PaymentMethod.Cash);
        temMap.put("pm2", PaymentMethod.Card);
        temMap.put("pm3", PaymentMethod.Cheque);
        temMap.put("pm4", PaymentMethod.Slip);
        double val = getBillFeeFacade().findDoubleByJpql(sql, temMap, TemporalType.TIMESTAMP);

        return val;
    }

    public double calOutSideInstitutionFeesWithPro(Date fromDate, Date toDate, Institution institution) {
        String sql = "SELECT sum(bf.performInstitutionFee+bf.staffFee) "
                + " FROM Bill bf"
                + " WHERE bf.institution=:ins "
                + " and bf.toDepartment.institution!=:ins "
                //     + " and ( bf.fee.feeType=:ftp1 "
                //    + " or bf.fee.feeType=:ftp2 )"
                + " and bf.createdAt between :fromDate and :toDate "
                + " and (bf.paymentMethod = :pm1 "
                + " or bf.paymentMethod = :pm2 "
                + " or bf.paymentMethod = :pm3 "
                + " or bf.paymentMethod = :pm4)";

        HashMap temMap = new HashMap();
        temMap.put("toDate", toDate);
        temMap.put("fromDate", fromDate);
        temMap.put("ins", institution);
        //  temMap.put("ftp1", FeeType.OwnInstitution);
        //   temMap.put("ftp2", FeeType.Staff);
        temMap.put("pm1", PaymentMethod.Cash);
        temMap.put("pm2", PaymentMethod.Card);
        temMap.put("pm3", PaymentMethod.Cheque);
        temMap.put("pm4", PaymentMethod.Slip);
        double val = getBillFeeFacade().findDoubleByJpql(sql, temMap, TemporalType.TIMESTAMP);

        return val;
    }

    public List<Object[]> fetchDoctorPayment(Date fromDate, Date toDate, List<BillType> refBillTypes) {
        String sql = "Select b.referenceBill.toDepartment,sum(b.netValue) "
                + " FROM BillItem b "
                + " where b.retired=false "
                + " and b.bill.billType=:bType "
                + " and b.referenceBill.billType in :refTypes "
                + " and b.createdAt between :fromDate and :toDate"
                + " group by b.referenceBill.toDepartment "
                + " order by b.referenceBill.toDepartment.name ";
        HashMap hm = new HashMap();
        hm.put("bType", BillType.PaymentBill);
        hm.put("refTypes", refBillTypes);
        hm.put("fromDate", fromDate);
        hm.put("toDate", toDate);
        ////System.out.println("hm = " + hm);
        ////System.out.println("sql = " + sql);
        return getBillItemFacade().findAggregates(sql, hm, TemporalType.TIMESTAMP);

    }

    public List<Object[]> fetchDoctorPayment(Date fromDate, Date toDate, BillType refBillType) {
        String sql = "Select b.referenceBill.toDepartment,sum(b.netValue) "
                + " FROM BillItem b "
                + " where b.retired=false "
                + " and b.bill.billType=:bType "
                + " and b.referenceBill.billType=:refType "
                + " and b.createdAt between :fromDate and :toDate "
                + " and b.bill.institution=:ins "
                + " group by b.referenceBill.toDepartment "
                + " order by b.referenceBill.toDepartment.name ";
        HashMap hm = new HashMap();
        hm.put("bType", BillType.PaymentBill);
        hm.put("refType", refBillType);
        hm.put("fromDate", fromDate);
        hm.put("toDate", toDate);
        hm.put("ins", sessionController.getInstitution());

        return getBillItemFacade().findAggregates(sql, hm, TemporalType.TIMESTAMP);

    }

    public List<Object[]> fetchDoctorPayment(Date fromDate, Date toDate, BillType refBillType, Institution i) {
        String sql = "Select b.referanceBillItem.bill.toDepartment,sum(b.netValue) "
                + " FROM BillItem b "
                + " where b.retired=false "
                + " and b.bill.billType=:bType "
                + " and b.referanceBillItem.bill.billType=:refType "
                + " and b.createdAt between :fromDate and :toDate "
                + " and b.bill.institution=:ins "
                + " group by b.referanceBillItem.bill.toDepartment "
                + " order by b.referanceBillItem.bill.toDepartment.name ";

        HashMap hm = new HashMap();
        hm.put("bType", BillType.PaymentBill);
        hm.put("refType", refBillType);
        hm.put("fromDate", fromDate);
        hm.put("toDate", toDate);
        hm.put("ins", i);

        return getBillItemFacade().findAggregates(sql, hm, TemporalType.TIMESTAMP);

    }

    public List<Object[]> fetchDoctorPayment(Date fromDate, Date toDate, BillType refBillType, Institution i,
            List<PaymentMethod> paymentMethods, List<PaymentMethod> notPaymentMethods) {
        HashMap hm = new HashMap();
        String sql;

        sql = "Select b.referanceBillItem.bill.toDepartment,sum(b.netValue) "
                + " FROM BillItem b "
                + " where b.retired=false "
                + " and b.bill.billType=:bType "
                + " and b.referanceBillItem.bill.billType=:refType "
                + " and b.createdAt between :fromDate and :toDate "
                + " and b.bill.institution=:ins ";

        if (paymentMethods != null) {
            sql += " and b.referanceBillItem.bill.paymentMethod in :pms ";
            hm.put("pms", paymentMethods);
        }

        if (notPaymentMethods != null) {
            sql += " and b.referanceBillItem.bill.paymentMethod not in :npms ";
            hm.put("npms", notPaymentMethods);
        }

        sql += " group by b.referanceBillItem.bill.toDepartment "
                + " order by b.referanceBillItem.bill.toDepartment.name ";

        hm.put("bType", BillType.PaymentBill);
        hm.put("refType", refBillType);
        hm.put("fromDate", fromDate);
        hm.put("toDate", toDate);
        hm.put("ins", i);

        return getBillItemFacade().findAggregates(sql, hm, TemporalType.TIMESTAMP);

    }

    public List<Object[]> fetchDoctorPaymentBySpecility(Date fromDate, Date toDate, BillType refBillType, Institution i,
            List<PaymentMethod> paymentMethods, List<PaymentMethod> notPaymentMethods) {
        HashMap hm = new HashMap();
        String sql;

        sql = "Select b.paidForBillFee.staff.speciality.name,sum(b.netValue) "
                + " FROM BillItem b "
                + " where b.retired=false "
                + " and b.bill.billType=:bType "
                + " and b.referanceBillItem.bill.billType=:refType "
                + " and b.createdAt between :fromDate and :toDate "
                + " and b.bill.institution=:ins ";

        if (paymentMethods != null) {
            sql += " and b.referanceBillItem.bill.paymentMethod in :pms ";
            hm.put("pms", paymentMethods);
        }

        if (notPaymentMethods != null) {
            sql += " and b.referanceBillItem.bill.paymentMethod not in :npms ";
            hm.put("npms", notPaymentMethods);
        }

        sql += " group by b.paidForBillFee.staff.speciality.name "
                + " order by b.paidForBillFee.staff.speciality.name ";

        hm.put("bType", BillType.PaymentBill);
        hm.put("refType", refBillType);
        hm.put("fromDate", fromDate);
        hm.put("toDate", toDate);
        hm.put("ins", i);

        return getBillItemFacade().findAggregates(sql, hm, TemporalType.TIMESTAMP);

    }

//    sql = "select bf.paidForBillFee.staff.speciality,"
//                + " sum(bf.paidForBillFee.feeValue) "
//                + " from BillItem bf"
//                + " where bf.retired=false "
//                + " and bf.bill.cancelled=false "
//                + " and type(bf.bill)=:bclass"
//                + " and bf.bill.billType=:btp"
//                + " and (bf.paidForBillFee.bill.billType=:refBtp1"
//                + " or bf.paidForBillFee.bill.billType=:refBtp2)";
//
//        if (byDischargDate) {
//            sql += " and bf.paidForBillFee.bill.patientEncounter.dateOfDischarge between :fd and :td ";
//        } else {
//            sql += " and bf.createdAt between :fd and :td ";
//        }
//
//        if (speciality != null) {
//            sql += " and bf.paidForBillFee.staff.speciality=:s ";
//            m.put("s", speciality);
//        }
//
//        if (admissionType != null) {
//            sql += " and bf.paidForBillFee.bill.patientEncounter.admissionType=:admTp ";
//            m.put("admTp", admissionType);
//        }
//        if (paymentMethod != null) {
//            sql += " and bf.paidForBillFee.bill.patientEncounter.paymentMethod=:pm";
//            m.put("pm", paymentMethod);
//        }
//        if (institution != null) {
//            sql += " and bf.paidForBillFee.bill.patientEncounter.creditCompany=:cd";
//            m.put("cd", institution);
//        }
//daily return
    public List<Object[]> fetchDoctorPaymentInward(Date fromDate, Date toDate) {
        String sql = "Select b.paidForBillFee.bill.patientEncounter.admissionType,"
                + " sum(b.netValue) "
                + " FROM BillItem b "
                + " where b.retired=false "
                + " and b.bill.billType=:bType "
                + " and(b.paidForBillFee.bill.billType=:refType1 "
                + " or b.paidForBillFee.bill.billType=:refType2 )"
                + " and b.bill.createdAt between :fromDate and :toDate"
                + " group by b.paidForBillFee.bill.patientEncounter.admissionType "
                + " order by b.paidForBillFee.bill.patientEncounter.admissionType.name ";
        HashMap hm = new HashMap();
        hm.put("bType", BillType.PaymentBill);
        hm.put("refType1", BillType.InwardBill);
        hm.put("refType2", BillType.InwardProfessional);
        hm.put("fromDate", fromDate);
        hm.put("toDate", toDate);
        Bill b;
        ////System.out.println("hm = " + hm);
        ////System.out.println("sql = " + sql);
        return getBillItemFacade().findAggregates(sql, hm, TemporalType.TIMESTAMP);
    }

    public List<Object[]> fetchDoctorPaymentInwardTemporaryTesting(Date fromDate, Date toDate) {
        String sql = "Select b.paidForBillFee.bill.patientEncounter.admissionType,"
                + " sum(b.netValue) "
                + " FROM BillItem b "
                + " where b.retired=false "
                + " and b.bill.billType=:bType "
                + " and(b.paidForBillFee.bill.billType=:refType1 "
                + " or b.paidForBillFee.bill.billType=:refType2 )"
                + " and b.bill.createdAt between :fromDate and :toDate"
                + " group by b.paidForBillFee.bill.patientEncounter.admissionType "
                + " order by b.paidForBillFee.bill.patientEncounter.admissionType.name ";
        HashMap hm = new HashMap();
        hm.put("bType", BillType.PaymentBill);
        hm.put("refType1", BillType.InwardBill);
        hm.put("refType2", BillType.InwardProfessional);
        hm.put("fromDate", fromDate);
        hm.put("toDate", toDate);
        ////System.out.println("hm = " + hm);
        ////System.out.println("sql = " + sql);
        return getBillItemFacade().findAggregates(sql, hm, TemporalType.TIMESTAMP);

    }

    public List<Object[]> fetchDoctorPaymentInward(AdmissionType admissionType, Date fromDate, Date toDate) {
        String sql = "Select b.paidForBillFee.staff.speciality,"
                + " sum(b.paidForBillFee.feeValue) "
                + " FROM BillItem b "
                + " where b.retired=false "
                + " and b.bill.cancelled=false " //inward report not tally
                + " and b.bill.billType=:bType "
                + " and b.paidForBillFee.bill.patientEncounter.admissionType=:adt"
                + " and( b.paidForBillFee.bill.billType=:refType1 "
                + " or b.paidForBillFee.bill.billType=:refType2 )"
                + " and b.bill.createdAt between :fromDate and :toDate"
                + " group by b.paidForBillFee.staff.speciality "
                + " order by b.paidForBillFee.staff.speciality.name ";
        HashMap hm = new HashMap();
        hm.put("bType", BillType.PaymentBill);
        hm.put("refType1", BillType.InwardBill);
        hm.put("refType2", BillType.InwardProfessional);
        hm.put("adt", admissionType);
        hm.put("fromDate", fromDate);
        hm.put("toDate", toDate);

        return getBillItemFacade().findAggregates(sql, hm, TemporalType.TIMESTAMP);

    }

//    public List<BillItem> fetchDoctorPaymentInward(AdmissionType admissionType, Date fromDate, Date toDate) {
//        String sql = "Select b "
//                + " FROM BillItem b "
//                + " where b.retired=false "
//                + " and b.bill.billType=:bType "
//                + " and( b.paidForBillFee.bill.billType=:refType1 "
//                + " or b.paidForBillFee.bill.billType=:refType2 )"
//                + " and b.createdAt between :fromDate and :toDate"
//                + " order by b.paidForBillFee.bill.patientEncounter.id ";
//        HashMap hm = new HashMap();
//        hm.put("bType", BillType.PaymentBill);
//        hm.put("refType1", BillType.InwardBill);
//        hm.put("refType2", BillType.InwardProfessional);
//        hm.put("fromDate", fromDate);
//        hm.put("toDate", toDate);
//
//        return getBillItemFacade().findAggregates(sql, hm, TemporalType.TIMESTAMP);
//
//    }
//
    public double calDoctorPaymentInward(Date fromDate, Date toDate, Institution institution) {
        String sql = "Select sum(b.netValue) "
                + " FROM BillItem b "
                + " where b.retired=false "
                + " and b.bill.billType=:bType"
                + " and b.bill.institution=:ins "
                + " and (b.paidForBillFee.bill.billType=:refType1 "
                + " or b.paidForBillFee.bill.billType=:refType2) "
                + " and b.createdAt between :fromDate and :toDate ";

        HashMap hm = new HashMap();
        hm.put("bType", BillType.PaymentBill);
        hm.put("refType1", BillType.InwardBill);
        hm.put("refType2", BillType.InwardProfessional);
        hm.put("fromDate", fromDate);
        hm.put("toDate", toDate);
        hm.put("ins", institution);

        return getBillItemFacade().findDoubleByJpql(sql, hm, TemporalType.TIMESTAMP);

    }

    public double calDoctorPayment(Date fromDate, Date toDate, BillType refBillType) {
        String sql = "Select sum(b.netValue) "
                + " FROM BillItem b "
                + " where b.retired=false "
                + " and b.bill.billType=:bType "
                + " and b.referanceBillItem.bill.billType=:refType "
                + " and b.createdAt between :fromDate and :toDate ";
        HashMap hm = new HashMap();
        hm.put("bType", BillType.PaymentBill);
        hm.put("refType", refBillType);
        hm.put("fromDate", fromDate);
        hm.put("toDate", toDate);

        return getBillItemFacade().findDoubleByJpql(sql, hm, TemporalType.TIMESTAMP);

    }

    public double calDoctorPayment(Date fromDate, Date toDate, BillType refBillType, Institution i) {
        String sql = "Select sum(b.netValue) "
                + " FROM BillItem b "
                + " where b.retired=false "
                + " and b.bill.billType=:bType "
                + " and b.referanceBillItem.bill.billType=:refType "
                + " and b.bill.institution=:ins "
                + " and b.createdAt between :fromDate and :toDate ";

        HashMap hm = new HashMap();
        hm.put("bType", BillType.PaymentBill);
        hm.put("refType", refBillType);
        hm.put("fromDate", fromDate);
        hm.put("toDate", toDate);
        hm.put("ins", i);

        return getBillItemFacade().findDoubleByJpql(sql, hm, TemporalType.TIMESTAMP);

    }

    public double calDoctorPayment(Date fromDate, Date toDate, BillType refBillType, Institution i, List<PaymentMethod> paymentMethods, List<PaymentMethod> notPaymentMethods) {
        String sql;
        HashMap hm = new HashMap();
        sql = "Select sum(b.netValue) "
                + " FROM BillItem b "
                + " where b.retired=false "
                + " and b.bill.billType=:bType "
                + " and b.referanceBillItem.bill.billType=:refType "
                + " and b.bill.institution=:ins "
                + " and b.createdAt between :fromDate and :toDate ";

        if (paymentMethods != null) {
            sql += " and b.referanceBillItem.bill.paymentMethod in :pms ";
            hm.put("pms", paymentMethods);
        }

        if (notPaymentMethods != null) {
            sql += " and b.referanceBillItem.bill.paymentMethod not in :npms ";
            hm.put("npms", notPaymentMethods);
        }

        hm.put("bType", BillType.PaymentBill);
        hm.put("refType", refBillType);
        hm.put("fromDate", fromDate);
        hm.put("toDate", toDate);
        hm.put("ins", i);

        return getBillItemFacade().findDoubleByJpql(sql, hm, TemporalType.TIMESTAMP);

    }

    public double calDoctorPayment(Date fromDate, Date toDate, List<BillType> refBillTypes) {
        String sql = "Select sum(b.netValue) "
                + " FROM BillItem b "
                + " where b.retired=false "
                + " and b.bill.billType=:bType "
                + " and b.referenceBill.billType in :refTypes "
                + " and b.createdAt between :fromDate and :toDate ";
        HashMap hm = new HashMap();
        hm.put("bType", BillType.PaymentBill);
        hm.put("refTypes", refBillTypes);
        hm.put("fromDate", fromDate);
        hm.put("toDate", toDate);

        return getBillItemFacade().findDoubleByJpql(sql, hm, TemporalType.TIMESTAMP);

    }

    public double calInwardPaymentTotal1(AdmissionType admissionType, Date fromDate, Date toDate, Institution institution) {
        String sql;
        sql = "SELECT sum(b.netTotal)"
                + " FROM Bill b "
                + " WHERE b.retired=false "
                + " and b.billType = :bTp "
                + " and b.patientEncounter.admissionType=:adm "
                + " and b.institution=:ins"
                + " and b.createdAt between :fromDate and :toDate"
                + "  order by b.id";
        Map temMap = new HashMap();
        temMap.put("fromDate", fromDate);
        temMap.put("toDate", toDate);
        temMap.put("bTp", BillType.InwardPaymentBill);
        temMap.put("adm", admissionType);
        temMap.put("ins", institution);
        return getBillFacade().findDoubleByJpql(sql, temMap, TemporalType.TIMESTAMP);
    }

    public List<Object[]> calInwardPaymentTotalOld(AdmissionType admissionType, Date fromDate, Date toDate, Institution institution) {
        String sql;
        sql = "SELECT b.patientEncounter.admissionType,"
                + " sum(b.netTotal) "
                + " FROM Bill b "
                + " WHERE b.retired=false "
                + " and b.billType = :bTp "
                + " and b.institution=:ins"
                + " and b.createdAt between :fromDate and :toDate"
                + " group by b.patientEncounter.admissionType"
                + " order by b.patientEncounter.admissionType.name ";
        Map temMap = new HashMap();
        temMap.put("fromDate", fromDate);
        temMap.put("toDate", toDate);
        temMap.put("bTp", BillType.InwardPaymentBill);
        temMap.put("ins", institution);
        return getBillFacade().findAggregates(sql, temMap, TemporalType.TIMESTAMP);
    }

    public List<Object[]> calInwardPaymentTotal(Date fromDate, Date toDate, Institution institution) {
        String sql;
        sql = "SELECT b.patientEncounter.admissionType,"
                + " b.patientEncounter.paymentMethod,"
                + " sum(b.netTotal) "
                + " FROM Bill b "
                + " WHERE b.retired=false "
                + " and b.billType = :bTp "
                + " and b.institution=:ins "
                + " and b.createdAt between :fromDate and :toDate"
                + " group by b.patientEncounter.admissionType,"
                + " b.patientEncounter.paymentMethod "
                + " order by b.patientEncounter.admissionType.name,"
                + " b.patientEncounter.paymentMethod ";
        Map temMap = new HashMap();
        temMap.put("fromDate", fromDate);
        temMap.put("toDate", toDate);
        temMap.put("bTp", BillType.InwardPaymentBill);
        temMap.put("ins", institution);
        return getBillFacade().findAggregates(sql, temMap, TemporalType.TIMESTAMP);
    }

    public double calInwardPaymentTotalValue(Date fromDate, Date toDate, Institution institution) {
        String sql;
        sql = "SELECT sum(b.netTotal) "
                + " FROM Bill b "
                + " WHERE b.retired=false "
                + " and b.billType = :bTp "
                + " and b.institution=:ins"
                + " and b.createdAt between :fromDate and :toDate"
                + "  order by b.id";
        Map temMap = new HashMap();
        temMap.put("fromDate", fromDate);
        temMap.put("toDate", toDate);
        temMap.put("bTp", BillType.InwardPaymentBill);
        temMap.put("ins", institution);
        return getBillFacade().findDoubleByJpql(sql, temMap, TemporalType.TIMESTAMP);
    }

    public List<Bill> fetchBills(BillType billType, Date fromDate, Date toDate, Institution institution) {
        String sql;
        sql = "SELECT b FROM Bill b"
                + " WHERE b.retired=false "
                + " and b.billType = :bTp"
                + " and b.institution=:ins "
                + " and b.createdAt between :fromDate and :toDate"
                + " order by b.id";

        Map temMap = new HashMap();
        temMap.put("fromDate", fromDate);
        temMap.put("toDate", toDate);
        temMap.put("bTp", billType);
        temMap.put("ins", institution);

        return getBillFacade().findByJpql(sql, temMap, TemporalType.TIMESTAMP);
    }

    public List<BillItem> fetchBillItems(BillType billType, boolean isOpd, Date fromDate, Date toDate, Institution institution) {
        String sql;
        HashMap temMap = new HashMap();

        sql = "SELECT b FROM BillItem b"
                + " WHERE b.bill.institution=:ins"
                + " and b.bill.billType=:btp"
                + " and b.retired=false "
                + " and b.createdAt between :fromDate and :toDate ";

        if (isOpd) {
            sql += " and b.referenceBill.billType=:refTp";
            temMap.put("refTp", BillType.OpdBill);
        } else {
            sql += " and b.patientEncounter is not null ";
        }

        sql += " order by b.id";

        temMap.put("fromDate", fromDate);
        temMap.put("toDate", toDate);
        temMap.put("btp", billType);
        temMap.put("ins", institution);

        return getBillItemFacade().findByJpql(sql, temMap, TemporalType.TIMESTAMP);
    }

    public List<Bill> fetchBills(BillType billType, boolean isOpd, Date fromDate, Date toDate, Institution institution) {
        String sql;
        HashMap temMap = new HashMap();

        sql = "SELECT distinct(b.bill) FROM BillItem b"
                + " WHERE b.bill.institution=:ins"
                + " and b.bill.billType=:btp"
                + " and b.retired=false "
                + " and b.createdAt between :fromDate and :toDate ";

        if (isOpd) {
            sql += " and b.referenceBill.billType=:refTp";
            temMap.put("refTp", BillType.OpdBill);
        } else {
            sql += " and b.patientEncounter is not null ";
        }

        temMap.put("fromDate", fromDate);
        temMap.put("toDate", toDate);
        temMap.put("btp", billType);
        temMap.put("ins", institution);

        return getBillFacade().findByJpql(sql, temMap, TemporalType.TIMESTAMP);
    }

    public List<BillItem> fetchBillItemsPharmacy(BillType billType, Date fromDate, Date toDate, Institution institution) {
        String sql;
        HashMap temMap = new HashMap();

        sql = "SELECT b FROM BillItem b"
                + " WHERE b.bill.institution=:ins"
                + " and b.bill.billType=:btp"
                + " and b.retired=false "
                + " and b.createdAt between :fromDate and :toDate "
                + " and b.referenceBill.billType in :refTp "
                + " order by b.id ";

        temMap.put("refTp", Arrays.asList(new BillType[]{BillType.PharmacySale, BillType.PharmacyWholeSale}));
        temMap.put("fromDate", fromDate);
        temMap.put("toDate", toDate);
        temMap.put("btp", billType);
        temMap.put("ins", institution);

        return getBillItemFacade().findByJpql(sql, temMap, TemporalType.TIMESTAMP);
    }

    public List<Bill> fetchBillItemsPharmacyOld(BillType billType, Date fromDate, Date toDate, Institution institution) {
        String sql;
        HashMap temMap = new HashMap();

        sql = "SELECT b FROM Bill b"
                + " WHERE b.institution=:ins"
                + " and b.billType=:btp"
                + " and b.retired=false "
                + " and b.createdAt between :fromDate and :toDate "
                + " and b.referenceBill.billType in :refTp "
                + " order by b.id ";

        temMap.put("refTp", Arrays.asList(new BillType[]{BillType.PharmacySale, BillType.PharmacyWholeSale}));
        temMap.put("fromDate", fromDate);
        temMap.put("toDate", toDate);
        temMap.put("btp", billType);
        temMap.put("ins", institution);

        return getBillFacade().findByJpql(sql, temMap, TemporalType.TIMESTAMP);
    }

    public List<BillItem> fetchBillItems(Bill b, Date fromDate, Date toDate, Institution institution) {
        String sql;
        HashMap temMap = new HashMap();

        sql = "SELECT b FROM BillItem b WHERE "
                + "b.bill.institution=:ins "
                + " and b.retired=false "
                + " and b.bill=:bl "
                + " and b.createdAt between :fromDate and :toDate "
                + " order by b.id";

        temMap.put("fromDate", fromDate);
        temMap.put("toDate", toDate);
        temMap.put("bl", b);
        temMap.put("ins", institution);
        return getBillItemFacade().findByJpql(sql, temMap, TemporalType.TIMESTAMP);
    }

    public List<BillItem> fetchPatientRelatedBillItems(Bill b) {
        return billService.fetchPatientRelatedBillItems(b);
    }

    public List<BillItem> fetchMiscellaneousBillItems(Bill b) {
        return billService.fetchMiscellaneousBillItems(b);
    }

    public Long countPatientRelatedBillItems(Bill b) {
        return billService.countPatientRelatedBillItems(b);
    }

    public Double calculatePatientRelatedBillItemsTotal(Bill b) {
        return billService.calculatePatientRelatedBillItemsTotal(b);
    }

    public Double calculateMiscellaneousBillItemsTotal(Bill b) {
        return billService.calculateMiscellaneousBillItemsTotal(b);
    }

    @Deprecated //Use BillService > fetchBillItems
    public List<BillItem> fetchBillItems(Bill b) {
        return billService.fetchBillItems(b);
//        String jpql;
//        HashMap params = new HashMap();
//
//        jpql = "SELECT bi "
//                + " FROM BillItem bi "
//                + " WHERE bi.bill=:bl "
//                + " order by bi.id";
//
//        params.put("bl", b);
//        return getBillItemFacade().findByJpql(jpql, params);
    }

    public List<Category> fetchBilledOpdCategory(Date fromDate, Date toDate, Institution institution) {
        String sql;
        Map temMap = new HashMap();

        sql = "select distinct(bi.item.category) "
                + " FROM BillItem bi "
                + " where bi.bill.institution=:ins "
                + " and bi.item.department.institution=:ins "
                + " and  bi.bill.billType= :bTp  "
                + " and  bi.bill.createdAt between :fromDate and :toDate "
                + " and (bi.bill.paymentMethod = :pm1 "
                + " or  bi.bill.paymentMethod = :pm2 "
                + " or  bi.bill.paymentMethod = :pm3 "
                + " or  bi.bill.paymentMethod = :pm4)"
                + " order by bi.item.category.name";
        temMap.put("toDate", toDate);
        temMap.put("fromDate", fromDate);
        temMap.put("ins", institution);
        temMap.put("bTp", BillType.OpdBill);
        temMap.put("pm1", PaymentMethod.Cash);
        temMap.put("pm2", PaymentMethod.Card);
        temMap.put("pm3", PaymentMethod.Cheque);
        temMap.put("pm4", PaymentMethod.Slip);
        List<Category> tmp = getCategoryFacade().findByJpql(sql, temMap, TemporalType.TIMESTAMP);

        return tmp;

    }

    public List<Category> fetchBilledOpdCategoryCredit(Date fromDate, Date toDate, Institution institution, Institution creditCompany) {
        String sql;
        Map temMap = new HashMap();

        sql = "select distinct(bi.item.category) "
                + " FROM BillItem bi "
                + " where bi.bill.institution=:ins "
                + "and bi.bill.creditCompany=:cred "
                + " and bi.item.department.institution=:ins "
                + " and  bi.bill.billType= :bTp  "
                + " and  bi.bill.createdAt between :fromDate and :toDate "
                + " and (bi.bill.paymentMethod = :pm)"
                + " order by bi.item.category.name";
        temMap.put("toDate", toDate);
        temMap.put("fromDate", fromDate);
        temMap.put("ins", institution);
        temMap.put("cred", creditCompany);
        temMap.put("bTp", BillType.OpdBill);
        temMap.put("pm", PaymentMethod.Credit);
        List<Category> tmp = getCategoryFacade().findByJpql(sql, temMap, TemporalType.TIMESTAMP);

        return tmp;

    }

    public List<Object[]> fetchOutSideInstitutionFees(Date fromDate, Date toDate, Institution institution) {
        String sql = "SELECT bf.toDepartment,sum(bf.performInstitutionFee)"
                + " FROM Bill bf"
                + " WHERE bf.institution=:ins"
                + " and bf.toInstitution!=:ins "
                + " and bf.billType=:bt "
                + " and bf.createdAt between :fromDate and :toDate "
                + " and (bf.paymentMethod = :pm1 "
                + " or bf.paymentMethod = :pm2 "
                + " or bf.paymentMethod = :pm3 "
                + " or bf.paymentMethod = :pm4)"
                + " group by bf.toDepartment "
                + " order by bf.toDepartment.name ";

        HashMap temMap = new HashMap();
        temMap.put("toDate", toDate);
        temMap.put("fromDate", fromDate);
        temMap.put("ins", institution);
        // temMap.put("ftp", feeType);
        temMap.put("pm1", PaymentMethod.Cash);
        temMap.put("pm2", PaymentMethod.Card);
        temMap.put("pm3", PaymentMethod.Cheque);
        temMap.put("pm4", PaymentMethod.Slip);
        temMap.put("bt", BillType.OpdBill);

        List<Object[]> list = getBillFeeFacade().findAggregates(sql, temMap, TemporalType.TIMESTAMP);

        return list;
    }

    public double calOutSideDepartmentFees(Department department, FeeType feeType, Date fromDate, Date toDate, Institution institution) {
        String sql = "SELECT sum(bf.feeValue)"
                + " FROM BillFee bf"
                + " WHERE bf.billItem.bill.institution=:ins "
                + " and (bf.collectedByDoctorAtBilling = false or bf.collectedByDoctorAtBilling is null)"
                + " and bf.billItem.item.institution!=:ins "
                + " and bf.fee.feeType=:ftp "
                + " and bf.billItem.bill.createdAt between :fromDate and :toDate "
                + " and (bf.billItem.bill.paymentMethod = :pm1 "
                + " or bf.billItem.bill.paymentMethod = :pm2 "
                + " or bf.billItem.bill.paymentMethod = :pm3 "
                + " or bf.billItem.bill.paymentMethod = :pm4)"
                + " and bf.billItem.item.department=:dep ";

        HashMap temMap = new HashMap();
        temMap.put("toDate", toDate);
        temMap.put("fromDate", fromDate);
        temMap.put("ins", institution);
        temMap.put("ftp", feeType);
        temMap.put("dep", department);
        temMap.put("pm1", PaymentMethod.Cash);
        temMap.put("pm2", PaymentMethod.Card);
        temMap.put("pm3", PaymentMethod.Cheque);
        temMap.put("pm4", PaymentMethod.Slip);

        return getBillFeeFacade().findDoubleByJpql(sql, temMap, TemporalType.TIMESTAMP);

    }

    List<Bill> bills;

    public void createOutSideDepartment(Date fromDate, Date toDate, Institution institution) {
        String sql = "SELECT bf "
                + " FROM Bill bf "
                + " WHERE bf.institution=:ins "
                + " and bf.toDepartment.institution!=:ins "
                + " and bf.billType=:bt "
                + " and bf.createdAt between :fromDate and :toDate "
                + " and (bf.paymentMethod = :pm1 "
                + " or bf.paymentMethod = :pm2 "
                + " or bf.paymentMethod = :pm3 "
                + " or bf.paymentMethod = :pm4)"
                + " group by bf.toDepartment "
                + " order by bf.toDepartment.name ";

        HashMap temMap = new HashMap();
        temMap.put("toDate", toDate);
        temMap.put("fromDate", fromDate);
        temMap.put("ins", institution);
        // temMap.put("ftp1", FeeType.OwnInstitution);
        //   temMap.put("ftp2", FeeType.Staff);
        temMap.put("pm1", PaymentMethod.Cash);
        temMap.put("pm2", PaymentMethod.Card);
        temMap.put("pm3", PaymentMethod.Cheque);
        temMap.put("pm4", PaymentMethod.Slip);
        temMap.put("bt", BillType.OpdBill);

        bills = getBillFacade().findByJpql(sql, temMap, TemporalType.TIMESTAMP);

    }

    public List<Object[]> fetchOutSideDepartment(Date fromDate, Date toDate, Institution institution) {
        String sql = "SELECT bf.toDepartment,sum(bf.performInstitutionFee),sum(bf.staffFee)"
                + " FROM Bill bf"
                + " WHERE bf.institution=:ins"
                + " and bf.toDepartment.institution!=:ins "
                + " and bf.billType=:bt "
                + " and bf.createdAt between :fromDate and :toDate "
                + " and (bf.paymentMethod = :pm1 "
                + " or bf.paymentMethod = :pm2 "
                + " or bf.paymentMethod = :pm3 "
                + " or bf.paymentMethod = :pm4)"
                + " group by bf.toDepartment "
                + " order by bf.toDepartment.name ";

        HashMap temMap = new HashMap();
        temMap.put("toDate", toDate);
        temMap.put("fromDate", fromDate);
        temMap.put("ins", institution);
        // temMap.put("ftp1", FeeType.OwnInstitution);
        //   temMap.put("ftp2", FeeType.Staff);
        temMap.put("pm1", PaymentMethod.Cash);
        temMap.put("pm2", PaymentMethod.Card);
        temMap.put("pm3", PaymentMethod.Cheque);
        temMap.put("pm4", PaymentMethod.Slip);
        temMap.put("bt", BillType.OpdBill);

        return getDepartmentFacade().findAggregates(sql, temMap, TemporalType.TIMESTAMP);

    }

    public double calDepartmentSale(Department d, Date fromDate, Date toDate) {
        String sql = "Select sum(b.netTotal) from Bill b "
                + " where b.retired=false"
                + " and  b.billType=:bType"
                + " and b.referenceBill.department=:dep "
                + " and b.createdAt between :fromDate and :toDate "
                + " and (b.paymentMethod = :pm1 "
                + " or  b.paymentMethod = :pm2 "
                + " or  b.paymentMethod = :pm3 "
                + " or  b.paymentMethod = :pm4)";
        HashMap hm = new HashMap();
        hm.put("bType", BillType.PharmacySale);
        hm.put("dep", d);
        hm.put("fromDate", fromDate);
        hm.put("toDate", toDate);
        hm.put("pm1", PaymentMethod.Cash);
        hm.put("pm2", PaymentMethod.Card);
        hm.put("pm3", PaymentMethod.Cheque);
        hm.put("pm4", PaymentMethod.Slip);
        double netTotal = getBillFacade().findDoubleByJpql(sql, hm, TemporalType.TIMESTAMP);

        return netTotal;
    }

    public double calInstitutionSale(Date fromDate, Date toDate, Institution institution, BillType billType) {
        String sql = "Select sum(b.netTotal)"
                + " from Bill b "
                + " where b.retired=false"
                + " and b.billType=:bType"
                + " and b.referenceBill.institution=:ins "
                + " and b.createdAt between :fromDate and :toDate "
                + " and (b.paymentMethod = :pm1 "
                + " or  b.paymentMethod = :pm2 "
                + " or  b.paymentMethod = :pm3 "
                + " or  b.paymentMethod = :pm4)";
        HashMap hm = new HashMap();
        hm.put("bType", billType);
        hm.put("ins", institution);
        hm.put("fromDate", fromDate);
        hm.put("toDate", toDate);
        hm.put("pm1", PaymentMethod.Cash);
        hm.put("pm2", PaymentMethod.Card);
        hm.put("pm3", PaymentMethod.Cheque);
        hm.put("pm4", PaymentMethod.Slip);
        double netTotal = getBillFacade().findDoubleByJpql(sql, hm, TemporalType.TIMESTAMP);

        return netTotal;
    }

    public double calInstitutionSaleCredit(Date fromDate, Date toDate, Institution institution, BillType billType) {
        String sql = "Select sum(b.netTotal)"
                + " from Bill b "
                + " where b.retired=false"
                + " and b.billType=:bType"
                + " and b.referenceBill.institution=:ins "
                + " and b.createdAt between :fromDate and :toDate "
                + " and b.paymentMethod=:pm ";
        HashMap hm = new HashMap();
        hm.put("bType", billType);
        hm.put("ins", institution);
        hm.put("fromDate", fromDate);
        hm.put("toDate", toDate);
        hm.put("pm", PaymentMethod.Credit);
        double netTotal = getBillFacade().findDoubleByJpql(sql, hm, TemporalType.TIMESTAMP);

        return netTotal;
    }

    public double calChannelTotal(Date fromDate, Date toDate, Institution institution) {
        BillType[] billTypes = {BillType.ChannelAgent, BillType.ChannelCash, BillType.ChannelPaid, BillType.ChannelStaff};
        List<BillType> bts = Arrays.asList(billTypes);

        String sql = "Select sum(b.netTotal)"
                + " from Bill b "
                + " where b.retired=false "
                //                + " and b.cancelled=false "
                //                + " and b.refunded=false "
                + " and b.billType in :bType "
                + " and b.institution=:ins "
                + " and b.createdAt between :fromDate and :toDate ";

        HashMap hm = new HashMap();
        hm.put("bType", bts);
        hm.put("ins", institution);
        hm.put("fromDate", fromDate);
        hm.put("toDate", toDate);
        double netTotal = getBillFacade().findDoubleByJpql(sql, hm, TemporalType.TIMESTAMP);

        return netTotal;
    }

    public double calBillTotal(BillType billType, Date fromDate, Date toDate, Institution institution) {
        String sql;
        sql = " SELECT sum(b.netTotal) "
                + " FROM Bill b"
                + " WHERE b.retired=false "
                + " and b.billType = :bTp "
                + " and b.institution=:ins "
                + " and b.createdAt between :fromDate and :toDate "
                + " order by b.id";

        Map temMap = new HashMap();
        temMap.put("fromDate", fromDate);
        temMap.put("toDate", toDate);
        temMap.put("bTp", billType);
        temMap.put("ins", institution);

        return getBillFacade().findDoubleByJpql(sql, temMap, TemporalType.TIMESTAMP);
    }

    public double calBillTotal(List<BillTypeAtomic> billTypeAtomics, Date fromDate, Date toDate, Institution institution) {
        String sql;
        sql = " SELECT sum(b.netTotal) "
                + " FROM Bill b"
                + " WHERE b.retired=false "
                + " and b.billTypeAtomic in :btas "
                + " and b.institution=:ins "
                + " and b.createdAt between :fromDate and :toDate "
                + " order by b.id";

        Map temMap = new HashMap();

        temMap.put("fromDate", fromDate);
        temMap.put("toDate", toDate);
        temMap.put("btas", billTypeAtomics);
        temMap.put("ins", institution);

        return getBillFacade().findDoubleByJpql(sql, temMap, TemporalType.TIMESTAMP);
    }

    public double calBillTotal(List<BillTypeAtomic> billTypeAtomics, Date fromDate, Date toDate, Institution institution, Institution site, Department department) {
        String jpql;
        jpql = " SELECT sum(b.netTotal) "
                + " FROM Bill b"
                + " WHERE b.retired=false "
                + " and b.billTypeAtomic in :btas "
                + " and b.createdAt between :fromDate and :toDate ";

        Map params = new HashMap();

        if (institution != null) {
            jpql += " and b.institution=:ins ";
            params.put("ins", institution);
        }
        if (department != null) {
            jpql += " and b.department=:dep ";
            params.put("dep", department);
        }
        if (site != null) {
            jpql += " and b.department.site=:site ";
            params.put("site", site);
        }
        jpql += " order by b.id";

        params.put("fromDate", fromDate);
        params.put("toDate", toDate);
        params.put("btas", billTypeAtomics);

        return getBillFacade().findDoubleByJpql(jpql, params, TemporalType.TIMESTAMP);
    }

    /** Same as calBillTotal with site and department, but a query failure propagates. */
    public double calBillTotalStrict(List<BillTypeAtomic> billTypeAtomics, Date fromDate, Date toDate, Institution institution, Institution site, Department department) {
        String jpql;
        jpql = " SELECT sum(b.netTotal) "
                + " FROM Bill b"
                + " WHERE b.retired=false "
                + " and b.billTypeAtomic in :btas "
                + " and b.createdAt between :fromDate and :toDate ";

        Map params = new HashMap();

        if (institution != null) {
            jpql += " and b.institution=:ins ";
            params.put("ins", institution);
        }
        if (department != null) {
            jpql += " and b.department=:dep ";
            params.put("dep", department);
        }
        if (site != null) {
            jpql += " and b.department.site=:site ";
            params.put("site", site);
        }
        jpql += " order by b.id";

        params.put("fromDate", fromDate);
        params.put("toDate", toDate);
        params.put("btas", billTypeAtomics);

        return getBillFacade().findDoubleByJpqlStrict(jpql, params, TemporalType.TIMESTAMP);
    }

    @Deprecated // Use calBillTotal(List<BillTypeAtomic> billTypeAtomics, Date fromDate, Date toDate, Institution institution, Institution site, Department department)
    public double calBillTotal(BillType billType, boolean isOpd, Date fromDate, Date toDate, Institution institution) {
        String sql;
        Map temMap = new HashMap();
        sql = " SELECT sum(b.netValue) "
                + " FROM BillItem b"
                + " WHERE b.bill.retired=false "
                + " and b.bill.billType = :bTp "
                + " and b.bill.institution=:ins "
                + " and b.bill.createdAt between :fromDate and :toDate ";

        if (isOpd) {
            sql += " and b.referenceBill.billType=:refTp";
            temMap.put("refTp", BillType.OpdBill);
        } else {
            sql += " and b.patientEncounter is not null ";
        }

        temMap.put("fromDate", fromDate);
        temMap.put("toDate", toDate);
        temMap.put("bTp", billType);
        temMap.put("ins", institution);

        return getBillFacade().findDoubleByJpql(sql, temMap, TemporalType.TIMESTAMP);
    }

    public double calBillTotalPharmacy(BillType billType, Date fromDate, Date toDate, Institution institution) {
        String sql;
        Map temMap = new HashMap();
        sql = " SELECT sum(b.netValue) "
                + " FROM BillItem b"
                + " WHERE b.bill.retired=false "
                + " and b.bill.billType = :bTp "
                + " and b.bill.institution=:ins "
                + " and b.bill.createdAt between :fromDate and :toDate "
                + " and b.referenceBill.billType in :refTp ";

        temMap.put("refTp", Arrays.asList(new BillType[]{BillType.PharmacySale, BillType.PharmacyWholeSale}));
        temMap.put("fromDate", fromDate);
        temMap.put("toDate", toDate);
        temMap.put("bTp", billType);
        temMap.put("ins", institution);

        return getBillFacade().findDoubleByJpql(sql, temMap, TemporalType.TIMESTAMP);
    }

    public double calBillTotalPharmacyold(BillType billType, Date fromDate, Date toDate, Institution institution) {
        String sql;
        Map temMap = new HashMap();
        sql = " SELECT sum(b.netTotal) "
                + " FROM Bill b"
                + " WHERE b.retired=false "
                + " and b.billType = :bTp "
                + " and b.institution=:ins "
                + " and b.createdAt between :fromDate and :toDate "
                + " and b.referenceBill.billType in :refTp ";

        temMap.put("refTp", Arrays.asList(new BillType[]{BillType.PharmacySale, BillType.PharmacyWholeSale}));
        temMap.put("fromDate", fromDate);
        temMap.put("toDate", toDate);
        temMap.put("bTp", billType);
        temMap.put("ins", institution);

        return getBillFacade().findDoubleByJpql(sql, temMap, TemporalType.TIMESTAMP);
    }

    public List<Bill> fetchBills(PaymentMethod paymentMethod, Date fromDate, Date toDate, Institution institution) {
        List<Bill> lstBills;
        String sql;
        Map temMap = new HashMap();
        sql = "select b from Bill b "
                + " where type(b)!=:type "
                + " and b.institution=:ins "
                + " and b.paymentMethod = :bTp "
                + " and b.createdAt between :fromDate and :toDate "
                + " and b.retired=false"
                + " order by b.id desc  ";

        temMap.put("bTp", paymentMethod);
        temMap.put("toDate", toDate);
        temMap.put("fromDate", fromDate);
        temMap.put("type", PreBill.class);
        temMap.put("ins", institution);
        lstBills = getBillFacade().findByJpql(sql, temMap, TemporalType.TIMESTAMP);

        return lstBills;

    }

    public double calBillTotal(PaymentMethod paymentMethod, Date fromDate, Date toDate, Institution institution) {

        String sql;
        Map temMap = new HashMap();
        sql = "select sum(b.netTotal) "
                + " from Bill b "
                + " where type(b)!=:type "
                + " and b.institution=:ins "
                + " and b.paymentMethod = :bTp "
                + " and b.createdAt between :fromDate and :toDate "
                + " and b.retired=false"
                + " order by b.id desc  ";

        temMap.put("bTp", paymentMethod);
        temMap.put("toDate", toDate);
        temMap.put("fromDate", fromDate);
        temMap.put("type", PreBill.class);
        temMap.put("ins", institution);

        return getBillFacade().findDoubleByJpql(sql, temMap, TemporalType.TIMESTAMP);

    }

    /**
     * OPD batch bills (sale, cashier collection and cancellation). Each one
     * holds the same payment as its individual bills, so a report that sums by
     * payment method must skip them. The individual bills (sale, collection and
     * "cancellation during batch bill cancellation") stay counted, so a sale
     * and its cancellation net to zero.
     */
    public static List<BillTypeAtomic> batchBillsToSkipInPaymentTotals() {
        return Arrays.asList(
                BillTypeAtomic.OPD_BATCH_BILL_WITH_PAYMENT,
                BillTypeAtomic.PACKAGE_OPD_BATCH_BILL_WITH_PAYMENT,
                BillTypeAtomic.OPD_BATCH_BILL_PAYMENT_COLLECTION_AT_CASHIER,
                BillTypeAtomic.PACKAGE_OPD_BATCH_BILL_PAYMENT_COLLECTION_AT_CASHIER,
                BillTypeAtomic.OPD_BATCH_BILL_CANCELLATION,
                BillTypeAtomic.PACKAGE_OPD_BATCH_BILL_CANCELLATION);
    }

    /**
     * JPQL for bills (or their net total) by payment method that skips the
     * batch bills in {@link #batchBillsToSkipInPaymentTotals()}. Bills with no
     * atomic type (old data) are kept.
     */
    static String paymentMethodBillsWithoutBatchJpql(boolean totalOnly) {
        return paymentMethodBillsWithoutBatchJpql(totalOnly, false);
    }

    static String paymentMethodBillsWithoutBatchJpql(boolean totalOnly, boolean includeVat) {
        return "select " + (totalOnly ? (includeVat ? "sum(b.netTotal+b.vat)" : "sum(b.netTotal)") : "b")
                + " from Bill b "
                + " where type(b)!=:type "
                + " and b.institution=:ins "
                + " and b.paymentMethod = :bTp "
                + " and (b.billTypeAtomic is null or b.billTypeAtomic not in :skipAtomic) "
                + " and b.createdAt between :fromDate and :toDate "
                + " and b.retired=false"
                + (totalOnly ? "" : " order by b.id desc ");
    }

    private Map<String, Object> paymentMethodBillsWithoutBatchParams(PaymentMethod paymentMethod, Date fromDate, Date toDate, Institution institution) {
        Map<String, Object> temMap = new HashMap<>();
        temMap.put("bTp", paymentMethod);
        temMap.put("toDate", toDate);
        temMap.put("fromDate", fromDate);
        temMap.put("type", PreBill.class);
        temMap.put("ins", institution);
        temMap.put("skipAtomic", batchBillsToSkipInPaymentTotals());
        return temMap;
    }

    /**
     * Same as fetchBills(PaymentMethod, Date, Date, Institution) but without
     * the OPD batch bills, so the batch is not counted on top of its bills.
     */
    public List<Bill> fetchBillsWithoutBatchBills(PaymentMethod paymentMethod, Date fromDate, Date toDate, Institution institution) {
        return getBillFacade().findByJpql(paymentMethodBillsWithoutBatchJpql(false),
                paymentMethodBillsWithoutBatchParams(paymentMethod, fromDate, toDate, institution), TemporalType.TIMESTAMP);
    }

    /**
     * Same as calBillTotal(PaymentMethod, Date, Date, Institution) but without
     * the OPD batch bills.
     */
    public double calBillTotalWithoutBatchBills(PaymentMethod paymentMethod, Date fromDate, Date toDate, Institution institution) {
        return getBillFacade().findDoubleByJpql(paymentMethodBillsWithoutBatchJpql(true),
                paymentMethodBillsWithoutBatchParams(paymentMethod, fromDate, toDate, institution), TemporalType.TIMESTAMP);
    }

    /**
     * Same as calBillTotalWithVat(PaymentMethod, Date, Date, Institution) but
     * without the OPD batch bills.
     */
    public double calBillTotalWithVatWithoutBatchBills(PaymentMethod paymentMethod, Date fromDate, Date toDate, Institution institution) {
        return getBillFacade().findDoubleByJpql(paymentMethodBillsWithoutBatchJpql(true, true),
                paymentMethodBillsWithoutBatchParams(paymentMethod, fromDate, toDate, institution), TemporalType.TIMESTAMP);
    }

    public double calBillTotalWithVat(PaymentMethod paymentMethod, Date fromDate, Date toDate, Institution institution) {

        String sql;
        Map temMap = new HashMap();
        sql = "select sum(b.netTotal+b.vat) "
                + " from Bill b "
                + " where type(b)!=:type "
                + " and b.institution=:ins "
                + " and b.paymentMethod = :bTp "
                + " and b.createdAt between :fromDate and :toDate "
                + " and b.retired=false"
                + " order by b.id desc  ";

        temMap.put("bTp", paymentMethod);
        temMap.put("toDate", toDate);
        temMap.put("fromDate", fromDate);
        temMap.put("type", PreBill.class);
        temMap.put("ins", institution);

        return getBillFacade().findDoubleByJpql(sql, temMap, TemporalType.TIMESTAMP);

    }

    public List<Object[]> fetchDepartmentSale(Date fromDate, Date toDate, Institution institution, BillType billType) {
        PaymentMethod[] pms = new PaymentMethod[]{PaymentMethod.Cash, PaymentMethod.Card, PaymentMethod.Cheque, PaymentMethod.Slip};

        // Sum from the child Payment rows (p.paidValue) instead of filtering whole bills by the
        // bill-level paymentMethod. A bill settled with more than one method has
        // bill.paymentMethod = MultiplePaymentMethods; filtering on the bill-level method dropped
        // such bills entirely, even though their actual payments were Cash/Card/Cheque/Slip. The
        // Daily Return report sums child payments and therefore counts them, which caused the QB
        // Import figure to fall short. Filtering on p.paymentMethod captures the individual
        // components of split-payment bills while still excluding credit/deposit portions.
        // See hmislk/hmis#21639.
        String sql = "Select b.referenceBill.department,"
                + " sum(p.paidValue) "
                + " from Payment p "
                + " join p.bill b "
                + " where b.retired=false"
                + " and p.retired=false"
                + " and  b.billType=:bType"
                + " and b.referenceBill.department.institution=:ins "
                + " and b.createdAt between :fromDate and :toDate "
                + " and p.paymentMethod in :pm"
                + " and type(b)!=:cl "
                + " group by b.referenceBill.department"
                + " order by b.referenceBill.department.name";
        HashMap hm = new HashMap();
        hm.put("bType", billType);
        hm.put("cl", PreBill.class);
        hm.put("ins", institution);
        hm.put("fromDate", fromDate);
        hm.put("toDate", toDate);
        hm.put("pm", Arrays.asList(pms));
        return getBillFacade().findAggregates(sql, hm, TemporalType.TIMESTAMP);

    }

    public List<Object[]> fetchDepartmentSaleCredit(Date fromDate, Date toDate, Institution institution, BillType billType) {
        PaymentMethod[] pms = new PaymentMethod[]{PaymentMethod.Credit};

        String sql = "Select b.referenceBill.department,"
                + " sum(b.netTotal) "
                + " from Bill b "
                + " where b.retired=false"
                + " and  b.billType=:bType"
                + " and b.referenceBill.department.institution=:ins "
                + " and b.createdAt between :fromDate and :toDate "
                + " and b.paymentMethod in :pm"
                + " and type(b)!=:cl "
                + " group by b.referenceBill.department"
                + " order by b.referenceBill.department.name";
        HashMap hm = new HashMap();
        hm.put("bType", billType);
        hm.put("cl", PreBill.class);
        hm.put("ins", institution);
        hm.put("fromDate", fromDate);
        hm.put("toDate", toDate);
        hm.put("pm", Arrays.asList(pms));
        return getBillFacade().findAggregates(sql, hm, TemporalType.TIMESTAMP);

    }

    public List<Object[]> fetchChannelBills(Date fromDate, Date toDate, Institution institution) {
        BillType[] billTypes = {BillType.ChannelAgent, BillType.ChannelCash, BillType.ChannelPaid, BillType.ChannelStaff};
        List<BillType> bts = Arrays.asList(billTypes);

        String sql = "Select b.toDepartment,"
                + " sum(b.netTotal) "
                + " from Bill b "
                + " where b.retired=false"
                //                + " and b.cancelled=false "
                //                + " and b.refunded=false "
                + " and  b.billType in :bType"
                + " and b.toDepartment.institution=:ins "
                + " and b.createdAt between :fromDate and :toDate "
                + " group by b.toDepartment"
                + " order by b.toDepartment.name";

        HashMap hm = new HashMap();
        hm.put("bType", bts);
        hm.put("ins", institution);
        hm.put("fromDate", fromDate);
        hm.put("toDate", toDate);
        return getBillFacade().findAggregates(sql, hm, TemporalType.TIMESTAMP);

    }

    public List<Item> fetchBilledOpdItem(Category d, Date fromDate, Date toDate, Institution institution) {
        String sql;
        Map temMap = new HashMap();
        if (d == null) {
            return new ArrayList<>();
        }
        sql = "select distinct(bi.item) "
                + " FROM BillItem bi where "
                + "  bi.bill.institution=:ins "
                + " and bi.item.department.institution=:ins "
                + " and  bi.bill.billType= :bTp  "
                + " and bi.item.category=:cat"
                + " and  bi.bill.createdAt between :fromDate and :toDate "
                + " and ( bi.bill.paymentMethod = :pm1 "
                + " or  bi.bill.paymentMethod = :pm2 "
                + " or  bi.bill.paymentMethod = :pm3 "
                + " or  bi.bill.paymentMethod = :pm4)"
                + " order by bi.item.name";
        temMap.put("toDate", toDate);
        temMap.put("fromDate", fromDate);
        temMap.put("ins", institution);
        temMap.put("cat", d);
        temMap.put("bTp", BillType.OpdBill);
        temMap.put("pm1", PaymentMethod.Cash);
        temMap.put("pm2", PaymentMethod.Card);
        temMap.put("pm3", PaymentMethod.Cheque);
        temMap.put("pm4", PaymentMethod.Slip);
        List<Item> tmp = getItemFacade().findByJpql(sql, temMap, TemporalType.TIMESTAMP);

        return tmp;

    }

    public List<Object[]> fetchBilledDepartmentItemCalTotal(Date fromDate, Date toDate, Department department) {
        String sql;
        Map temMap = new HashMap();

        sql = "select bf.toDepartment,sum(bf.netTotal) "
                + " FROM Bill bf "
                + " where bf.department=:ins "
                + " and  bf.billType= :bTp  "
                + " and  bf.createdAt between :fromDate and :toDate ";

        temMap.put("toDate", toDate);
        temMap.put("fromDate", fromDate);
        temMap.put("ins", department);
        temMap.put("bTp", BillType.PharmacyIssue);

        return getBillFeeFacade().findAggregates(sql, temMap, TemporalType.TIMESTAMP);

    }

    public List<Object[]> fetchBilledDepartmentItem(Date fromDate, Date toDate, Department department) {
        String sql;
        Map temMap = new HashMap();

        sql = "select bf.toDepartment,sum(bf.netTotal) "
                + " FROM Bill bf "
                + " where bf.department=:ins "
                + " and  bf.billType= :bTp  "
                + " and  bf.createdAt between :fromDate and :toDate "
                + " group by bf.toDepartment"
                + " order by bf.toDepartment.name  ";
        temMap.put("toDate", toDate);
        temMap.put("fromDate", fromDate);
        temMap.put("ins", department);
        temMap.put("bTp", BillType.PharmacyIssue);

        return getBillFeeFacade().findAggregates(sql, temMap, TemporalType.TIMESTAMP);

    }

    public List<Object[]> fetchBilledDepartmentItem(Date fromDate, Date toDate, Department department, BillType bt) {
        String sql;
        Map temMap = new HashMap();

        sql = "select b.toDepartment,sum(b.netTotal) "
                + " FROM Bill b "
                + " where b.department=:dept "
                + " and  b.billType= :bTp  "
                + " and  b.createdAt between :fromDate and :toDate "
                + " group by b.toDepartment"
                + " order by b.toDepartment.name  ";
        temMap.put("toDate", toDate);
        temMap.put("fromDate", fromDate);
        temMap.put("dept", department);
        temMap.put("bTp", bt);

        return getBillFeeFacade().findAggregates(sql, temMap, TemporalType.TIMESTAMP);

    }

    public List<Object[]> fetchBilledDepartmentItem(Date fromDate, Date toDate, Department department, BillType bt, boolean toDep) {
        String sql;
        Map temMap = new HashMap();

        sql = "select ";
        if (toDep) {
            sql += " b.toDepartment";
        } else {
            sql += " b.fromDepartment";
        }
        sql += ",sum(b.netTotal) "
                + " FROM Bill b "
                + " where b.department=:dept "
                + " and  b.billType= :bTp  "
                + " and  b.createdAt between :fromDate and :toDate ";
        if (toDep) {
            sql += " group by b.toDepartment "
                    + " order by b.toDepartment.name ";
        } else {
            sql += " group by b.fromDepartment"
                    + " order by b.fromDepartment.name";
        }
        temMap.put("toDate", toDate);
        temMap.put("fromDate", fromDate);
        temMap.put("dept", department);
        temMap.put("bTp", bt);

        return getBillFeeFacade().findAggregates(sql, temMap, TemporalType.TIMESTAMP);

    }

    public List<Object[]> fetchBilledDepartmentBillItem(Date fromDate, Date toDate, Department department, BillType bt, boolean toDep) {
        String sql;
        Map temMap = new HashMap();

        sql = "select ";
        if (toDep) {
            sql += " bi.bill.toDepartment";
        } else {
            sql += " bi.bill.fromDepartment";
        }
        sql += ",sum(bi.pharmaceuticalBillItem.itemBatch.retailsaleRate*bi.pharmaceuticalBillItem.qty) "
                + ",sum(bi.pharmaceuticalBillItem.itemBatch.purcahseRate*bi.pharmaceuticalBillItem.qty) "
                + " FROM BillItem bi "
                + " where bi.bill.department=:dept "
                + " and  bi.bill.billType= :bTp  "
                + " and  bi.bill.createdAt between :fromDate and :toDate ";
        if (toDep) {
            sql += " group by bi.bill.toDepartment "
                    + " order by bi.bill.toDepartment.name ";
        } else {
            sql += " group by bi.bill.fromDepartment"
                    + " order by bi.bill.fromDepartment.name";
        }
        temMap.put("toDate", toDate);
        temMap.put("fromDate", fromDate);
        temMap.put("dept", department);
        temMap.put("bTp", bt);

        return getBillFeeFacade().findAggregates(sql, temMap, TemporalType.TIMESTAMP);

    }

    /**
     * Fetch department-wise financial data using BillFinanceDetails (matching
     * DTO approach) Returns [toDepartment/fromDepartment, netTotal,
     * totalRetailSaleValue, totalCostValue]
     */
    public List<Object[]> fetchBilledDepartmentFinanceDetails(Date fromDate, Date toDate, Department department, BillType bt, boolean toDep) {
        String sql;
        Map temMap = new HashMap();

        sql = "select ";
        if (toDep) {
            sql += " b.toDepartment";
        } else {
            sql += " b.fromDepartment";
        }
        sql += ",sum(COALESCE(bfd.lineNetTotal, 0.0)), "
                + "sum(COALESCE(bfd.totalPurchaseValue, 0.0)), "
                + "sum(COALESCE(bfd.totalRetailSaleValue, 0.0)), "
                + "sum(COALESCE(bfd.totalCostValue, 0.0)) "
                + " FROM Bill b "
                + " LEFT JOIN b.billFinanceDetails bfd "
                + " where ";
        if (toDep) {
            sql += " b.department=:dept ";
        } else {
            sql += " b.fromDepartment=:dept ";
        }
        sql += " and  b.billType= :bTp  "
                + " and  b.createdAt between :fromDate and :toDate ";
        if (toDep) {
            sql += " group by b.toDepartment "
                    + " order by b.toDepartment.name ";
        } else {
            sql += " group by b.fromDepartment"
                    + " order by b.fromDepartment.name";
        }
        temMap.put("toDate", toDate);
        temMap.put("fromDate", fromDate);
        temMap.put("dept", department);
        temMap.put("bTp", bt);

        return getBillFeeFacade().findAggregates(sql, temMap, TemporalType.TIMESTAMP);
    }

    /**
     * Enhanced method to fetch department-wise financial data with flexible
     * filtering Returns [toDepartment, netTotal, totalPurchaseValue,
     * totalRetailSaleValue, totalCostValue] Supports filtering by
     * fromDepartment, toDepartment, both, or none
     */
    public List<Object[]> fetchBilledDepartmentFinanceDetailsEnhanced(Date fromDate, Date toDate,
            Department fromDepartment, Department toDepartment, BillType bt) {
        String sql;
        Map temMap = new HashMap();

        sql = "select b.toDepartment, "
                + "sum(COALESCE(bfd.lineNetTotal, 0.0)), "
                + "sum(COALESCE(bfd.totalPurchaseValue, 0.0)), "
                + "sum(COALESCE(bfd.totalRetailSaleValue, 0.0)), "
                + "sum(COALESCE(bfd.totalCostValue, 0.0)) "
                + " FROM Bill b "
                + " LEFT JOIN b.billFinanceDetails bfd "
                + " where b.billType = :bTp "
                + " and b.createdAt between :fromDate and :toDate ";

        if (fromDepartment != null) {
            sql += " and b.department = :fromDept ";
            temMap.put("fromDept", fromDepartment);
        }

        if (toDepartment != null) {
            sql += " and b.toDepartment = :toDept ";
            temMap.put("toDept", toDepartment);
        }

        sql += " group by b.toDepartment "
                + " order by b.toDepartment.name ";

        temMap.put("toDate", toDate);
        temMap.put("fromDate", fromDate);
        temMap.put("bTp", bt);

        return getBillFeeFacade().findAggregates(sql, temMap, TemporalType.TIMESTAMP);
    }

    /**
     * Method to fetch transfer data with both from and to department
     * information Returns [fromDepartment, toDepartment, netTotal,
     * totalPurchaseValue, totalRetailSaleValue, totalCostValue]
     */
    public List<Object[]> fetchBilledDepartmentFinanceDetailsWithFromAndTo(Date fromDate, Date toDate,
            Department fromDepartment, Department toDepartment, BillType bt) {
        String sql;
        Map temMap = new HashMap();

        sql = "select b.fromDepartment, b.toDepartment, "
                + "sum(COALESCE(bfd.lineNetTotal, 0.0)), "
                + "sum(COALESCE(bfd.totalPurchaseValue, 0.0)), "
                + "sum(COALESCE(bfd.totalRetailSaleValue, 0.0)), "
                + "sum(COALESCE(bfd.totalCostValue, 0.0)) "
                + " FROM Bill b "
                + " LEFT JOIN b.billFinanceDetails bfd "
                + " where b.billType = :bTp "
                + " and b.createdAt between :fromDate and :toDate ";

        if (fromDepartment != null) {
            sql += " and b.fromDepartment = :fromDept ";
            temMap.put("fromDept", fromDepartment);
        }

        if (toDepartment != null) {
            sql += " and b.toDepartment = :toDept ";
            temMap.put("toDept", toDepartment);
        }

        sql += " group by b.fromDepartment, b.toDepartment "
                + " order by b.fromDepartment.name, b.toDepartment.name ";

        temMap.put("toDate", toDate);
        temMap.put("fromDate", fromDate);
        temMap.put("bTp", bt);

        return getBillFeeFacade().findAggregates(sql, temMap, TemporalType.TIMESTAMP);
    }

    /**
     * Transfer Receive summary totals per from/to department, in the stock-in
     * view (#18285/#18286): a receive counts positive and a cancellation or
     * refund negative, whatever sign is stored. The other rules match the
     * Transfer Receive by Bill query (b.retired = false, the same
     * finance-detail columns), plus the PHARMACY_RECEIVE_PRE exclusion.
     */
    public List<Object[]> fetchSignedTransferReceiveDepartmentTotals(Date fromDate, Date toDate,
            Department fromDepartment, Department toDepartment) {
        // Sum magnitudes per department pair and atomic, then apply the atomic's sign here.
        String sql = "select b.fromDepartment, b.toDepartment, b.billTypeAtomic, "
                + "sum(ABS(COALESCE(bfd.lineNetTotal, 0.0))), "
                + "sum(ABS(COALESCE(bfd.totalPurchaseValue, 0.0))), "
                + "sum(ABS(COALESCE(bfd.totalRetailSaleValue, 0.0))), "
                + "sum(ABS(COALESCE(bfd.totalCostValue, 0.0))) "
                + " FROM Bill b "
                + " LEFT JOIN b.billFinanceDetails bfd "
                + " where b.billType = :bTp "
                + " and b.retired = false "
                + " and (b.billTypeAtomic is null or b.billTypeAtomic <> :preAtomic) "
                + " and b.createdAt between :fromDate and :toDate ";

        Map temMap = new HashMap();
        if (fromDepartment != null) {
            sql += " and b.fromDepartment = :fromDept ";
            temMap.put("fromDept", fromDepartment);
        }
        if (toDepartment != null) {
            sql += " and b.toDepartment = :toDept ";
            temMap.put("toDept", toDepartment);
        }

        sql += " group by b.fromDepartment, b.toDepartment, b.billTypeAtomic "
                + " order by b.fromDepartment.name, b.toDepartment.name ";

        temMap.put("toDate", toDate);
        temMap.put("fromDate", fromDate);
        temMap.put("bTp", BillType.PharmacyTransferReceive);
        temMap.put("preAtomic", BillTypeAtomic.PHARMACY_RECEIVE_PRE);

        List<Object[]> rows = getBillFeeFacade().findAggregates(sql, temMap, TemporalType.TIMESTAMP);
        // Merge into one row per department pair: [fromDept, toDept, transfer, purchase, sale, cost].
        java.util.LinkedHashMap<String, Object[]> merged = new java.util.LinkedHashMap<>();
        if (rows != null) {
            for (Object[] r : rows) {
                Department fromDept = (Department) r[0];
                Department toDept = (Department) r[1];
                BillTypeAtomic atomic = (BillTypeAtomic) r[2];
                boolean negative = atomic != null
                        && (atomic.getBillCategory() == com.divudi.core.data.BillCategory.CANCELLATION
                        || atomic.getBillCategory() == com.divudi.core.data.BillCategory.REFUND);
                double sign = negative ? -1.0 : 1.0;
                String key = (fromDept == null ? "null" : String.valueOf(fromDept.getId()))
                        + "|" + (toDept == null ? "null" : String.valueOf(toDept.getId()));
                Object[] m = merged.get(key);
                if (m == null) {
                    m = new Object[]{fromDept, toDept, 0.0, 0.0, 0.0, 0.0};
                    merged.put(key, m);
                }
                for (int i = 0; i < 4; i++) {
                    Object v = r[3 + i];
                    double d = v instanceof Number ? ((Number) v).doubleValue() : 0.0;
                    m[2 + i] = (Double) m[2 + i] + sign * d;
                }
            }
        }
        return new ArrayList<>(merged.values());
    }

    public List<Object[]> fetchBilledDepartmentItemStore(Date fromDate, Date toDate, Department department) {
        String sql;
        Map temMap = new HashMap();

        sql = "select bf.toDepartment,sum(bf.netTotal) "
                + " FROM Bill bf "
                + " where bf.department=:ins "
                + " and  bf.billType= :bTp  "
                + " and  bf.createdAt between :fromDate and :toDate "
                + " group by bf.toDepartment"
                + " order by bf.toDepartment.name  ";
        temMap.put("toDate", toDate);
        temMap.put("fromDate", fromDate);
        temMap.put("ins", department);
        temMap.put("bTp", BillType.StoreIssue);

        return getBillFeeFacade().findAggregates(sql, temMap, TemporalType.TIMESTAMP);

    }

    public double calNetTotalBilledDepartmentItem(Date fromDate, Date toDate, Department department) {
        String sql;
        Map temMap = new HashMap();

        sql = "select bf.toDepartment,sum(bf.netTotal) "
                + " FROM Bill bf "
                + " where bf.department=:ins "
                + " and  bf.billType= :bTp  "
                + " and  bf.createdAt between :fromDate and :toDate "
                + " group by bf.toDepartment"
                + " order by bf.toDepartment.name  ";
        temMap.put("toDate", toDate);
        temMap.put("fromDate", fromDate);
        temMap.put("ins", department);
        temMap.put("bTp", BillType.PharmacyIssue);

        return getBillFeeFacade().findDoubleByJpql(sql, temMap, TemporalType.TIMESTAMP);

    }

    public double calNetTotalBilledDepartmentItemStore(Date fromDate, Date toDate, Department department) {
        String sql;
        Map temMap = new HashMap();

        sql = "select sum(bf.netTotal) "
                + " FROM Bill bf "
                + " where bf.department=:ins "
                + " and  bf.billType= :bTp  "
                + " and  bf.createdAt between :fromDate and :toDate ";
        temMap.put("toDate", toDate);
        temMap.put("fromDate", fromDate);
        temMap.put("ins", department);
        temMap.put("bTp", BillType.StoreIssue);

        return getBillFeeFacade().findDoubleByJpql(sql, temMap, TemporalType.TIMESTAMP);

    }

    public List<Object[]> fetchBilledOpdItem(Category d, FeeType feeType, Date fromDate, Date toDate, Institution institution) {
        String sql;
        Map temMap = new HashMap();

        sql = "select bf.billItem.item,sum(bf.feeValue) "
                + " FROM BillFee bf "
                + " where bf.billItem.bill.institution=:ins "
                + " and (bf.collectedByDoctorAtBilling = false or bf.collectedByDoctorAtBilling is null)"
                + " and bf.billItem.item.department.institution=:ins "
                + " and  bf.billItem.bill.billType= :bTp  "
                + " and bf.billItem.item.category=:cat"
                + " and bf.fee.feeType=:ftp "
                + " and  bf.billItem.bill.createdAt between :fromDate and :toDate "
                + " and ( bf.billItem.bill.paymentMethod = :pm1 "
                + " or  bf.billItem.bill.paymentMethod = :pm2 "
                + " or  bf.billItem.bill.paymentMethod = :pm3 "
                + " or  bf.billItem.bill.paymentMethod = :pm4)"
                + " group by bf.billItem.item"
                + " order by bf.billItem.item.name  ";
        temMap.put("toDate", toDate);
        temMap.put("fromDate", fromDate);
        temMap.put("ins", institution);
        temMap.put("cat", d);
        temMap.put("ftp", feeType);
        temMap.put("bTp", BillType.OpdBill);
        temMap.put("pm1", PaymentMethod.Cash);
        temMap.put("pm2", PaymentMethod.Card);
        temMap.put("pm3", PaymentMethod.Cheque);
        temMap.put("pm4", PaymentMethod.Slip);
        return getBillFeeFacade().findAggregates(sql, temMap, TemporalType.TIMESTAMP);

    }

    public long calBilledItemCount(Item i, Date fromDate, Date toDate, Institution institution) {
        long billed, cancelled, refunded;
        billed = cancelled = refunded = 0l;

        billed = billItemCount(new BilledBill(), i, fromDate, toDate, institution);
        cancelled = billItemCount(new CancelledBill(), i, fromDate, toDate, institution);
        refunded = billItemCount(new RefundBill(), i, fromDate, toDate, institution);

        return billed - (cancelled + refunded);

    }

    public double calFeeValue(Item i, FeeType feeType, Date fromDate, Date toDate, Institution institution) {
        String sql = "SELECT sum(bf.feeValue) FROM BillFee bf "
                + " WHERE bf.bill.billType=:bTp "
                + " and (bf.collectedByDoctorAtBilling = false or bf.collectedByDoctorAtBilling is null)"
                + " and bf.fee.feeType=:ftp "
                + " and bf.bill.institution=:ins "
                + " and bf.bill.createdAt between :fromDate and :toDate "
                + " and bf.billItem.item=:itm"
                + " and ( bf.bill.paymentMethod = :pm1 "
                + " or  bf.bill.paymentMethod = :pm2"
                + " or  bf.bill.paymentMethod = :pm3 "
                + " or  bf.bill.paymentMethod = :pm4)";

        HashMap temMap = new HashMap();
        temMap.put("toDate", toDate);
        temMap.put("fromDate", fromDate);
        temMap.put("ins", institution);
        temMap.put("itm", i);
        temMap.put("bTp", BillType.OpdBill);
        temMap.put("ftp", feeType);
        temMap.put("pm1", PaymentMethod.Cash);
        temMap.put("pm2", PaymentMethod.Card);
        temMap.put("pm3", PaymentMethod.Cheque);
        temMap.put("pm4", PaymentMethod.Slip);
        return getBillFeeFacade().findDoubleByJpql(sql, temMap, TemporalType.TIMESTAMP);

    }

    public double calFeeValue(Category cat, FeeType feeType, Date fromDate, Date toDate, Institution institution) {
        String sql = "SELECT sum(bf.feeValue) "
                + " FROM BillFee bf "
                + " WHERE bf.bill.billType=:bTp "
                + " and (bf.collectedByDoctorAtBilling = false or bf.collectedByDoctorAtBilling is null)"
                + " and bf.fee.feeType=:ftp "
                + " and bf.bill.institution=:ins "
                + " and bf.bill.createdAt between :fromDate and :toDate "
                + " and bf.billItem.item.category=:cat "
                + " and ( bf.bill.paymentMethod = :pm1 "
                + " or  bf.bill.paymentMethod = :pm2"
                + " or  bf.bill.paymentMethod = :pm3"
                + " or  bf.bill.paymentMethod = :pm4)";

        HashMap temMap = new HashMap();
        temMap.put("toDate", toDate);
        temMap.put("fromDate", fromDate);
        temMap.put("ins", institution);
        temMap.put("cat", cat);
        temMap.put("bTp", BillType.OpdBill);
        temMap.put("ftp", feeType);
        temMap.put("pm1", PaymentMethod.Cash);
        temMap.put("pm2", PaymentMethod.Card);
        temMap.put("pm3", PaymentMethod.Cheque);
        temMap.put("pm4", PaymentMethod.Slip);
        return getBillFeeFacade().findDoubleByJpql(sql, temMap, TemporalType.TIMESTAMP);

    }

    public double calFeeValue(Category cat, Date fromDate, Date toDate, Institution institution) {
        String sql = "SELECT sum(bf.feeValue) "
                + " FROM BillFee bf "
                + " WHERE bf.bill.billType=:bTp "
                + " and (bf.collectedByDoctorAtBilling = false or bf.collectedByDoctorAtBilling is null)"
                + " and bf.bill.institution=:ins "
                + " and bf.bill.createdAt between :fromDate and :toDate "
                + " and bf.billItem.item.category=:cat "
                + " and ( bf.bill.paymentMethod = :pm1 "
                + " or  bf.bill.paymentMethod = :pm2"
                + " or  bf.bill.paymentMethod = :pm3"
                + " or  bf.bill.paymentMethod = :pm4)";

        HashMap temMap = new HashMap();
        temMap.put("toDate", toDate);
        temMap.put("fromDate", fromDate);
        temMap.put("ins", institution);
        temMap.put("cat", cat);
        temMap.put("bTp", BillType.OpdBill);
        temMap.put("pm1", PaymentMethod.Cash);
        temMap.put("pm2", PaymentMethod.Card);
        temMap.put("pm3", PaymentMethod.Cheque);
        temMap.put("pm4", PaymentMethod.Slip);
        return getBillFeeFacade().findDoubleByJpql(sql, temMap, TemporalType.TIMESTAMP);

    }

    public List<Object[]> fetchFeeValue(FeeType feeType, Date fromDate, Date toDate, Institution institution) {
        String sql = "SELECT bf.billItem.item.category,sum(bf.feeValue) "
                + " FROM BillFee bf "
                + " WHERE bf.bill.billType=:bTp "
                + " and (bf.collectedByDoctorAtBilling = false or bf.collectedByDoctorAtBilling is null)"
                + " and bf.fee.feeType=:ftp "
                + " and bf.bill.institution=:ins "
                + " and bf.billItem.item.department.institution=:ins "
                + " and bf.bill.createdAt between :fromDate and :toDate "
                + " and ( bf.bill.paymentMethod = :pm1 "
                + " or  bf.bill.paymentMethod = :pm2"
                + " or  bf.bill.paymentMethod = :pm3"
                + " or  bf.bill.paymentMethod = :pm4)"
                + " group by bf.billItem.item.category "
                + " order by bf.billItem.item.category.name";

        HashMap temMap = new HashMap();
        temMap.put("toDate", toDate);
        temMap.put("fromDate", fromDate);
        temMap.put("ins", institution);
        temMap.put("bTp", BillType.OpdBill);
        temMap.put("ftp", feeType);
        temMap.put("pm1", PaymentMethod.Cash);
        temMap.put("pm2", PaymentMethod.Card);
        temMap.put("pm3", PaymentMethod.Cheque);
        temMap.put("pm4", PaymentMethod.Slip);
        return getBillFeeFacade().findAggregates(sql, temMap, TemporalType.TIMESTAMP);

    }

    public List<Object[]> fetchFeeValueCredit(FeeType feeType, Date fromDate, Date toDate, Institution institution) {
        String sql = "SELECT bf.billItem.item.category,sum(bf.feeValue) "
                + " FROM BillFee bf "
                + " WHERE bf.bill.billType=:bTp "
                + " and (bf.collectedByDoctorAtBilling = false or bf.collectedByDoctorAtBilling is null)"
                + " and bf.fee.feeType=:ftp "
                + " and bf.bill.institution=:ins "
                + " and bf.billItem.item.department.institution=:ins "
                + " and bf.bill.createdAt between :fromDate and :toDate "
                + " and ( bf.bill.paymentMethod = :pm1 "
                + " or  bf.bill.paymentMethod = :pm2"
                + " or  bf.bill.paymentMethod = :pm3"
                + " or  bf.bill.paymentMethod = :pm4)"
                + " group by bf.billItem.item.category "
                + " order by bf.billItem.item.category.name";

        HashMap temMap = new HashMap();
        temMap.put("toDate", toDate);
        temMap.put("fromDate", fromDate);
        temMap.put("ins", institution);
        temMap.put("bTp", BillType.OpdBill);
        temMap.put("ftp", feeType);
        temMap.put("pm1", PaymentMethod.Cash);
        temMap.put("pm2", PaymentMethod.Card);
        temMap.put("pm3", PaymentMethod.Cheque);
        temMap.put("pm4", PaymentMethod.Slip);
        return getBillFeeFacade().findAggregates(sql, temMap, TemporalType.TIMESTAMP);

    }

    public List<Object[]> fetchFeeValue(Date fromDate, Date toDate, Institution institution) {
        String sql = "SELECT bf.billItem.item.category,sum(bf.feeValue) "
                + " FROM BillFee bf "
                + " WHERE bf.bill.billType=:bTp "
                + " and (bf.collectedByDoctorAtBilling = false or bf.collectedByDoctorAtBilling is null)"
                + " and (bf.fee.feeType=:ftp1"
                + "  or bf.fee.feeType=:ftp2) "
                + " and bf.bill.institution=:ins "
                + " and bf.billItem.item.department.institution=:ins "
                + " and bf.bill.createdAt between :fromDate and :toDate "
                + " and ( bf.bill.paymentMethod = :pm1 "
                + " or  bf.bill.paymentMethod = :pm2"
                + " or  bf.bill.paymentMethod = :pm3"
                + " or  bf.bill.paymentMethod = :pm4)"
                + " group by bf.billItem.item.category"
                + " order by bf.billItem.item.category.name";

        HashMap temMap = new HashMap();
        temMap.put("toDate", toDate);
        temMap.put("fromDate", fromDate);
        temMap.put("ins", institution);
        temMap.put("bTp", BillType.OpdBill);
        temMap.put("ftp1", FeeType.OwnInstitution);
        temMap.put("ftp2", FeeType.Staff);
        temMap.put("pm1", PaymentMethod.Cash);
        temMap.put("pm2", PaymentMethod.Card);
        temMap.put("pm3", PaymentMethod.Cheque);
        temMap.put("pm4", PaymentMethod.Slip);
        return getBillFeeFacade().findAggregates(sql, temMap, TemporalType.TIMESTAMP);

    }

    public double calBillValue(PaymentMethod paymentMethod, Date fromDate, Date toDate, Institution institution) {
        String sql = "SELECT sum(b.netTotal) FROM Bill b"
                + " WHERE b.institution=:ins "
                + " and  b.createdAt between :fromDate and :toDate"
                + " and  b.paymentMethod = :pm "
                + " and b.billType=:btp1 "
                + " and b.billType=:btp2"
                + " and b.billType=:btp3"
                + " and b.billType=:btp4"
                + " and b.billType=:btp5";

        HashMap temMap = new HashMap();
        temMap.put("toDate", toDate);
        temMap.put("fromDate", fromDate);
        temMap.put("ins", institution);
        temMap.put("pm", paymentMethod);
        temMap.put("btp1", BillType.OpdBill);
        temMap.put("btp2", BillType.PaymentBill);
        temMap.put("btp3", BillType.AgentPaymentReceiveBill);
        temMap.put("btp4", BillType.CashRecieveBill);
        temMap.put("btp5", BillType.PettyCash);
        return getBillFacade().findDoubleByJpql(sql, temMap, TemporalType.TIMESTAMP);
    }

    public long billItemCount(Bill bill, Item i, Date fromDate, Date toDate, Institution institution) {

        Map temMap = new HashMap();
        String sql;

        sql = "select count(bi) FROM BillItem bi "
                + " where bi.bill.institution=:ins "
                + " and bi.item=:itm"
                + " and (bi.bill.paymentMethod = :pm1 "
                + " or bi.bill.paymentMethod = :pm2"
                + " or bi.bill.paymentMethod = :pm3"
                + " or bi.bill.paymentMethod = :pm4) "
                + " and bi.bill.billType=:btp "
                + " and type(bi.bill)=:billClass "
                + " and bi.bill.createdAt between :fromDate and :toDate "
                + " order by bi.item.name";

        temMap.put("toDate", toDate);
        temMap.put("fromDate", fromDate);
        temMap.put("ins", institution);
        temMap.put("itm", i);
        temMap.put("pm1", PaymentMethod.Cash);
        temMap.put("pm2", PaymentMethod.Card);
        temMap.put("pm3", PaymentMethod.Cheque);
        temMap.put("pm4", PaymentMethod.Slip);
        temMap.put("billClass", bill.getClass());
        temMap.put("btp", BillType.OpdBill);

        return getBillItemFacade().countByJpql(sql, temMap, TemporalType.TIMESTAMP);

    }

    /**
     * Links an inward payment/refund bill to the admission's final bill when
     * payment is finalized.
     *
     * @return false only when the admission says payment is finalized but its
     * final bill is cancelled, retired or missing in the database, so the bill
     * was not linked; true otherwise.
     */
    public boolean updateInwardDipositList(PatientEncounter patientEncounter, Bill bill) {
        return updateInwardDipositList(patientEncounter, bill, bill == null ? 0 : bill.getNetTotal());
    }

    /**
     * Same as {@link #updateInwardDipositList(PatientEncounter, Bill)}, but the
     * final bill changes by {@code amount} (same sign as the bill's netTotal)
     * instead of the bill's whole netTotal. Used when one payment covers more
     * than one admission, so each final bill takes only its own share (#25547).
     * Since #26152 the amount is not used: the final bill's figures are
     * recounted from the bills.
     */
    public boolean updateInwardDipositList(PatientEncounter patientEncounter, Bill bill, double amount) {
        if (patientEncounter != null && bill != null) {
            if (patientEncounter.isPaymentFinalized() && patientEncounter.getFinalBill() != null
                    && patientEncounter.getFinalBill().getId() != null) {
                // Re-read the final bill: the caller's copy can predate a final
                // bill cancel, and saving it would write cancelled=false back
                // over the cancel (#25413).
                Bill finalBill = getBillFacade().findWithoutCache(patientEncounter.getFinalBill().getId());
                if (finalBill == null || finalBill.isCancelled() || finalBill.isRetired()) {
                    return false;
                }
                bill.setForwardReferenceBill(finalBill);
                // Never merge the caller's payment bill here: it is a detached copy whose
                // payments and billItems lists may predate rows saved after it was read.
                // Bill.payments is cascade ALL with orphanRemoval, so the merge would
                // schedule a DELETE of the saved Payment, and the recount's first query
                // would flush it (FK from DRAWERENTRY, rollback). Set the link on the
                // copy this transaction reads, which carries the real collections.
                Bill linkedBill = bill.getId() == null ? null : getBillFacade().findWithoutCache(bill.getId());
                if (linkedBill != null) {
                    linkedBill.setForwardReferenceBill(finalBill);
                    getBillFacade().edit(linkedBill);
                } else {
                    getBillFacade().edit(bill);
                }
                Bill linked = linkedBill != null ? linkedBill : bill;
                if (!finalBill.getBackwardReferenceBills().contains(linked)) {
                    finalBill.getBackwardReferenceBills().add(linked);
                }
                // The paid amount, balance and settled amounts are recounted from the
                // bills, not added to: the same figures whatever happened before and
                // however many times this runs (#26152). The amount is not used. A
                // company receipt for several admissions is split per admission
                // because the recount reads its items; inward payments, deposits
                // and refunds belong to one admission.
                getInwardBean().recountFinalBillPaid(finalBill);
                getBillFacade().edit(finalBill);
                patientEncounter.setFinalBill(finalBill);
            }
        }
        return true;
    }

    /**
     * Result of {@link #linkToFreshFinalBillAndRefresh}: the admission as re-read from
     * the database and whether the bill was linked to a live final bill.
     */
    public static class FinalBillLinkResult implements Serializable {

        private final PatientEncounter encounter;
        private final boolean linked;

        public FinalBillLinkResult(PatientEncounter encounter, boolean linked) {
            this.encounter = encounter;
            this.linked = linked;
        }

        /**
         * The re-read admission, or the caller's own copy when it could not
         * be re-read (unsaved admission).
         */
        public PatientEncounter getEncounter() {
            return encounter;
        }

        /**
         * False only when the admission's final bill is cancelled, retired or
         * missing, so the bill was not linked to it.
         */
        public boolean isLinked() {
            return linked;
        }
    }

    /**
     * The one place that updates an admission's final bill after an inward
     * payment, deposit, refund or credit company payment (or the cancel of
     * one) is saved (#25413, #25521).
     *
     * The admission a page holds was loaded when the page opened, so it can
     * predate a final bill settle or cancel by another user or tab; saving it
     * writes the old final bill state back over the cancel. This re-reads the
     * admission by id bypassing the cache, under the same per-admission lock
     * that final bill settle and cancel hold, then links the bill to the final
     * bill (see {@link #updateInwardDipositList}) and refreshes the paid
     * amount and credit detail. Callers must use the returned admission for
     * the rest of their work instead of their own copy.
     */
    public FinalBillLinkResult linkToFreshFinalBillAndRefresh(PatientEncounter patientEncounter, Bill bill) {
        return linkToFreshFinalBill(patientEncounter, bill, true);
    }

    /**
     * Same as {@link #linkToFreshFinalBillAndRefresh} but only links the bill
     * to the final bill; for paths that never recompute the paid amount or
     * credit detail (credit company payments).
     */
    public FinalBillLinkResult linkToFreshFinalBill(PatientEncounter patientEncounter, Bill bill) {
        return linkToFreshFinalBill(patientEncounter, bill, false);
    }

    /**
     * Links a payment (or its cancellation) to the final bill of every admission
     * in its items, once per admission. A payment for one admission links with
     * the bill's netTotal, as before. A payment for several admissions gives
     * each final bill only the total of that admission's items, with the sign
     * of the bill's netTotal (#25547).
     *
     * @return false when any admission's final bill was cancelled, so the bill
     * was not added to it.
     */
    public boolean linkToFreshFinalBillsPerAdmission(Bill bill, List<BillItem> items) {
        if (bill == null || items == null) {
            return true;
        }
        Map<Long, PatientEncounter> encounters = new LinkedHashMap<>();
        Map<Long, Double> shares = new HashMap<>();
        for (BillItem item : items) {
            PatientEncounter encounter = item == null ? null : item.getPatientEncounter();
            if (encounter == null || encounter.getId() == null) {
                continue;
            }
            encounters.putIfAbsent(encounter.getId(), encounter);
            shares.merge(encounter.getId(), Math.abs(item.getNetValue()), Double::sum);
        }
        boolean allLinked = true;
        if (encounters.size() == 1) {
            PatientEncounter only = encounters.values().iterator().next();
            return linkToFreshFinalBill(only, bill).isLinked();
        }
        double sign = bill.getNetTotal() < 0 ? -1 : 1;
        for (Map.Entry<Long, PatientEncounter> e : encounters.entrySet()) {
            double share = sign * shares.get(e.getKey());
            if (!linkToFreshFinalBill(e.getValue(), bill, false, share).isLinked()) {
                allLinked = false;
            }
        }
        return allLinked;
    }

    /**
     * Updates the final bill after one saved Post Final Bill Payment row, or
     * its cancellation or refund row (negative netTotal) (#26125). Same
     * recount as {@link #updateInwardDipositList(PatientEncounter, Bill, double)}
     * (#26152), but the row is NOT linked as a backward reference bill: those
     * rows print as the "paid by" lines of the final bill, and the settle and
     * confirm paths rebuild them from inward payments only. An approved final
     * bill is frozen (#23848): a row created after its approval time changes
     * nothing, and the recount itself leaves such rows out, the same rule as
     * {@link InwardBeanController#getPostFinalPaymentTotalIncludedIn}. Same
     * per-admission lock as the other final bill updates.
     */
    public void addPostFinalPaymentToFinalBill(PatientEncounter patientEncounter, Bill postFinalRow) {
        if (patientEncounter == null || patientEncounter.getId() == null || postFinalRow == null) {
            return;
        }
        finalBillLockBean.withFinalBillVersionLock(patientEncounter, () -> {
            PatientEncounter fresh = finalBillPatientEncounterFacade.findWithoutCache(patientEncounter.getId());
            if (fresh == null || !fresh.isPaymentFinalized() || fresh.getFinalBill() == null
                    || fresh.getFinalBill().getId() == null) {
                return null;
            }
            Bill finalBill = getBillFacade().findWithoutCache(fresh.getFinalBill().getId());
            if (finalBill == null || finalBill.isCancelled() || finalBill.isRetired()) {
                return null;
            }
            if (finalBill.getApproveAt() != null
                    && (postFinalRow.getCreatedAt() == null
                    || postFinalRow.getCreatedAt().after(finalBill.getApproveAt()))) {
                return null;
            }
            getInwardBean().recountFinalBillPaid(finalBill);
            getBillFacade().edit(finalBill);
            // The payment lowers what the credit companies still owe (#26159).
            getInwardBean().recountCreditCompanyShares(finalBill);
            return null;
        });
    }

    /**
     * True when {@code bill} is the amount committed to a credit company when
     * an inpatient final bill was settled, and it points at that final bill (#26159).
     */
    public boolean isInwardFinalBillCompanyCommitment(Bill bill) {
        return bill != null
                && bill.getBillTypeAtomic() == BillTypeAtomic.INWARD_FINAL_BILL_PAYMENT_BY_CREDIT_COMPANY
                && bill.getPatientEncounter() != null && bill.getPatientEncounter().getId() != null
                && bill.getReferenceBill() != null && bill.getReferenceBill().getId() != null;
    }

    /**
     * Runs a company receipt or cancel update of a commitment bill under the
     * per-admission final bill lock when it is an inpatient commitment, so the
     * read-modify-write cannot interleave with a final bill recount; any other
     * bill runs the action directly (#26159).
     */
    public void runUnderFinalBillLockOfCommitment(Bill commitment, Runnable action) {
        if (isInwardFinalBillCompanyCommitment(commitment)) {
            finalBillLockBean.withFinalBillVersionLock(commitment.getPatientEncounter(), action);
        } else {
            action.run();
        }
    }

    /**
     * After a credit company receipt or its cancel has been saved on a
     * commitment bill, recounts the final bill's paid figures and the company
     * shares, whose floor is what each company has paid (#26159). Reloads the
     * final bill inside the per-admission lock. Runs after the receipt save has
     * committed; a failure is logged and never undoes the receipt, and the next
     * payment, receipt or admin reset recounts again. Does nothing for a bill
     * that is not an inpatient commitment.
     */
    public void recountFinalBillAfterCompanyReceipt(Bill commitmentOrFinalBill) {
        if (commitmentOrFinalBill == null) {
            return;
        }
        try {
            if (!isInwardFinalBillCompanyCommitment(commitmentOrFinalBill)) {
                return;
            }
            // The receipt may sit on a commitment of an older version; the admission's
            // confirmed final bill is the one that carries the paid figures (#26163).
            Long encounterId = commitmentOrFinalBill.getPatientEncounter().getId();
            finalBillLockBean.withFinalBillVersionLock(commitmentOrFinalBill.getPatientEncounter(), () -> {
                PatientEncounter freshPe = finalBillPatientEncounterFacade.findWithoutCache(encounterId);
                if (freshPe == null || freshPe.getFinalBill() == null || freshPe.getFinalBill().getId() == null) {
                    return null;
                }
                Bill fresh = getBillFacade().findWithoutCache(freshPe.getFinalBill().getId());
                if (fresh == null || fresh.isRetired() || fresh.isCancelled()) {
                    return null;
                }
                getInwardBean().recountFinalBillPaid(fresh);
                getInwardBean().recountCreditCompanyShares(fresh);
                getBillFacade().edit(fresh);
                return null;
            });
        } catch (RuntimeException e) {
            java.util.logging.Logger.getLogger(BillBeanController.class.getName())
                    .log(java.util.logging.Level.WARNING, "Recount after a credit company receipt failed", e);
        }
    }

    private FinalBillLinkResult linkToFreshFinalBill(PatientEncounter patientEncounter, Bill bill, boolean refresh) {
        return linkToFreshFinalBill(patientEncounter, bill, refresh, bill == null ? 0 : bill.getNetTotal());
    }

    private FinalBillLinkResult linkToFreshFinalBill(PatientEncounter patientEncounter, Bill bill, boolean refresh, double amount) {
        if (patientEncounter == null || patientEncounter.getId() == null || bill == null) {
            return new FinalBillLinkResult(patientEncounter, true);
        }
        return finalBillLockBean.withFinalBillVersionLock(patientEncounter, () -> {
            PatientEncounter fresh = finalBillPatientEncounterFacade.findWithoutCache(patientEncounter.getId());
            if (fresh == null) {
                fresh = patientEncounter;
            }
            boolean ok = updateInwardDipositList(fresh, bill, amount);
            if (refresh && ok && fresh.isPaymentFinalized() && fresh.getFinalBill() != null) {
                // updateInwardDipositList has just recounted the final bill (#26152).
                if (fresh.getPaymentMethod() == PaymentMethod.Credit) {
                    getInwardBean().updateCreditDetail(fresh, fresh.getFinalBill().getNetTotal());
                }
            }
            return new FinalBillLinkResult(fresh, ok);
        });
    }

    @EJB
    private com.divudi.ejb.FinalBillLockBean finalBillLockBean;
    @EJB
    private com.divudi.core.facade.PatientEncounterFacade finalBillPatientEncounterFacade;

    public Bill fetchByForwardBill(Bill forwardBill, SurgeryBillType surgeryBillType) {
        String sql = "Select bf from Bill bf "
                + " where bf.cancelled=false "
                + " and bf.retired=false"
                + " and bf.surgeryBillType=:srgBtp "
                + " and bf.forwardReferenceBill=:bill ";
        HashMap hm = new HashMap();
        hm.put("bill", forwardBill);
        hm.put("srgBtp", surgeryBillType);
        Bill bill = getBillFacade().findFirstByJpql(sql, hm);

        return bill;
    }

    /**
     * Counts the still-running ({@code toTime IS NULL}) timed services billed
     * on a surgery's TimedService bill.
     * <p>
     * Joined through {@code EncounterComponent} rather than
     * {@code PatientItem.billItem} - the surgery Add flow
     * ({@code InwardTimedItemController.saveTimeServiceBill()}) links a timed
     * service's BillItem onto its {@code EncounterComponent}, never onto the
     * {@code PatientItem} itself, so {@code PatientItem.billItem} is always
     * null here.
     * <p>
     * Filters on {@code patientItem.retired} in addition to {@code ec.retired}
     * - {@code SurgeryBillController.removeTimeService(PatientItem)} only
     * retires the {@code PatientItem}, not its {@code EncounterComponent}, so a
     * removed-but-never-stopped service would otherwise still count as running.
     */
    public long countRunningTimedServices(Bill timedServiceBill) {
        if (timedServiceBill == null || timedServiceBill.getId() == null) {
            return 0;
        }
        String jpql = "SELECT COUNT(ec) FROM EncounterComponent ec"
                + " WHERE ec.retired = false"
                + " AND ec.billItem.bill = :bill"
                + " AND ec.billFee.patientItem.retired = false"
                + " AND ec.billFee.patientItem.toTime IS NULL";
        HashMap<String, Object> hm = new HashMap<>();
        hm.put("bill", timedServiceBill);
        return getEncounterComponentFacade().findLongByJpql(jpql, hm);
    }

    public Bill fetchBill(String billId) {
        // Assuming that the String billId needs to be converted to Long
        // This conversion may need additional validation or error handling if the String is not a valid Long
        Long longBillId;
        try {
            longBillId = Long.parseLong(billId);
        } catch (NumberFormatException e) {
            // Handle the case where billId is not a valid Long
            //System.err.println("Invalid bill ID format.");
            return null;
        }
        return fetchBill(longBillId);
    }

    public Bill fetchBillWithItemsAndFees(Long billId) {
        //System.out.println("fetchBillWithItemsAndFees called with billId: " + billId);
        if (billId == null) {
            //System.out.println("billId is null, returning null.");
            return null;
        }
        Bill fb = fetchBill(billId);
        //ystem.out.println("Fetched bill: " + fb);
        if (fb == null) {
            //System.out.println("Fetched bill is null, returning null.");
            return null;
        }
        List<BillItem> billItems = fillBillItems(fb);
        //System.out.println("Fetched bill items: " + billItems);
        if (billItems == null) {
            //System.out.println("Bill items are null, returning fetched bill without items.");
            return fb;
        }
        for (BillItem fbi : billItems) {
            //System.out.println("Processing bill item: " + fbi);
            List<BillFee> fbfs = findSavedBillFeefromBillItem(fbi);
            //System.out.println("Fetched bill fees for item: " + fbfs);
            if (fbfs != null) {
                fbi.setBillFees(fbfs);
                fb.getBillFees().addAll(fbfs);
                //System.out.println("Added bill fees to bill item and bill: " + fbfs);
            }
        }
        //System.out.println("Returning final bill: " + fb);
        return fb;
    }

    public Bill fetchBill(Long billId) {
        String sql = "SELECT b FROM Bill b WHERE b.id = :billId";
        HashMap<String, Object> hm = new HashMap<>();
        hm.put("billId", billId);
        Bill bill = getBillFacade().findFirstByJpql(sql, hm);
        return bill;
    }

    public Bill fetchBillBypassingCache(Long billId) {
        Bill bill = getBillFacade().findWithoutCache(billId);
        return bill;
    }

    /**
     * Same as {@link #fetchBillWithItemsAndFees(Long)} but bypasses the JPA L2
     * cache for both the bill and its items. Use this to reload a bill just
     * settled through a native-SQL settle path (e.g.
     * InpatientDirectIssueNativeSqlService) — a cache-aware JPQL read can keep
     * returning an already-cached Bill instance whose scalar totals and
     * already-resolved lazy billItems collection were built before the native
     * INSERTs/UPDATEs existed, even after the shared cache has been evicted
     * (issue #24030).
     */
    public Bill fetchBillWithItemsAndFeesBypassingCache(Long billId) {
        if (billId == null) {
            return null;
        }
        Bill fb = fetchBillBypassingCache(billId);
        if (fb == null) {
            return null;
        }
        List<BillItem> billItems = fillBillItemsBypassingCache(fb);
        if (billItems == null) {
            return fb;
        }
        fb.setBillItems(billItems);
        for (BillItem fbi : billItems) {
            List<BillFee> fbfs = findSavedBillFeefromBillItem(fbi);
            if (fbfs != null) {
                fbi.setBillFees(fbfs);
                fb.getBillFees().addAll(fbfs);
            }
        }
        return fb;
    }

    public double getTotalByBillFee(BillItem billItem) {
        String sql = "Select sum(bf.feeValue) from BillFee bf where "
                + " bf.retired=false and bf.billItem=:bItm";
        HashMap hm = new HashMap();
        hm.put("bItm", billItem);
        return getBillFeeFacade().findDoubleByJpql(sql, hm);
    }

    public List<EncounterComponent> getEncounterComponents(Bill bi) {
        String sql = "Select enc from EncounterComponent enc "
                + " where enc.billItem.bill=:bill";
        HashMap hm = new HashMap();
        hm.put("bill", bi);

        return getEncounterComponentFacade().findByJpql(sql, hm);

    }

    public List<EncounterComponent> getEncounterComponentsWithRetired(Bill bi) {
        String sql = "Select enc from EncounterComponent enc "
                + " where enc.billItem.bill=:bill"
                + " and enc.retired=false ";
        HashMap hm = new HashMap();
        hm.put("bill", bi);

        return getEncounterComponentFacade().findByJpql(sql, hm);

    }

    public BillItem fetchFirstBillItem(Bill b) {
        String sql = "Select b From BillItem b where "
                + " b.retired=false "
                + " and b.bill=:bill";
        HashMap hm = new HashMap();
        hm.put("bill", b);

        return getBillItemFacade().findFirstByJpql(sql, hm);
    }

    public double getTotalByBillItem(Bill bill) {
        String sql = "Select sum(bf.netValue) from BillItem bf where "
                + " bf.retired=false and bf.bill=:bill";
        HashMap hm = new HashMap();
        hm.put("bill", bill);
        return getBillItemFacade().findDoubleByJpql(sql, hm);
    }

    public void setBillFees(BillFee bf, boolean foreign, PaymentMethod paymentMethod, PaymentScheme paymentScheme, Institution institution, PriceMatrix priceMatrix) {

        boolean discountAllowed = false;

        if (bf == null) {
            return;
        }

        if (bf.getBillItem() != null && bf.getBillItem().getItem() != null) {
            discountAllowed = bf.getBillItem().getItem().isDiscountAllowed();
        } else {
        }

        double discount = 0;

        if (priceMatrix != null) {
            discount = priceMatrix.getDiscountPercent();
        } else {
        }

        if (!discountAllowed) {
            bf.setFeeValueBoolean(foreign);
        } else if (discountAllowed
                && institution != null
                && institution.getLabBillDiscount() > 0.0) {
            bf.setFeeValueForCreditCompany(foreign, institution.getLabBillDiscount());
        } else {
            bf.setFeeValueForeignAndDiscount(foreign, discount);
            bf.setPriceMatrix(priceMatrix);
        }

    }

    public void setBillFees(BillFee bf, boolean foreign, PaymentMethod paymentMethod, Item item, PriceMatrix priceMatrix) {

        boolean discountAllowed = item.isDiscountAllowed();

        if (discountAllowed == false) {
            bf.setFeeValueBoolean(foreign);
        } else if (priceMatrix != null) {
            bf.setFeeValueForeignAndDiscount(foreign, priceMatrix.getDiscountPercent());
            bf.setPriceMatrix(priceMatrix);
        } else {
            bf.setFeeValueForeignAndDiscount(foreign, 0);
        }
    }

    public List<ItemFee> getItemFee(BillItem billItem) {

        String sql;
        sql = "Select f from ItemFee f"
                + " where f.retired=false "
                + " and f.item=:itm";
        HashMap hm = new HashMap();
        hm.put("itm", billItem.getItem());
        return getItemFeeFacade().findByJpql(sql, hm);
    }

    public ItemFee getItemFee(BillItem billItem, FeeType feeType) {

        String sql;
        sql = "Select f from ItemFee f"
                + " where f.retired=false "
                + " and f.item=:itm"
                + " and f.feeType=:ftp";
        HashMap hm = new HashMap();
        hm.put("itm", billItem.getItem());
        hm.put("ftp", feeType);
        return getItemFeeFacade().findFirstByJpql(sql, hm);
    }

//    public Fee getFee(FeeType feeType) {
//        HashMap hm = new HashMap();
//        String sql = "Select f from Fee f where f.retired=false and f.FeeType=:nm";
//        hm.put("nm", FeeType.Matrix);
//        return getFeeFacade().findFirstByJpql(sql, hm, TemporalType.TIMESTAMP);
//    }
    public BillFee createBillFee(BillItem billItem, Fee i, PatientEncounter patientEncounter) {
        BillFee f;
        f = new BillFee();
        f.setFee(i);
        double unitRate = patientEncounter.isForiegner() ? i.getFfee() : i.getFee();
        double qty = (billItem.getQty() != null && billItem.getQty() > 0) ? billItem.getQty() : 1.0;
        f.setFeeUnitGrossValue(unitRate);
        f.setFeeUnitValue(unitRate);
        f.setFeeGrossValue(unitRate * qty);
        f.setFeeValue(unitRate * qty);
        f.setDepartment(billItem.getItem().getDepartment());
        f.setBillItem(billItem);

        f.setCreatedAt(new Date());

        Bill parentBill = billItem.getBill();
        Department billDepartment = parentBill != null ? parentBill.getDepartment() : null;
        if (billItem.getItem().getDepartment() != null) {
            f.setDepartment(billItem.getItem().getDepartment());
        } else if (billDepartment != null) {
            f.setDepartment(billDepartment);
        } else if (sessionController != null) {
            f.setDepartment(sessionController.getDepartment());
        }
        f.setInstitution(resolveBillFeeInstitution(billItem.getItem(), parentBill));
        if (i.getStaff() != null) {
            f.setStaff(i.getStaff());
        } else {
            f.setStaff(null);
        }
        f.setSpeciality(i.getSpeciality());

        return f;

    }

    /**
     * Institution for a new BillFee. Order: item institution, bill department's
     * institution, bill institution, logged department's institution. Never
     * throws; returns null when none is known.
     */
    Institution resolveBillFeeInstitution(Item item, Bill bill) {
        if (item != null && item.getInstitution() != null) {
            return item.getInstitution();
        }
        if (bill != null) {
            if (bill.getDepartment() != null && bill.getDepartment().getInstitution() != null) {
                return bill.getDepartment().getInstitution();
            }
            if (bill.getInstitution() != null) {
                return bill.getInstitution();
            }
        }
        if (sessionController != null && sessionController.getDepartment() != null) {
            return sessionController.getDepartment().getInstitution();
        }
        return null;
    }

    public void saveEncounterComponents(List<Bill> bills, Bill batchBill, WebUser user) {
        for (BillFee bf : getBillFeeFromBills(bills)) {
            saveEncounterComponent(bf, batchBill, user);
        }

    }

    public void saveEncounterComponents(Bill bill, Bill batchBill, WebUser user) {
        for (BillFee bf : getBillFee(bill)) {
            saveEncounterComponent(bf, batchBill, user);
        }

    }

    public void setSurgeryData(Bill bill, Bill batchBill, SurgeryBillType surgeryBillType) {
        if (batchBill == null) {
            return;
        }

        bill.setForwardReferenceBill(batchBill);
        bill.setSurgeryBillType(surgeryBillType);

    }

    public void saveEncounterComponent(BillFee bf, Bill batchBill, WebUser user) {
        EncounterComponent ec = new EncounterComponent();
        ec.setPatientEncounter(batchBill.getPatientEncounter());
        ec.setChildEncounter(batchBill.getProcedure());
        ec.setBillFee(bf);
        ec.setBillItem(bf.getBillItem());
        ec.setCreatedAt(Calendar.getInstance().getTime());
        ec.setCreater(user);
        ec.setPatientEncounter(batchBill.getProcedure());
        if (ec.getBillFee() != null) {
            ec.setStaff(ec.getBillFee().getStaff());
        }

        if (ec.getId() == null) {
            getEncounterComponentFacade().create(ec);
        }

    }

    public void updateBatchBill(Bill b) {

        if (b == null) {
            return;
        }

        double value = getTotalByBill(b);
        b.setTotal(value);

        getBillFacade().edit(b);
    }

    /**
     * Updates the batch bill total counting only non-cancelled child bills.
     * Use this when cancellation of a child bill should reduce the parent total
     * (e.g. surgery professional fee cancellation).
     * Do NOT use this as a drop-in replacement for updateBatchBill() — other
     * billing flows (inward service, pharmacy, timed items) may rely on
     * cancelled bills still contributing to the batch total for reconciliation.
     */
    public void updateBatchBillExcludingCancelled(Bill b) {

        if (b == null) {
            return;
        }

        double value = getTotalByBillExcludingCancelled(b);
        b.setTotal(value);

        getBillFacade().edit(b);
    }

    /**
     * LIVE children of a surgery header: linked, not cancelled, and not the
     * cancellation bill of another bill. A cancelled original and its
     * cancellation bill are both left out, wherever the original now points
     * (some pharmacy cancels move the original off the header and keep only the
     * cancellation bill linked). A return or refund bill that is not a
     * cancellation stays in, once, with its negative amount.
     */
    static final String SURGERY_HEADER_CHILD_TOTAL_JPQL = "Select sum(bf.netTotal) from Bill bf where "
            + " bf.retired=false and bf.forwardReferenceBill=:bill "
            + " and bf.cancelled=false "
            + " and not exists (select o.id from Bill o where o.cancelledBill=bf)";

    /**
     * Refund bills (negative netTotal) of the surgery header's live children that
     * are not linked to the header themselves. Linked refunds are already in
     * the child sum, so they are skipped here to avoid counting them twice.
     */
    static final String SURGERY_HEADER_REFUND_TOTAL_JPQL = "Select sum(r.netTotal) from RefundBill r where "
            + " r.retired=false and r.forwardReferenceBill is null "
            + " and r.billedBill.retired=false and r.billedBill.cancelled=false "
            + " and r.billedBill.forwardReferenceBill=:bill";

    /**
     * Updates the total of a SURGERY header bill so that cancelled children and
     * refunds are netted out. Every flow that recomputes a surgery header must
     * call this method, or the total flips back to the old sum. For any other
     * header type it does the same as {@link #updateBatchBill(Bill)}, which is
     * left unchanged because other flows rely on its sum.
     *
     * <p>{@link #updateBatchBillExcludingCancelled(Bill)} is not reused: it
     * drops a cancelled pharmacy child while keeping that child's linked
     * negative cancellation bill (a double subtraction), and it ignores refunds.</p>
     *
     * <p>The sums use {@code findSingleResultByJpql}, which throws on a query
     * error, so a bad query cannot set the header to 0.</p>
     */
    public void updateSurgeryServiceBatchBill(Bill header) {
        if (header == null) {
            return;
        }
        if (header.getBillType() != BillType.SurgeryBill) {
            updateBatchBill(header);
            return;
        }
        HashMap<String, Object> hm = new HashMap<>();
        hm.put("bill", header);
        Double children = getBillFacade().findSingleResultByJpql(SURGERY_HEADER_CHILD_TOTAL_JPQL, hm);
        Double refunds = getBillFacade().findSingleResultByJpql(SURGERY_HEADER_REFUND_TOTAL_JPQL, hm);
        header.setTotal((children == null ? 0.0 : children) + (refunds == null ? 0.0 : refunds));
        getBillFacade().edit(header);
    }

    /**
     * Same as {@link #updateSurgeryServiceBatchBill(Bill)} (including the
     * fallback to {@link #updateBatchBill(Bill)} for a non-surgery header), for
     * a flow whose own save is already committed. A header query error is logged,
     * not thrown, so it cannot skip the success message or audit of the save.
     */
    public void updateSurgeryServiceBatchBillAfterSave(Bill header) {
        try {
            updateSurgeryServiceBatchBill(header);
        } catch (RuntimeException e) {
            java.util.logging.Logger.getLogger(BillBeanController.class.getName())
                    .log(java.util.logging.Level.SEVERE, "Surgery header total update failed", e);
        }
    }

    /**
     * Recomputes the header after a cancel or return of one of its children,
     * only when the header is a surgery bill. Capture the header BEFORE the
     * cancel runs: some cancels move the original bill off the header.
     * A failure here is logged and never thrown: the cancel or return is
     * already saved, and the caller must not report it as failed.
     */
    public void refreshSurgeryHeaderAfterChildChange(Bill header) {
        try {
            if (header != null && header.getBillType() == BillType.SurgeryBill) {
                updateSurgeryServiceBatchBill(header);
            }
        } catch (RuntimeException e) {
            java.util.logging.Logger.getLogger(BillBeanController.class.getName())
                    .log(java.util.logging.Level.SEVERE, "Surgery header total refresh failed", e);
        }
    }

    // WARNING: this sum intentionally includes cancelled child bills.
    // Some billing flows depend on that behaviour for reconciliation purposes.
    // If you need to exclude cancelled bills, use getTotalByBillExcludingCancelled().
    private double getTotalByBill(Bill b) {
        String sql = "Select sum(bf.netTotal) from Bill bf where "
                + " bf.retired=false and bf.forwardReferenceBill=:bill";
        HashMap hm = new HashMap();
        hm.put("bill", b);
        return getBillFacade().findDoubleByJpql(sql, hm);
    }

    private double getTotalByBillExcludingCancelled(Bill b) {
        String sql = "Select sum(bf.netTotal) from Bill bf where "
                + " bf.retired=false and bf.cancelled=false and bf.forwardReferenceBill=:bill";
        HashMap hm = new HashMap();
        hm.put("bill", b);
        return getBillFacade().findDoubleByJpql(sql, hm);
    }

    public Double[] fetchBillItemValues(Bill b) {
        String sql = "Select sum(bf.grossValue),sum(bf.discount),sum(bf.netValue),sum(bf.vat) "
                + " from BillItem bf where "
                + " bf.retired=false "
                + " and bf.bill=:bill ";
        HashMap hm = new HashMap();
        BillFee bf;
        hm.put("bill", b);
        Object[] obj = getBillFacade().findAggregateModified(sql, hm, TemporalType.TIMESTAMP);

        if (obj == null) {
            Double[] dbl = new Double[4];
            dbl[0] = 0.0;
            dbl[1] = 0.0;
            dbl[2] = 0.0;
            dbl[3] = 0.0;
            return dbl;
        }

        Double[] dbl = Arrays.copyOf(obj, obj.length, Double[].class);

        return dbl;
    }

    public List<Bill> validBillsOfBatchBill(Bill batchBill) {
        String j = "Select b "
                + " from Bill b "
                + " where b.backwardReferenceBill=:bb "
                + " and b.cancelled=false";
        Map m = new HashMap();
        m.put("bb", batchBill);
        List<Bill> tbs = billFacade.findByJpql(j, m);
        return tbs;
    }

    @Deprecated //Use Bill Service
    public List<Bill> fetchIndividualBillsOfBatchBill(Bill batchBill) {
        return billService.fetchIndividualBillsOfBatchBill(batchBill);
    }

    public List<Bill> fetchRefundBillsOfBilledBill(Bill billedBill) {
        String j = "Select b "
                + " from Bill b "
                + " where b.billedBill=:bb ";
        Map m = new HashMap();
        m.put("bb", billedBill);
        List<Bill> tbs = billFacade.findByJpql(j, m);
        return tbs;
    }

    public List<Bill> findValidBillsForSampleCollection(Long bill) {
        Bill b = billFacade.find(bill);

        if (b == null) {
            return null;
        }
        return findValidBillsForSampleCollection(b);
    }

    public List<Bill> findValidBillsForSampleCollection(Bill b) {

        if (b == null) {
            return null;
        }
        List<Bill> bs = new ArrayList<>();
        if (b.getBillTypeAtomic() != null) {
            if (b.getBillTypeAtomic() == BillTypeAtomic.OPD_BATCH_BILL_WITH_PAYMENT
                    || b.getBillTypeAtomic() == BillTypeAtomic.OPD_BATCH_BILL_TO_COLLECT_PAYMENT_AT_CASHIER) {
                bs.addAll(validBillsOfBatchBill(b));
                return bs;
            } else {
                bs.add(b);
                return bs;
            }
        }
        if (b.getBillType() == BillType.OpdBathcBill) {
            bs.addAll(validBillsOfBatchBill(b));
            return bs;
        } else {
            bs.add(b);
            return bs;
        }
    }

    public Double[] fetchBillFeeValues(Bill b) {
        String sql = "Select sum(bf.feeGrossValue),sum(bf.feeDiscount),sum(bf.feeValue),sum(bf.feeVat) "
                + " from BillFee bf where "
                + " bf.retired=false "
                + " and (bf.collectedByDoctorAtBilling = false or bf.collectedByDoctorAtBilling is null) "
                + " and bf.bill=:bill ";
        HashMap hm = new HashMap();
        hm.put("bill", b);
        Object[] obj = getBillFacade().findAggregateModified(sql, hm, TemporalType.TIMESTAMP);

        if (obj == null) {
            Double[] dbl = new Double[4];
            dbl[0] = 0.0;
            dbl[1] = 0.0;
            dbl[2] = 0.0;
            dbl[3] = 0.0;
            return dbl;
        }

        Double[] dbl = Arrays.copyOf(obj, Math.max(4, obj.length), Double[].class);

        for (int i = 0; i < 4; i++) {
            if (dbl[i] == null) {
                dbl[i] = 0.0;
            }
        }

        return dbl;
    }

    public void setPaymentMethodData(Bill b, PaymentMethod paymentMethod, PaymentMethodData paymentMethodData) {

        if (paymentMethod.equals(PaymentMethod.Cheque)) {
            b.setBank(paymentMethodData.getCheque().getInstitution());
            b.setChequeRefNo(paymentMethodData.getCheque().getNo());
            b.setChequeDate(paymentMethodData.getCheque().getDate());
            b.setComments(paymentMethodData.getCheque().getComment());
        }

        if (paymentMethod.equals(PaymentMethod.Slip)) {
            b.setBank(paymentMethodData.getSlip().getInstitution());
            b.setChequeDate(paymentMethodData.getSlip().getDate());
            b.setComments(paymentMethodData.getSlip().getComment());
        }

        if (paymentMethod.equals(PaymentMethod.Card)) {
            b.setCreditCardRefNo(paymentMethodData.getCreditCard().getNo());
            b.setBank(paymentMethodData.getCreditCard().getInstitution());
            b.setComments(paymentMethodData.getCreditCard().getComment());
        }

        if (paymentMethod.equals(PaymentMethod.OnlineSettlement)) {
            b.setCreditCardRefNo(paymentMethodData.getCreditCard().getNo());
            b.setBank(paymentMethodData.getCreditCard().getInstitution());
        }

        if (paymentMethod.getPaymentType() == PaymentType.CREDIT) {
            b.setCreditBill(true);
        }

        if (paymentMethod.equals(PaymentMethod.ewallet)) {
            b.setCreditCardRefNo(paymentMethodData.getEwallet().getNo());
            b.setBank(paymentMethodData.getEwallet().getInstitution());
            b.setComments(paymentMethodData.getEwallet().getComment());
        }
    }

    public List<Payment> createPaymentsForNonCreditIns(
            Bill b,
            PaymentMethod paymentMethod,
            PaymentMethodData paymentMethodData) {

        List<Payment> ps = new ArrayList<>();

        if (paymentMethod == PaymentMethod.MultiplePaymentMethods) {
            for (ComponentDetail cd : paymentMethodData.getPaymentMethodMultiple().getMultiplePaymentMethodComponentDetails()) {
                Payment p = new Payment();
                p.setBill(b);
                p.setInstitution(b.getInstitution());
                p.setDepartment(b.getDepartment());
                p.setCreatedAt(new Date());
                p.setCreater(sessionController.getLoggedUser());
                p.setPaymentMethod(cd.getPaymentMethod());
                switch (cd.getPaymentMethod()) {
                    case Card:
                        p.setBank(cd.getPaymentMethodData().getCreditCard().getInstitution());
                        p.setCreditCardRefNo(cd.getPaymentMethodData().getCreditCard().getNo());
                        p.setPaidValue(cd.getPaymentMethodData().getCreditCard().getTotalValue());
                        break;
                    case Cheque:
                        p.setChequeDate(cd.getPaymentMethodData().getCheque().getDate());
                        p.setChequeRefNo(cd.getPaymentMethodData().getCheque().getNo());
                        p.setPaidValue(cd.getPaymentMethodData().getCheque().getTotalValue());
                        b.setBank(paymentMethodData.getCheque().getInstitution());
                        b.setChequeDate(paymentMethodData.getCheque().getDate());
                        b.setComments(paymentMethodData.getCheque().getComment());
                        p.setPaidValue(cd.getPaymentMethodData().getCheque().getTotalValue());
                        break;
                    case Cash:
                        p.setPaidValue(cd.getPaymentMethodData().getCash().getTotalValue());
                        break;
                    case OnlineSettlement:
                        b.setCreditCardRefNo(paymentMethodData.getCreditCard().getNo());
                        b.setBank(paymentMethodData.getCreditCard().getInstitution());
                        p.setPaidValue(cd.getPaymentMethodData().getCreditCard().getTotalValue());
                        break;
                    case Slip:
                        b.setBank(paymentMethodData.getSlip().getInstitution());
                        b.setChequeDate(paymentMethodData.getSlip().getDate());
                        b.setComments(paymentMethodData.getSlip().getComment());
                        p.setPaidValue(cd.getPaymentMethodData().getSlip().getTotalValue());
                        break;
                    case IOU:
                        p.setReferenceNo(cd.getReferenceNo());
                        p.setPaidValue(cd.getTotalValue());
                        break;
                    case ewallet:
                    case Agent:
                    case Credit:
                    case PatientDeposit:
                    case OnCall:
                    case Staff:
                    case YouOweMe:
                    case MultiplePaymentMethods:

                }
                paymentFacade.create(p);
                ps.add(p);
            }
        } else {
            Payment p = new Payment();
            p.setBill(b);
            p.setInstitution(b.getInstitution());
            p.setDepartment(b.getDepartment());
            p.setCreatedAt(new Date());
            p.setCreater(sessionController.getLoggedUser());
            p.setCurrentHolder(sessionController.getLoggedUser());
            p.setPaymentMethod(paymentMethod);
            p.setPaidValue(b.getNetTotal());

            switch (paymentMethod) {
                case Card:
                    p.setBank(paymentMethodData.getCreditCard().getInstitution());
                    p.setCreditCardRefNo(paymentMethodData.getCreditCard().getNo());
                    b.setCreditCardRefNo(paymentMethodData.getCreditCard().getNo());
                    b.setComments(paymentMethodData.getCreditCard().getComment());
                    break;
                case Cheque:
                    p.setChequeDate(paymentMethodData.getCheque().getDate());
                    p.setChequeRefNo(paymentMethodData.getCheque().getNo());
                    b.setBank(paymentMethodData.getCheque().getInstitution());
                    b.setChequeDate(paymentMethodData.getCheque().getDate());
                    b.setComments(paymentMethodData.getCheque().getComment());
                    break;
                case OnlineSettlement:
                    b.setCreditCardRefNo(paymentMethodData.getCreditCard().getNo());
                    b.setBank(paymentMethodData.getCreditCard().getInstitution());
                    break;
                case Slip:
                    b.setBank(paymentMethodData.getSlip().getInstitution());
                    b.setChequeDate(paymentMethodData.getSlip().getDate());
                    b.setComments(paymentMethodData.getSlip().getComment());
                    break;
                case IOU:
                    p.setReferenceNo(paymentMethodData.getIou().getReferenceNo());
                    break;
                case Cash:
                    break;
                case ewallet:

                case Agent:
                case Credit:
                case PatientDeposit:

                case OnCall:

                case Staff:
                case YouOweMe:
                case MultiplePaymentMethods:
            }

            p.setPaidValue(Math.abs(p.getBill().getNetTotal()));
            paymentFacade.create(p);
            ps.add(p);
        }

        if (paymentMethod.getPaymentType() == PaymentType.CREDIT) {
            b.setCreditBill(true);
        }

        return ps;

    }

    public List<Payment> createPaymentsForNonCreditOuts(
            Bill b,
            PaymentMethod paymentMethod,
            PaymentMethodData paymentMethodData) {

        List<Payment> ps = new ArrayList<>();

        if (paymentMethod == PaymentMethod.MultiplePaymentMethods) {
            for (ComponentDetail cd : paymentMethodData.getPaymentMethodMultiple().getMultiplePaymentMethodComponentDetails()) {
                Payment p = new Payment();
                p.setBill(b);
                p.setInstitution(b.getInstitution());
                p.setDepartment(b.getDepartment());
                p.setCreatedAt(new Date());
                p.setCreater(sessionController.getLoggedUser());
                p.setCurrentHolder(sessionController.getLoggedUser());
                p.setPaymentMethod(cd.getPaymentMethod());
                double value;

                switch (cd.getPaymentMethod()) {
                    case Card:
                        p.setBank(cd.getPaymentMethodData().getCreditCard().getInstitution());
                        p.setCreditCardRefNo(cd.getPaymentMethodData().getCreditCard().getNo());
                        value = Math.abs(cd.getPaymentMethodData().getCreditCard().getTotalValue());
                        p.setPaidValue(-value);
                        break;
                    case Cheque:
                        p.setChequeDate(cd.getPaymentMethodData().getCheque().getDate());
                        p.setChequeRefNo(cd.getPaymentMethodData().getCheque().getNo());
                        b.setBank(paymentMethodData.getCheque().getInstitution());
                        b.setChequeDate(paymentMethodData.getCheque().getDate());
                        b.setComments(paymentMethodData.getCheque().getComment());
                        value = Math.abs(cd.getPaymentMethodData().getCheque().getTotalValue());
                        p.setPaidValue(-value);
                        break;
                    case Cash:
                        value = Math.abs(cd.getPaymentMethodData().getCash().getTotalValue());
                        p.setPaidValue(-value);
                        break;
                    case OnlineSettlement:
                        b.setCreditCardRefNo(paymentMethodData.getCreditCard().getNo());
                        b.setBank(paymentMethodData.getCreditCard().getInstitution());
                        value = Math.abs(cd.getPaymentMethodData().getCreditCard().getTotalValue());
                        p.setPaidValue(-value);
                        break;
                    case Slip:
                        b.setBank(paymentMethodData.getSlip().getInstitution());
                        b.setChequeDate(paymentMethodData.getSlip().getDate());
                        b.setComments(paymentMethodData.getSlip().getComment());
                        value = Math.abs(cd.getPaymentMethodData().getSlip().getTotalValue());
                        p.setPaidValue(-value);
                        break;
                    // Ensure all cases that need a value to be set handle the negative absolute scenario
                    case ewallet:
                    case Agent:
                    case Credit:
                    case PatientDeposit:
                    case OnCall:
                    case Staff:
                    case YouOweMe:
                    case MultiplePaymentMethods:
                        // Handle other payment types similarly
                        break;
                }
                paymentFacade.create(p);
                ps.add(p);
            }
        } else {
            Payment p = new Payment();
            p.setBill(b);
            p.setInstitution(b.getInstitution());
            p.setDepartment(b.getDepartment());
            p.setCreatedAt(new Date());
            p.setCreater(sessionController.getLoggedUser());
            p.setPaymentMethod(paymentMethod);

            switch (paymentMethod) {
                case Card:
                case Cheque:
                case OnlineSettlement:
                case Slip:
                case Cash:
                case ewallet:
                case Agent:
                case Credit:
                case PatientDeposit:
                case OnCall:
                case Staff:
                case YouOweMe:
                case MultiplePaymentMethods:
                    // Assuming `getNetTotal` is the method to retrieve the payment value for these payment types

                    break;
            }

            Double value = Math.abs(b.getNetTotal());
            p.setPaidValue(-value);
            p.setCurrentHolder(sessionController.getLoggedUser());
            paymentFacade.create(p);
            ps.add(p);
        }

        if (paymentMethod.getPaymentType() == PaymentType.CREDIT) {
            b.setCreditBill(true);
        }

        return ps;
    }

    public List<Payment> createPayment(Bill bill, PaymentMethod pm, PaymentMethodData paymentMethodData) {
        List<Payment> ps = new ArrayList<>();
        if (bill.getPaymentMethod() == PaymentMethod.MultiplePaymentMethods) {
            for (ComponentDetail cd : paymentMethodData.getPaymentMethodMultiple().getMultiplePaymentMethodComponentDetails()) {
                Payment p = new Payment();
                p.setBill(bill);
                p.setInstitution(sessionController.getInstitution());
                p.setDepartment(sessionController.getDepartment());
                p.setCreatedAt(new Date());
                p.setCreater(sessionController.getLoggedUser());
                p.setPaymentMethod(cd.getPaymentMethod());

                switch (cd.getPaymentMethod()) {
                    case Card:
                        p.setBank(cd.getPaymentMethodData().getCreditCard().getInstitution());
                        p.setCreditCardRefNo(cd.getPaymentMethodData().getCreditCard().getNo());
                        p.setPaidValue(cd.getPaymentMethodData().getCreditCard().getTotalValue());
                        break;
                    case Cheque:
                        p.setChequeDate(cd.getPaymentMethodData().getCheque().getDate());
                        p.setChequeRefNo(cd.getPaymentMethodData().getCheque().getNo());
                        p.setPaidValue(cd.getPaymentMethodData().getCheque().getTotalValue());
                        break;
                    case Cash:
                        p.setPaidValue(cd.getPaymentMethodData().getCash().getTotalValue());
                        break;
                    case ewallet:
                        break;
                    case Agent:
                        break;
                    case Credit:
                        break;
                    case PatientDeposit:
                        break;
                    case Slip:
                        p.setPaidValue(cd.getPaymentMethodData().getSlip().getTotalValue());
                        p.setBank(cd.getPaymentMethodData().getSlip().getInstitution());
                        p.setRealizedAt(cd.getPaymentMethodData().getSlip().getDate());
                        break;
                    case OnCall:
                        break;
                    case OnlineSettlement:
                        break;
                    case Staff:
                        p.setPaidValue(cd.getPaymentMethodData().getStaffCredit().getTotalValue());
                        if (cd.getPaymentMethodData().getStaffCredit().getToStaff() != null) {
                            staffBean.updateStaffCredit(cd.getPaymentMethodData().getStaffCredit().getToStaff(), cd.getPaymentMethodData().getStaffCredit().getTotalValue());
                            JsfUtil.addSuccessMessage("Staff Welfare Balance Updated");
                        }
                        break;
                    case YouOweMe:
                        break;
                    case MultiplePaymentMethods:
                        break;
                }

                paymentFacade.create(p);
                ps.add(p);
            }
        } else {
            Payment p = new Payment();
            p.setBill(bill);
            p.setInstitution(sessionController.getInstitution());
            p.setDepartment(sessionController.getDepartment());
            p.setCreatedAt(new Date());
            p.setCreater(sessionController.getLoggedUser());
            p.setPaymentMethod(pm);

            switch (pm) {
                case Card:
                    p.setBank(paymentMethodData.getCreditCard().getInstitution());
                    p.setCreditCardRefNo(paymentMethodData.getCreditCard().getNo());
                    break;
                case Cheque:
                    p.setChequeDate(paymentMethodData.getCheque().getDate());
                    p.setChequeRefNo(paymentMethodData.getCheque().getNo());
                    break;
                case Cash:
                    break;
                case ewallet:
                    p.setBank(paymentMethodData.getEwallet().getInstitution());
                    p.setReferenceNo(paymentMethodData.getEwallet().getNo());
                    break;
                case Agent:
                    break;
                case Credit:
                    break;
                case PatientDeposit:
                    break;
                case Slip:
                    p.setBank(paymentMethodData.getSlip().getInstitution());
                    p.setRealizedAt(paymentMethodData.getSlip().getDate());
                case OnCall:
                    break;
                case OnlineSettlement:
                    break;
                case Staff:
                    break;
                case YouOweMe:
                    break;
                case MultiplePaymentMethods:
                    break;
            }

            p.setPaidValue(p.getBill().getNetTotal());
            paymentFacade.create(p);
            ps.add(p);
        }
        return ps;
    }

    public ServiceSessionBean getServiceSessionBean() {
        return serviceSessionBean;
    }

    public void setServiceSessionBean(ServiceSessionBean serviceSessionBean) {
        this.serviceSessionBean = serviceSessionBean;
    }

    public BillFacade getBillFacade() {
        return billFacade;
    }

    public void setBillFacade(BillFacade billFacade) {
        this.billFacade = billFacade;
    }

    public PackageFeeFacade getPackageFeeFacade() {
        return packageFeeFacade;
    }

    public void setPackageFeeFacade(PackageFeeFacade packageFeeFacade) {
        this.packageFeeFacade = packageFeeFacade;
    }

    // Add business logic below. (Right-click in editor and choose
    // "Insert Code > Add Business Method")
    public List<BillComponent> billComponentsFromBillEntries(List<BillEntry> billEntries) {
        List<BillComponent> bcs = new ArrayList<>();
        for (BillEntry be : billEntries) {
            for (BillComponent bc : be.getLstBillComponents()) {
                if (bc != null) {
                    bcs.add(bc);
                }
            }
        }
        return bcs;
    }

    public List<Bill> billsForTheDay(Date fromDate, Date toDate, BillType type) {
        List<Bill> lstBills;
        String sql;
        Map temMap = new HashMap();
        sql = "select b from BilledBill b where b.createdAt is not null and b.billType = :billType and b.createdAt between :fromDate and :toDate and b.retired=false order by b.insId desc  ";

        temMap.put("billType", type);
        temMap.put("toDate", toDate);
        temMap.put("fromDate", fromDate);

        lstBills = getBillFacade().findByJpql(sql, temMap, TemporalType.TIMESTAMP, 100);

        if (lstBills == null) {
            lstBills = new ArrayList<>();
        }
        return lstBills;
    }

    public List<Bill> billsForTheDay2(Date fromDate, Date toDate, BillType type) {
        List<Bill> lstBills;
        String sql;
        Map temMap = new HashMap();
        sql = "select b from PreBill b where b.billType = :billType "
                + " and b.createdAt between :fromDate and :toDate and b.retired=false order by b.id desc ";

        temMap.put("billType", type);
        temMap.put("toDate", toDate);
        temMap.put("fromDate", fromDate);

        lstBills = getBillFacade().findByJpql(sql, temMap, TemporalType.TIMESTAMP);

        if (lstBills == null) {
            lstBills = new ArrayList<>();
        }
        return lstBills;
    }

    public List<Bill> billsForTheDayNotPaid(Date fromDate, Date toDate, BillType type) {
        List<Bill> lstBills;
        String sql;
        Map temMap = new HashMap();
        sql = "select b from PreBill b where b.billType = :billType and b.referenceBill is null "
                + " and b.createdAt between :fromDate and :toDate and b.retired=false order by b.id desc ";

        temMap.put("billType", type);
        temMap.put("toDate", toDate);
        temMap.put("fromDate", fromDate);

        lstBills = getBillFacade().findByJpql(sql, temMap, TemporalType.TIMESTAMP);

        if (lstBills == null) {
            lstBills = new ArrayList<>();
        }
        return lstBills;
    }

    public List<Bill> billsForTheDayNotPaid(BillType type, Department department) {
        List<Bill> lstBills;
        String sql;
        Map temMap = new HashMap();
        sql = "select b from PreBill b "
                + " where b.billType = :billType "
                + " and b.department=:dep "
                + " and b.referenceBill is null "
                + " and b.backwardReferenceBill is null "
                + " and b.forwardReferenceBill is null "
                + " and b.billedBill is null "
                + " and b.retired=false "
                + " and b.netTotal!=0 "
                + " order by b.id desc ";

        temMap.put("billType", type);
        temMap.put("dep", department);

        lstBills = getBillFacade().findByJpql(sql, temMap, TemporalType.TIMESTAMP);

        if (lstBills == null) {
            lstBills = new ArrayList<>();
        }
        return lstBills;
    }

    public List<Bill> billsForTheDayNotPaid(BillType type, Department department, Date fromDate, Date toDate) {
        List<Bill> lstBills;
        String sql;
        Map temMap = new HashMap();
        sql = "select b from PreBill b "
                + " where b.billType = :billType "
                + " and b.department=:dep "
                + " and b.referenceBill is null "
                + " and b.backwardReferenceBill is null "
                + " and b.forwardReferenceBill is null "
                + " and b.billedBill is null "
                + " and b.retired=false "
                + " and b.netTotal!=0 ";

        if (fromDate != null && toDate != null) {
            sql += " and b.createdAt between :fromDate and :toDate ";
            temMap.put("fromDate", fromDate);
            temMap.put("toDate", toDate);
        }

        sql += " order by b.id desc";

        temMap.put("billType", type);
        temMap.put("dep", department);

        lstBills = getBillFacade().findByJpql(sql, temMap, TemporalType.TIMESTAMP);

        if (lstBills == null) {
            lstBills = new ArrayList<>();
        }
        return lstBills;
    }

    public List<Bill> billsRefundForTheDay(Date fromDate, Date toDate, BillType type) {
        List<Bill> lstBills;
        String sql;
        Map temMap = new HashMap();
        sql = "select b from RefundBill b where b.billType = :billType "
                + " and b.createdAt between :fromDate and :toDate and b.retired=false order by b.id desc ";

        temMap.put("billType", type);
        temMap.put("toDate", toDate);
        temMap.put("fromDate", fromDate);

        lstBills = getBillFacade().findByJpql(sql, temMap, TemporalType.TIMESTAMP);

        if (lstBills == null) {
            lstBills = new ArrayList<>();
        }
        return lstBills;
    }

    public List<Bill> billsForTheDay(Date fromDate, Date toDate, Institution ins, BillType type) {
        List<Bill> lstBills;
        String sql;
        Map temMap = new HashMap();
        sql = "select b from BilledBill b where b.billType = :billType and b.institution.id=" + ins.getId() + " and b.createdAt between :fromDate and :toDate and b.retired=false order by b.id desc  ";

        temMap.put("billType", type);
        temMap.put("toDate", toDate);
        temMap.put("fromDate", fromDate);
        lstBills = getBillFacade().findByJpql(sql, temMap, TemporalType.TIMESTAMP, 100);

        if (lstBills == null) {
            lstBills = new ArrayList<>();
        }
        return lstBills;
    }

    public List<Bill> billsForTheDayForLazy(Date fromDate, Date toDate, Institution ins, BillType type) {
        List<Bill> lstBills;
        String sql;
        Map temMap = new HashMap();
        sql = "select b from BilledBill b where b.billType = :billType and b.institution.id=" + ins.getId() + " and b.createdAt between :fromDate and :toDate and b.retired=false order by b.id desc  ";

        temMap.put("billType", type);
        temMap.put("toDate", toDate);
        temMap.put("fromDate", fromDate);
        lstBills = getBillFacade().findByJpql(sql, temMap, TemporalType.TIMESTAMP);

        if (lstBills == null) {
            lstBills = new ArrayList<>();
        }
        return lstBills;
    }

    public List<Bill> billsFromSearch(String searchStr, Date fromDate, Date toDate, BillType type) {
        List<Bill> lstBills;
        String sql;
        Map temMap = new HashMap();
        sql = "select b from BilledBill b where"
                + " b.billType = :billType and b.retired=false"
                + " and  b.createdAt between :fromDate and :toDate"
                + " and ((b.patient.person.name) like :searchText "
                + " or (b.patient.person.phone) like :searchText "
                + " or (b.insId) like :searchText) order by b.insId desc  ";
        temMap.put("billType", type);
        temMap.put("searchText", "%" + searchStr.toUpperCase() + "%");
        temMap.put("toDate", toDate);
        temMap.put("fromDate", fromDate);
        lstBills = getBillFacade().findByJpql(sql, temMap, TemporalType.TIMESTAMP);

        if (lstBills == null) {
            lstBills = new ArrayList<>();
        }
        return lstBills;
    }

    public List<Bill> billsFromSearch2(String searchStr, Date fromDate, Date toDate, BillType type) {
        List<Bill> lstBills;
        String sql;
        Map temMap = new HashMap();
        sql = "select b from PreBill b where"
                + " b.billType = :billType and b.retired=false"
                + " and  b.createdAt between :fromDate and :toDate"
                + " and ((b.patient.person.name) like :searchText "
                + " or (b.patient.person.phone) like :searchText "
                + " or (b.insId) like :searchText) order by b.insId desc  ";
        temMap.put("billType", type);
        temMap.put("searchText", "%" + searchStr.toUpperCase() + "%");
        temMap.put("toDate", toDate);
        temMap.put("fromDate", fromDate);
        lstBills = getBillFacade().findByJpql(sql, temMap, TemporalType.TIMESTAMP);
        //System.err.println("Search : " + sql);
        if (lstBills == null) {
            lstBills = new ArrayList<>();
        }
        return lstBills;
    }

    public List<Bill> billsFromSearch(String searchStr, Date fromDate, Date toDate, Institution ins, BillType type) {
        List<Bill> lstBills;
        String sql;
        Map temMap = new HashMap();
        sql = "select b from BilledBill b where b.billType = :billType and b.institution.id=" + ins.getId() + " and b.retired=false and  b.createdAt between :fromDate "
                + " and :toDate and ((b.patient.person.name) like :searchText  or (b.patient.person.phone) like :searchText  or (b.insId) like :searchText) order by b.id desc  ";
        temMap.put("billType", type);
        temMap.put("searchText", "%" + searchStr.toUpperCase() + "%");
        temMap.put("toDate", toDate);
        temMap.put("fromDate", fromDate);
        lstBills = getBillFacade().findByJpql(sql, temMap, TemporalType.TIMESTAMP);

        if (lstBills == null) {
            lstBills = new ArrayList<>();
        }
        return lstBills;
    }

    public List<Bill> billsFromSearchForUser(String searchStr, Date fromDate, Date toDate, WebUser user, BillType type) {
        List<Bill> lstBills;
        String sql;
        Map temMap = new HashMap();
        if (searchStr == null || searchStr.trim().equals("")) {
            sql = "select b from BilledBill b where b.billType = :billType and b.retired=false and  b.createdAt between :fromDate and :toDate and b.creater.id = " + user.getId() + " order by b.id desc  ";
        } else {
            sql = "select b from BilledBill b where b.billType = :billType and b.retired=false and  b.createdAt between :fromDate and :toDate and  b.creater.id = " + user.getId() + " and ((b.patient.person.name) like :searchText  or (b.patient.person.phone) like :searchText  or (b.insId) like :searchText) order by b.id desc  ";
            temMap.put("searchText", "%" + searchStr.toUpperCase() + "%");
        }

        temMap.put("billType", type);
        temMap.put("toDate", toDate);
        temMap.put("fromDate", fromDate);
        //////System.out.println("sql ");
        lstBills = getBillFacade().findByJpql(sql, temMap, TemporalType.TIMESTAMP);

        if (lstBills == null) {
            lstBills = new ArrayList<>();
        }
        return lstBills;
    }

    public List<Bill> billsFromSearchForUser(String searchStr, Date fromDate, Date toDate, WebUser user, Institution ins, BillType type) {
        List<Bill> lstBills;
        String sql;
        Map temMap = new HashMap();
        if (searchStr == null || searchStr.trim().equals("")) {
            sql = "select b from BilledBill b where b.billType = :billType and b.retired=false and b.institution.id=" + ins.getId() + " and b.createdAt between :fromDate and :toDate and b.creater.id = " + user.getId() + " order by b.id desc  ";
        } else {
            sql = "select b from BilledBill b where b.billType = :billType and b.retired=false and b.institution.id=" + ins.getId() + " and b.createdAt between :fromDate and :toDate and  b.creater.id = " + user.getId() + " and ((b.patient.person.name) like :searchText  or (b.patient.person.phone) like :searchText  or (b.insId) like :searchText) order by b.id desc  ";
            temMap.put("searchText", "%" + searchStr.toUpperCase() + "%");
        }
        temMap.put("billType", type);
        temMap.put("toDate", toDate);
        temMap.put("fromDate", fromDate);
        //////System.out.println("sql ");
        lstBills = getBillFacade().findByJpql(sql, temMap, TemporalType.TIMESTAMP);

        if (lstBills == null) {
            lstBills = new ArrayList<>();
        }
        return lstBills;
    }

    public List<BillFee> billFeesFromBillEntries(List<BillEntry> billEntries) {
        List<BillFee> bcs = new ArrayList<>();
        for (BillEntry be : billEntries) {
            for (BillFee bc : be.getLstBillFees()) {
                bcs.add(bc);
            }
        }
        return bcs;
    }

    public Double billTotalFromBillEntries(List<BillEntry> billEntries) {
        Double bcs = 0.0;
        for (BillEntry be : billEntries) {
            for (BillFee bc : be.getLstBillFees()) {
                bcs = bcs + bc.getFeeValue();
            }
        }
        return bcs;
    }

    public List<BillSession> billSessionsFromBillEntries(List<BillEntry> billEntries) {
        List<BillSession> bcs = new ArrayList<>();
        for (BillEntry be : billEntries) {
            for (BillSession bc : be.getLstBillSessions()) {
                bcs.add(bc);
            }
        }
        return bcs;
    }

    public List<BillItem> billItemsFromBillEntries(List<BillEntry> billEntries) {
        List<BillItem> bcs = new ArrayList<>();
        for (BillEntry be : billEntries) {
            BillItem bi = be.getBillItem();
            double ft = 0;
            for (BillFee bf : be.getLstBillFees()) {
                ft = +bf.getFeeValue();
            }
            bi.setRate(ft);
            bi.setGrossValue(ft);
            bi.setNetValue(ft);
            bcs.add(be.getBillItem());
        }
        return bcs;
    }

    public List<Item> itemFromPackage(Item packege) {
        List<Item> packageItems = new ArrayList<>();
        String jpql = "Select p "
                + " from PackageItem p"
                + " where p.retired=:ret"
                + " and p.packege.id=:pid ";
        Map params = new HashMap();
        params.put("ret", false);
        params.put("pid", packege.getId());
        List<PackageItem> pis = packageItemFacade.findByJpql(jpql, params);
        if (pis == null) {
            return packageItems;
        }
        for (PackageItem pi : pis) {
            Item i = pi.getItem();
            if (i == null) {
                continue;
            }
            i.setTransDepartment(pi.getDepartment());
            i.setTransInstitution(pi.getInstitution());
            packageItems.add(i);
        }
        return packageItems;
    }

    public List<Item> itemFromMedicalPackage(Item packege) {

        String sql = "Select i from MedicalPackageItem p join p.item i where p.retired=false and p.packege.id = " + packege.getId();
        List<Item> packageItems = getItemFacade().findByJpql(sql);
        if (packageItems == null) {
            packageItems = new ArrayList<>();
            JsfUtil.addErrorMessage("No Items inside Package");
        }

        return packageItems;
    }

    public int calculateNumberOfBillsPerOrder(List<BillEntry> billEntrys) {
        Set<Long> deptIdSet = new HashSet<>(); // Use Set to store department IDs
        for (BillEntry be : billEntrys) {
            Department dept = be.getBillItem().getItem().getTransDepartment();
            if (dept != null) {
                deptIdSet.add(dept.getId()); // Add department ID to the set
            }
        }
        return deptIdSet.size();
    }

    public int checkDepartment(List<BillEntry> billEntries) {
        OpdBillingStrategy strategy = sessionController.getDepartmentPreference().getOpdBillingStrategy();

        if (strategy == OpdBillingStrategy.SINGLE_BILL_FOR_ALL_ORDERS) {
            return 1;
        }

        Set<Department> deptSet = new HashSet<>();
        Map<Department, Set<Category>> deptCategoryMap = new HashMap<>();

        for (BillEntry be : billEntries) {
            Department dept = be.getBillItem().getItem().getDepartment();
            Category cat = be.getBillItem().getItem().getCategory();

            deptSet.add(dept);

            if (strategy == OpdBillingStrategy.ONE_BILL_PER_DEPARTMENT_AND_CATEGORY) {
                deptCategoryMap.computeIfAbsent(dept, k -> new HashSet<>()).add(cat);
            }
        }

        if (strategy == OpdBillingStrategy.ONE_BILL_PER_DEPARTMENT) {
            return deptSet.size();
        } else if (strategy == OpdBillingStrategy.ONE_BILL_PER_DEPARTMENT_AND_CATEGORY) {
            int count = 0;
            for (Set<Category> categories : deptCategoryMap.values()) {
                count += categories.size();
            }
            return count;
        }

        return 0; // Fallback case, should not reach here.
    }

    public void checkBillItemFeesInitiated(Bill b) {
        if (b == null) {
            return;
        }
        if (b.getBillItems() == null) {
            b.setBillItems(fillBillItems(b));
        }
        if (b.getBillItems() == null || b.getBillItems().isEmpty()) {
            return;
        }
        for (BillItem bi : b.getBillItems()) {
            if (bi.getBillFees() == null || bi.getBillFees().isEmpty()) {
                bi.setBillFees(fillBillItemFees(bi));
            }
        }
    }

    public List<BillItem> fillBillItems(Bill b) {
        String j = "Select bi "
                + " from BillItem bi "
                + " where bi.bill=:b "
                + " and bi.retired=:ret ";
        Map m = new HashMap();
        m.put("ret", false);
        m.put("b", b);
        return billItemFacade.findByJpql(j, m);
    }

    public List<BillItem> fillBillItemsBypassingCache(Bill b) {
        String j = "Select bi "
                + " from BillItem bi "
                + " where bi.bill=:b "
                + " and bi.retired=:ret ";
        Map<String, Object> m = new HashMap<>();
        m.put("ret", false);
        m.put("b", b);
        return billItemFacade.findByJpqlWithoutCache(j, m);
    }

    public List<BillItemDTO> fillBillItemDTOs(Long billId) {
        String j = "Select new com.divudi.core.data.dto.BillItemDTO( bi.id, bi.bill.id, bi.item.id, bi.bill.paymentMethod, bi.item.clazz, bi.netValue, bi.discount, bi.marginValue ) "
                + " from BillItem bi "
                + " where bi.bill.id=:billId "
                + " and bi.retired=:ret ";
        Map m = new HashMap();
        m.put("ret", false);
        m.put("billId", billId);
        List<BillItemDTO> dtos = billItemFacade.findLightsByJpql(j, m);
        return dtos;
    }

    public List<BillFee> fillBillItemFees(BillItem bi) {
        String j = "Select bf "
                + " from BillFee bf "
                + " where bf.billItem=:bi "
                + " and bf.retired=:ret ";
        Map m = new HashMap();
        m.put("ret", false);
        m.put("bi", bi);
        return billFeeFacade.findByJpql(j, m);
    }

    public BillItem saveBillItem(Bill bill, BillEntry billEntry, WebUser user) {
        billEntry.getBillItem().setCreatedAt(new Date());
        billEntry.getBillItem().setCreater(user);
        billEntry.getBillItem().setBill(bill);

        if (billEntry.getBillItem().getId() == null) {
            getBillItemFacade().create(billEntry.getBillItem());
        }

        saveBillComponent(billEntry, bill, user);
        List<BillFee> fees = saveBillFee(billEntry, bill, user);

        Staff feeStaff = null;
        for (BillFee f : fees) {
            if (f.getFee().getFeeType() == FeeType.Staff && f.getFee().isPrimaryFee()) {
                feeStaff = f.getStaff();
                continue;
            }
        }

        billEntry.getBillItem().setPrimaryStaff(feeStaff);
        getBillItemFacade().edit(billEntry.getBillItem());

        String serialNumber = "";

        BillItem currentBillItem = billEntry.getBillItem();
        System.out.println("currentBillItem = " + currentBillItem);
        System.out.println("feeStaff = " + feeStaff);

        System.out.println(currentBillItem.getItem().getName() + " Allow to Generate Session Number = " + currentBillItem.getItem().isPrintSessionNumber() );
        
        if (currentBillItem.getItem().isPrintSessionNumber() && currentBillItem.getItem().getSessionNumberType() != null) {
            
            System.out.println(currentBillItem.getItem().getName() + " Using " + currentBillItem.getItem().getSessionNumberType().name());
            
            switch (currentBillItem.getItem().getSessionNumberType()) {
                case ByBill:
                    System.out.println("Using ByBill");
                    serialNumber = serialNumberGeneratorService.fetchLastSerialNumberForDayUsingBill(sessionController.getDepartment(),currentBillItem );
                    break;
                case ByCategory: // Done
                case BySubCategory:
                    System.out.println("Using ByCategory or BySubCategory");
                    serialNumber = serialNumberGeneratorService.fetchLastSerialNumberForDayUsingCategory(sessionController.getDepartment(), currentBillItem);
                    break;
                case ByItem: // Done
                    System.out.println("Using ByItem");
                    serialNumber = serialNumberGeneratorService.fetchLastSerialNumberForDayUsingItem(sessionController.getDepartment(), currentBillItem);
                    break;
                case ByItemDepatrment:
                    System.out.println("Using ByItemDepatrment");
                    serialNumber = serialNumberGeneratorService.fetchLastSerialNumberForDayUsingItemDeDepartment(sessionController.getDepartment(), currentBillItem);
                    break;
                case ByDoctor:// Done
                case ByDoctorSession:
                    System.out.println("Using ByDoctor or ByDoctorSession");
                    serialNumber = serialNumberGeneratorService.fetchLastSerialNumberForDayUsingDoctor(sessionController.getDepartment(), currentBillItem);
                    break;
                case None:
                    System.out.println("Using None");
                    break;
            }

            System.out.println("serialNumber = " + serialNumber);

            //Update Session Number
            billEntry.getBillItem().setSessionId(serialNumber);
            getBillItemFacade().edit(billEntry.getBillItem());
        }

        return billEntry.getBillItem();
    }

    private boolean billFeeIsThereAsSelectedInBillFeeBundle(BillFee bf, List<BillFeeBundleEntry> billFeeBundleEntries) {
        if (bf == null) {
            return false;
        }
        if (bf.getFee() == null) {
            return false;
        }
        if (billFeeBundleEntries == null) {
            return false;
        }
        if (billFeeBundleEntries.isEmpty()) {
            return false;
        }
        boolean found = false;
        for (BillFeeBundleEntry bfbe : billFeeBundleEntries) {
            if (bfbe.getSelectedBillFee().equals(bf)) {
                found = true;
            }
        }
        return found;
    }

    public BillItem saveBillItemForOpdBill(Bill bill, BillEntry billEntry, WebUser user, List<BillFeeBundleEntry> billFeeBundleEntries) {
        billEntry.getBillItem().setCreatedAt(new Date());
        billEntry.getBillItem().setCreater(user);
        billEntry.getBillItem().setBill(bill);

        //billEntry.getBillItem().setSessionId(serialNumber);
        if (billEntry.getBillItem().getId() == null) {
            getBillItemFacade().create(billEntry.getBillItem());
        }

        saveBillComponent(billEntry, bill, user);
        List<BillFee> fees = saveBillFee(billEntry, bill, user);

        Staff feeStaff = null;
        for (BillFee f : fees) {
            if (f.getFee().getFeeType() == FeeType.Staff && f.getFee().isPrimaryFee()) {
                feeStaff = f.getStaff();
                continue;
            }
        }

        billEntry.getBillItem().setPrimaryStaff(feeStaff);
        getBillItemFacade().edit(billEntry.getBillItem());

        String serialNumber = "";

        BillItem currentBillItem = billEntry.getBillItem();
        System.out.println("currentBillItem = " + currentBillItem);
        System.out.println("feeStaff = " + feeStaff);

        if (currentBillItem.getItem().isPrintSessionNumber() && currentBillItem.getItem().getSessionNumberType() != null) {
            
            System.out.println(currentBillItem.getItem().getName() + " Using " + currentBillItem.getItem().getSessionNumberType().name());
            
            switch (currentBillItem.getItem().getSessionNumberType()) {
                case ByBill: // Done
                    System.out.println("Using ByBill");
                    serialNumber = serialNumberGeneratorService.fetchLastSerialNumberForDayUsingBill(sessionController.getDepartment(),currentBillItem );
                    break;
                case ByCategory: // Done
                case BySubCategory:
                    System.out.println("Using ByCategory or BySubCategory");
                    serialNumber = serialNumberGeneratorService.fetchLastSerialNumberForDayUsingCategory(sessionController.getDepartment(), currentBillItem);
                    break;
                case ByItem: // Done
                    System.out.println("Using ByItem");
                    serialNumber = serialNumberGeneratorService.fetchLastSerialNumberForDayUsingItem(sessionController.getDepartment(), currentBillItem);
                    break;
                case ByItemDepatrment: // Done
                    System.out.println("Using ByItemDepatrment");
                    serialNumber = serialNumberGeneratorService.fetchLastSerialNumberForDayUsingItemDeDepartment(sessionController.getDepartment(), currentBillItem);
                    break;
                case ByDoctor: // Done
                case ByDoctorSession:
                    System.out.println("Using ByDoctor or ByDoctorSession");
                    serialNumber = serialNumberGeneratorService.fetchLastSerialNumberForDayUsingDoctor(sessionController.getDepartment(), currentBillItem);
                    break;
                case None: // Done
                    System.out.println("Using None");
                    break;
            }

            System.out.println("serialNumber = " + serialNumber);

            //Update Session Number
            billEntry.getBillItem().setSessionId(serialNumber);
            getBillItemFacade().edit(billEntry.getBillItem());
        }

        return billEntry.getBillItem();
    }

    public BillItem saveBillItem(Bill b, BillEntry e, WebUser wu, Payment p) {
        e.getBillItem().setCreatedAt(new Date());
        e.getBillItem().setCreater(wu);
        e.getBillItem().setBill(b);

        if (e.getBillItem().getId() == null) {
            getBillItemFacade().create(e.getBillItem());
        }

        saveBillComponent(e, b, wu);
        saveBillFee(e, b, wu, p);

        return e.getBillItem();
    }

    @Inject
    BillController billController;

    public void calculateBillItems(Bill bill, List<BillEntry> billEntrys) {
        double staff = 0.0;
        double ins = 0.0;
        double tot = 0.0;
        double dis = 0;
        double net = 0;
        double vat = 0.0;
        double margin = 0.0;

        for (BillEntry e : billEntrys) {
            for (BillFee bf : e.getLstBillFees()) {

                tot += bf.getFeeGrossValue();
                net += bf.getFeeValue();
                dis += bf.getFeeDiscount();
                vat += bf.getFeeVat();
                margin += bf.getFeeMargin();

                if (bf.getFee().getFeeType() != FeeType.Staff) {
                    ins += bf.getFeeValue();
                } else {
                    staff += bf.getFeeValue();
                }
                if (bf.getId() == null || bf.getId() == 0) {
                    getBillFeeFacade().create(bf);
                } else {
                    getBillFeeFacade().edit(bf);
                }

            }
        }

        bill.setStaffFee(staff);
        bill.setPerformInstitutionFee(ins);
        bill.setMargin(margin);
        bill.setServiceCharge(margin);

//        bill.setTotal(tot);
//        bill.setNetTotal(net);
//        bill.setDiscount(dis);
        if (sessionController.getApplicationPreference().isPartialPaymentOfOpdBillsAllowed()) {
            ////System.out.println("cashRemain" + billController.getCashRemain());
            if (billController.getCashRemain() != 0) {
                if (tot > billController.getCashRemain()) {
                    bill.setBalance(tot - billController.getCashRemain());
                    bill.setTotal(tot);
                    bill.setNetTotal(billController.getCashRemain());
                    bill.setDiscount(dis);
                    bill.setCashPaid(billController.getCashRemain());
                    billController.setCashRemain(0.0);
                } else {
                    bill.setBalance(0.0);
                    bill.setTotal(tot);
                    bill.setNetTotal(net);
                    bill.setDiscount(dis);
                    bill.setCashPaid(tot);
                    billController.setCashRemain(billController.getCashRemain() - tot);
                }

            } else {
                bill.setBalance(tot);
                bill.setTotal(tot);
                bill.setNetTotal(0.0);
                bill.setCashPaid(0.0);
                bill.setDiscount(dis);
            }
            ////System.out.println(".................");

        } else {
            bill.setGrantTotal(tot);
            bill.setTotal(tot);
            bill.setNetTotal(net);
            bill.setBillTotal(net);
            bill.setDiscount(dis);
        }

        bill.setVat(vat);
        bill.setVatPlusNetTotal(vat + bill.getNetTotal());

        getBillFacade().edit(bill);
    }

    public void calculateBillItemsForOpdBill(Bill bill, List<BillEntry> billEntrys, List<BillFeeBundleEntry> bundleFeeEntries) {
        double staff = 0.0;
        double ins = 0.0;
        double tot = 0.0;
        double dis = 0;
        double net = 0;
        double vat = 0.0;

        for (BillEntry e : billEntrys) {
            double billItemGross = 0.0;
            double billItemNet = 0.0;
            double billItemDiscount = 0.0;
            double billItemMargin = 0.0;
            double billItemVat = 0.0;

            for (BillFee bf : e.getLstBillFees()) {
                boolean needToAdd = billFeeIsThereAsSelectedInBillFeeBundle(bf, bundleFeeEntries);
                if (needToAdd) {
                    if (bf.getId() == null || bf.getId() == 0) {
                        getBillFeeFacade().create(bf);
                    } else {
                        getBillFeeFacade().edit(bf);
                    }
                    // A fee the doctor collected from the patient is not part of the bill (#25731).
                    if (bf.isCollectedByDoctorAtBilling()) {
                        continue;
                    }
                    billItemGross += bf.getFeeGrossValue();
                    billItemNet += bf.getFeeValue();
                    billItemDiscount += bf.getFeeDiscount();
                    billItemMargin += bf.getFeeMargin();
                    billItemVat += bf.getFeeVat();

                    if (bf.getFee().getFeeType() != FeeType.Staff) {
                        ins += bf.getFeeValue();
                    } else {
                        staff += bf.getFeeValue();
                    }
                }
            }

            BillItem billItem = e.getBillItem();
            billItem.setGrossValue(billItemGross);
            billItem.setDiscount(billItemDiscount);
            billItem.setMarginValue(billItemMargin);
            billItem.setNetValue(billItemNet);
            billItem.setVat(billItemVat);

// Fix rates based on quantity
            double qty = billItem.getQty() != null && billItem.getQty() > 0.0 ? billItem.getQty() : 1.0;

            billItem.setRate(billItemGross / qty);
            billItem.setDiscountRate(billItemDiscount / qty);
            billItem.setNetRate(billItemNet / qty);
            billItem.setMarginRate((billItemMargin) / qty);

            tot += billItemGross;
            dis += billItemDiscount;
            net += billItemNet;
            vat += billItemVat;
        }

        bill.setStaffFee(staff);
        bill.setPerformInstitutionFee(ins);

        if (sessionController.getApplicationPreference().isPartialPaymentOfOpdBillsAllowed()) {
            if (billController.getCashRemain() != 0) {
                if (tot > billController.getCashRemain()) {
                    bill.setBalance(tot - billController.getCashRemain());
                    bill.setTotal(tot);
                    bill.setNetTotal(billController.getCashRemain());
                    bill.setDiscount(dis);
                    bill.setCashPaid(billController.getCashRemain());
                    billController.setCashRemain(0.0);
                } else {
                    bill.setBalance(0.0);
                    bill.setTotal(tot);
                    bill.setNetTotal(net);
                    bill.setDiscount(dis);
                    bill.setCashPaid(tot);
                    billController.setCashRemain(billController.getCashRemain() - tot);
                }
            } else {
                bill.setBalance(tot);
                bill.setTotal(tot);
                bill.setNetTotal(0.0);
                bill.setCashPaid(0.0);
                bill.setDiscount(dis);
            }
        } else {
            bill.setGrantTotal(tot);
            bill.setTotal(tot);
            bill.setNetTotal(net);
            bill.setBillTotal(net);
            bill.setDiscount(dis);
        }

        bill.setVat(vat);
        bill.setVatPlusNetTotal(vat + bill.getNetTotal());

        getBillFacade().edit(bill);
    }

    public void calculateBillItems(Bill bill, BillEntry e) {
        double s = 0.0;
        double i = 0.0;
        double tot = 0.0;
        double net = 0.0;

        for (BillFee bf : e.getLstBillFees()) {
            tot += bf.getFee().getFee();
            net += bf.getFeeValue();
            if (bf.getFee().getStaff() == null) {
                i = i + bf.getFeeValue();
            } else {
                s = s + bf.getFeeValue();
            }
            if (bf.getId() == null || bf.getId() == 0) {
                getBillFeeFacade().create(bf);
            } else {
                getBillFeeFacade().edit(bf);
            }
        }

        bill.setStaffFee(s);
        bill.setPerformInstitutionFee(i);

        if (tot > net) {
            bill.setTotal(tot);
            bill.setDiscount(tot - net);
            bill.setDiscountPercent(((tot - net) / tot) * 100);
            bill.setNetTotal(net);
        } else {
            bill.setTotal(net);
            bill.setDiscount(0.0);
            bill.setNetTotal(net);
        }

        getBillFacade().edit(bill);
    }

    public List<BillItem> saveBillItems(Bill b, List<BillEntry> billEntries, WebUser wu) {
        List<BillItem> list = new ArrayList<>();
        for (BillEntry e : billEntries) {
            e.getBillItem().setCreatedAt(new Date());
            e.getBillItem().setCreater(wu);
            e.getBillItem().setBill(b);
            if (e.getBillItem().getId() == null) {
                getBillItemFacade().create(e.getBillItem());
            }

            saveBillComponent(e, b, wu);
            saveBillFee(e, b, wu);

            updateBillItemByBillFee(e.getBillItem());

            list.add(e.getBillItem());
        }

        updateBillByBillFee(b);

        return list;
    }

    public void updateBillByBillFee(Bill b) {
        String sql = "SELECT sum(b.feeGrossValue)"
                + " FROM BillFee b "
                + " WHERE b.retired=false"
                + " and b.bill=:bill ";
        HashMap hm = new HashMap();
        hm.put("bill", b);
        double val = getBillFeeFacade().findDoubleByJpql(sql, hm);

        b.setTotal(val);

        sql = "SELECT sum(b.feeValue)"
                + " FROM BillFee b "
                + " WHERE b.retired=false"
                + " and b.bill=:bill ";
        hm = new HashMap();
        hm.put("bill", b);
        val = getBillFeeFacade().findDoubleByJpql(sql, hm);

        b.setNetTotal(val);

        sql = "SELECT sum(b.feeVat)"
                + " FROM BillFee b "
                + " WHERE b.retired=false"
                + " and b.bill=:bill ";
        hm = new HashMap();
        hm.put("bill", b);
        val = getBillFeeFacade().findDoubleByJpql(sql, hm);

        b.setVat(val);
        b.setVatPlusNetTotal(b.getNetTotal() + b.getVat());

        getBillFacade().edit(b);
    }

    public void saveBillItems(Bill b, BillEntry e, WebUser wu) {

        // BillItem temBi = e.getBillItem();
        e.getBillItem().setCreatedAt(new Date());
        e.getBillItem().setCreater(wu);
        e.getBillItem().setBill(b);

        if (e.getBillItem().getId() == null) {
            getBillItemFacade().create(e.getBillItem());
        }
        ////////System.out.println("Saving Bill Item : " + e.getBillItem().getItem().getName());

        saveBillComponent(e, b, wu);
        saveBillFee(e, b, wu);
//            if (b.getBillType() != BillType.InwardBill && e.getBillItem() != null) {
//
//                e.getBillItem().setBillSession(getServiceSessionBean().saveBillSession(e.getBillItem()));
//            }
        getBillItemFacade().edit(e.getBillItem());

    }

    public List<BillFee> saveBillFeeForOpdBill(BillEntry e, Bill b, WebUser wu, List<BillFeeBundleEntry> billFeeBundleEntries) {
        List<BillFee> list = new ArrayList<>();
        double ccfee = 0.0;
        double woccfee = 0.0;
        double staffFee = 0.0;
        double collectingCentreFee = 0.0;
        double hospitalFee = 0.0;
        for (BillFee bf : e.getLstBillFees()) {

            boolean needToAddBillFee = billFeeIsThereAsSelectedInBillFeeBundle(bf, billFeeBundleEntries);

            if (!needToAddBillFee) {
                continue;
            }

//            asdadas;
            bf.setCreatedAt(Calendar.getInstance().getTime());
            bf.setCreater(wu);
            bf.setBillItem(e.getBillItem());
            bf.setPatienEncounter(b.getPatientEncounter());
            bf.setPatient(b.getPatient());

            bf.setBill(b);

            if (bf.getId() == null) {
                getBillFeeFacade().create(bf);
            }
            if (bf.isCollectedByDoctorAtBilling()) {
                list.add(bf);
                continue;
            }
            if (bf.getStaff() != null) {
                staffFee += bf.getFeeValue();
            } else if (bf.getSpeciality() != null) {
                staffFee += bf.getFeeValue();
            } else if (bf.getInstitution() != null && bf.getInstitution().getInstitutionType() == InstitutionType.CollectingCentre) {
                collectingCentreFee += bf.getFeeValue();
            } else {
                hospitalFee += bf.getFeeValue();
            }
            list.add(bf);
        }
        e.getBillItem().setTransCCFee(ccfee);
        e.getBillItem().setTransWithOutCCFee(woccfee);
        e.getBillItem().setHospitalFee(hospitalFee);
        e.getBillItem().setStaffFee(staffFee);
        e.getBillItem().setCollectingCentreFee(collectingCentreFee);
        return list;
    }

    public List<BillFee> saveBillFee(BillEntry e, Bill b, WebUser wu) {
        List<BillFee> list = new ArrayList<>();
        double ccfee = 0.0;
        double woccfee = 0.0;
        double staffFee = 0.0;
        double collectingCentreFee = 0.0;
        double hospitalFee = 0.0;
        double reagentFee = 0.0;
        double otherFee = 0.0;
        for (BillFee bf : e.getLstBillFees()) {
            bf.setCreatedAt(Calendar.getInstance().getTime());
            bf.setCreater(wu);
            bf.setBillItem(e.getBillItem());
            bf.setPatienEncounter(b.getPatientEncounter());
            bf.setPatient(b.getPatient());

            bf.setBill(b);

            if (bf.getId() == null) {
                getBillFeeFacade().create(bf);
            }
            if (bf.isCollectedByDoctorAtBilling()) {
                // Collected by the doctor: saved on the bill but not part of any fee total (#25731).
                list.add(bf);
                continue;
            }
            if (bf.getFee().getFeeType() == FeeType.CollectingCentre) {
                ccfee += bf.getFeeValue();
            } else {
                woccfee += bf.getFeeValue();
            }
            list.add(bf);

            if (bf.getFee().getFeeType() == FeeType.CollectingCentre) {
                collectingCentreFee += bf.getFeeValue();
            } else if (bf.getFee().getFeeType() == FeeType.Staff) {
                staffFee += bf.getFeeValue();
            } else if (bf.getFee().getFeeType() == FeeType.Chemical) {
                reagentFee += bf.getFeeValue();
            } else if (bf.getFee().getFeeType() == FeeType.Additional) {
                otherFee += bf.getFeeValue();
            } else {
                hospitalFee += bf.getFeeValue();
            }
        }
        e.getBillItem().setTransCCFee(ccfee);
        e.getBillItem().setTransWithOutCCFee(woccfee);

        e.getBillItem().setHospitalFee(hospitalFee);
        e.getBillItem().setCollectingCentreFee(collectingCentreFee);
        e.getBillItem().setStaffFee(staffFee);
        e.getBillItem().setReagentFee(reagentFee);
        e.getBillItem().setOtherFee(otherFee);

        return list;
    }

    public List<BillFee> createNewBillFeesAndReturnThem(BillItem billItemToAddFees,
            List<ItemFee> itemFeesToAdd,
            WebUser loggedUser,
            PaymentSchemeDiscount paymentSchemeDiscount,
            PriceMatrix priceMatrix,
            Boolean foreigner) {
        List<BillFee> newlyCreatedFees = new ArrayList<>();
        for (ItemFee f : itemFeesToAdd) {
            BillFee bf = new BillFee();
            bf.setBill(billItemToAddFees.getBill());
            bf.setBillItem(billItemToAddFees);
            bf.setCreatedAt(new Date());
            bf.setCreater(loggedUser);
            if (f.getFeeType() == FeeType.OwnInstitution) {
                bf.setInstitution(f.getInstitution());
                bf.setDepartment(f.getDepartment());
            } else if (f.getFeeType() == FeeType.Staff) {
                bf.setSpeciality(f.getSpeciality());
                bf.setStaff(f.getStaff());
            }

            bf.setFee(f);
            bf.setFeeAt(new Date());
            bf.setFeeDiscount(0.0);
            bf.setOrderNo(0);
            bf.setPatient(billItemToAddFees.getBill().getPatient());
            if (bf.getPatienEncounter() != null) {
                bf.setPatienEncounter(billItemToAddFees.getBill().getPatientEncounter());
            }

            double d = 0;
            if (foreigner) {
                bf.setFeeValue(f.getFfee());
                bf.setFeeGrossValue(f.getFfee());
            } else {
                bf.setFeeValue(f.getFee());
                bf.setFeeGrossValue(f.getFee());
            }

            if (paymentSchemeDiscount != null) {
                d = bf.getFeeValue() * (paymentSchemeDiscount.getDiscountPercent() / 100);
                bf.setFeeDiscount(d);
                bf.setFeeGrossValue(bf.getFeeGrossValue());
                bf.setFeeValue(bf.getFeeGrossValue() - bf.getFeeDiscount());

            }
            billFeeFacade.create(bf);
            newlyCreatedFees.add(bf);
        }
        return newlyCreatedFees;
    }

    public List<BillFee> saveBillFee(BillEntry e, Bill b, WebUser wu, Payment p) {
        List<BillFee> list = new ArrayList<>();
        for (BillFee bf : e.getLstBillFees()) {
            bf.setCreatedAt(Calendar.getInstance().getTime());
            bf.setCreater(wu);
            bf.setBillItem(e.getBillItem());
            bf.setPatienEncounter(b.getPatientEncounter());
            bf.setPatient(b.getPatient());

            bf.setBill(b);

            if (bf.getId() == null) {
                getBillFeeFacade().create(bf);
            }
            createBillFeePaymentAndPayment(bf, p);
            list.add(bf);
        }

        return list;
    }

    @Inject
    InwardBeanController inwardBean;

    public InwardBeanController getInwardBean() {
        return inwardBean;
    }

    public void setInwardBean(InwardBeanController inwardBean) {
        this.inwardBean = inwardBean;
    }

    public void updateBillItemByBillFee(BillItem billItem) {
        // One query returns all five sums (was five separate queries); same filter, same values.
        String sql = "SELECT sum(b.feeGrossValue), sum(b.feeValue), sum(b.feeMargin), "
                + " sum(b.feeDiscount), sum(b.feeVat) "
                + " FROM BillFee b "
                + " WHERE b.retired=false "
                + " and b.billItem=:bItm ";
        HashMap<String, Object> hm = new HashMap<>();
        hm.put("bItm", billItem);
        List<Object[]> rows = getBillFeeFacade().findRawResultsByJpql(sql, hm, TemporalType.DATE);
        Object[] row = (rows == null || rows.isEmpty()) ? null : rows.get(0);
        applyBillFeeSumsToBillItem(billItem, row);

        getBillItemFacade().edit(billItem);

    }

    /**
     * As {@link #updateBillItemByBillFee}, for a bill item that was read earlier
     * in the same run (not freshly): sets the sums on the in-memory item and
     * writes only the item's own six columns. It does not merge the item, so
     * the item's possibly stale BillFee collection (cascade ALL) cannot
     * overwrite fee rows committed since the item was read (#17562).
     */
    public void updateBillItemByBillFeeColumnsOnly(BillItem billItem) {
        String sql = "SELECT sum(b.feeGrossValue), sum(b.feeValue), sum(b.feeMargin), "
                + " sum(b.feeDiscount), sum(b.feeVat) "
                + " FROM BillFee b "
                + " WHERE b.retired=false "
                + " and b.billItem=:bItm ";
        HashMap<String, Object> hm = new HashMap<>();
        hm.put("bItm", billItem);
        List<Object[]> rows = getBillFeeFacade().findRawResultsByJpql(sql, hm, TemporalType.DATE);
        Object[] row = (rows == null || rows.isEmpty()) ? null : rows.get(0);
        applyBillFeeSumsToBillItem(billItem, row);
        if (billItem.getId() == null) {
            getBillItemFacade().edit(billItem);
            return;
        }
        getBillItemFacade().updateByJpql(BILL_ITEM_SUMS_UPDATE_JPQL, billItemSumsUpdateParameters(billItem));
    }

    /** The six BillItem columns {@link #applyBillFeeSumsToBillItem} sets, and no others. */
    static final String BILL_ITEM_SUMS_UPDATE_JPQL = "UPDATE BillItem b SET b.grossValue=:gross, b.netValue=:net,"
            + " b.marginValue=:margin, b.discount=:discount, b.vat=:vat, b.vatPlusNetValue=:vatPlusNet"
            + " WHERE b.id=:id";

    static Map<String, Object> billItemSumsUpdateParameters(BillItem billItem) {
        Map<String, Object> params = new HashMap<>();
        params.put("gross", billItem.getGrossValue());
        params.put("net", billItem.getNetValue());
        params.put("margin", billItem.getMarginValue());
        params.put("discount", billItem.getDiscount());
        params.put("vat", billItem.getVat());
        params.put("vatPlusNet", billItem.getVatPlusNetValue());
        params.put("id", billItem.getId());
        return params;
    }

    /**
     * Copies the five BillFee sums (gross, net, margin, discount, vat; in that
     * order) onto the bill item. A missing row or a null sum counts as zero,
     * as the former one-query-per-sum code did.
     */
    public static void applyBillFeeSumsToBillItem(BillItem billItem, Object[] sums) {
        billItem.setGrossValue(sumAt(sums, 0));
        billItem.setNetValue(sumAt(sums, 1));
        billItem.setMarginValue(sumAt(sums, 2));
        billItem.setDiscount(sumAt(sums, 3));
        billItem.setVat(sumAt(sums, 4));
        billItem.setVatPlusNetValue(billItem.getNetValue() + billItem.getVat());
    }

    private static double sumAt(Object[] sums, int index) {
        if (sums == null || sums.length <= index || sums[index] == null) {
            return 0.0;
        }
        return ((Number) sums[index]).doubleValue();
    }

    private void savePatientInvestigation(BillEntry billEntry, BillComponent bc, WebUser wu) {
        PatientInvestigation ptIx = new PatientInvestigation();

        ptIx.setCreatedAt(Calendar.getInstance().getTime());
        ptIx.setCreater(wu);

        ptIx.setOrdered(Boolean.TRUE);
        ptIx.setOrderedAt(new Date());
        ptIx.setOrderedBy(sessionController.getLoggedUser());
        ptIx.setOrderedDepartment(billEntry.getBillItem().getBill().getFromDepartment());

        ptIx.setStatus(PatientInvestigationStatus.ORDERED);

        ptIx.setBillItem(billEntry.getBillItem());
        ptIx.setBillComponent(bc);
        ptIx.setPackege(bc.getPackege());
        ptIx.setApproved(Boolean.FALSE);
        ptIx.setCancelled(Boolean.FALSE);
        ptIx.setCollected(Boolean.FALSE);
        ptIx.setDataEntered(Boolean.FALSE);
        ptIx.setInvestigation((Investigation) bc.getItem());
        ptIx.setOutsourced(Boolean.FALSE);
        ptIx.setPatient(billEntry.getBillItem().getBill().getPatient());

        if (billEntry.getBillItem().getBill().getPatientEncounter() != null) {
            ptIx.setEncounter(billEntry.getBillItem().getBill().getPatientEncounter());
        }

        ptIx.setPerformed(Boolean.FALSE);
        ptIx.setPrinted(Boolean.FALSE);
        ptIx.setPrinted(Boolean.FALSE);
        ptIx.setReceived(Boolean.FALSE);

        Department prformingDept = departmentResolver.resolvePerformingDepartment(billEntry.getBillItem().getBill().getDepartment(), billEntry.getBillItem().getItem());
        if (prformingDept == null) {
            // Gracefully fall back to the item’s own department
            prformingDept = billEntry.getBillItem().getItem().getDepartment();
        }
        ptIx.setReceiveDepartment(prformingDept);
        ptIx.setApproveDepartment(prformingDept);
        ptIx.setDataEntryDepartment(prformingDept);
        ptIx.setPrintingDepartment(prformingDept);
        ptIx.setPerformDepartment(prformingDept);
        if (prformingDept != null) {
            ptIx.setPerformInstitution(prformingDept.getInstitution());
        }

        if (billEntry.getBillItem().getItem() == null) {
            JsfUtil.addErrorMessage("No Bill Item Selected");
        } else if (billEntry.getBillItem().getItem().getDepartment() == null) {
            JsfUtil.addErrorMessage("Under administration, add a Department for this investigation " + billEntry.getBillItem().getItem().getName());
        } else if (billEntry.getBillItem().getItem().getDepartment().getInstitution() == null) {
            JsfUtil.addErrorMessage("Under administration, add an Institution for the department " + billEntry.getBillItem().getItem().getDepartment());
        } else if (billEntry.getBillItem().getItem().getDepartment().getInstitution() != wu.getInstitution()) {
            ptIx.setOutsourcedInstitution(billEntry.getBillItem().getItem().getInstitution());
        }

        ptIx.setRetired(false);

        if (ptIx.getId() == null) {
            getPatientInvestigationFacade().create(ptIx);
        }

        try {
            if (configOptionApplicationController.getBooleanValueByKey("Lab Test History Enabled", false)) {
                labTestHistoryController.addBillingHistory(ptIx, sessionController.getDepartment());
            }
        } catch (Exception e) {
        }

    }

    public void saveBillComponent(BillEntry billEntry, Bill bill, WebUser user) {
        for (BillComponent bc : billEntry.getLstBillComponents()) {

            bc.setCreatedAt(Calendar.getInstance().getTime());
            bc.setCreater(user);

            bc.setDepartment(bill.getDepartment());
            bc.setInstitution(bill.getDepartment().getInstitution());

            bc.setBill(bill);

            if (bc.getId() == null) {
                getBillComponentFacade().create(bc);
            }

            if (bc.getItem() instanceof Investigation) {
                savePatientInvestigation(billEntry, bc, user);
            }

        }
    }

    public void saveBillComponentForOpdBill(BillEntry billEntry, Bill bill, WebUser user) {
        for (BillComponent bc : billEntry.getLstBillComponents()) {

            bc.setCreatedAt(Calendar.getInstance().getTime());
            bc.setCreater(user);

            bc.setDepartment(bill.getDepartment());
            bc.setInstitution(bill.getDepartment().getInstitution());

            bc.setBill(bill);

            if (bc.getId() == null) {
                getBillComponentFacade().create(bc);
            }

            if (bc.getItem() instanceof Investigation) {
                savePatientInvestigation(billEntry, bc, user);
            }

        }
    }

    public List<BillComponent> billComponentsFromBillItem(BillItem billItem) {
        String sql;
        List<BillComponent> t = new ArrayList<>();
        BillComponent b;
        if (billItem.getItem() instanceof Packege) {
            sql = "Select i from PackageItem p join p.item i "
                    + " where p.packege.id = " + billItem.getItem().getId();
            List<Item> packageItems = getItemFacade().findByJpql(sql);
            for (Item i : packageItems) {
                b = new BillComponent();
                BillItem bit = new BillItem();
                b.setBillItem(bit);
                b.setCreatedAt(new Date());
                b.setItem(i);
                b.setName(i.getName());
                b.setPackege((Packege) billItem.getItem());
                b.setStaff(i.getStaff());
                b.setSpeciality(i.getSpeciality());
                t.add(b);
            }

        } else {
            b = new BillComponent();
            b.setBillItem(billItem);
            b.setCreatedAt(new Date());
            b.setItem(billItem.getItem());
            //////System.out.println("Bill Item is " + billItem.getItem());
            b.setName(billItem.getItem().getName());
            b.setPackege(null);
            b.setStaff(billItem.getItem().getStaff());
            b.setSpeciality(billItem.getItem().getSpeciality());
            t.add(b);
        }

        return t;
    }

    public Double billItemRate(BillEntry billEntry) {
        Double temTot = 0.0;
        for (BillFee f : billEntry.getLstBillFees()) {
            temTot += f.getFeeValue();
        }
        return temTot;
    }

    public List<BillSession> billSessionsfromBillItem(BillItem billItem) {
        //TODO: Create Logic
        return null;
    }

    public Double calBillItemMargin(BillEntry billEntry) {
        Double marginTot = 0.0;
        for (BillFee f : billEntry.getLstBillFees()) {
            marginTot += f.getFeeMargin();
        }
        return marginTot;
    }

    public List<BillFee> billFeefromBillItemPackage(BillItem billItem, Item packege) {
        List<BillFee> t = new ArrayList<>();
        BillFee f;
        String sql;
        sql = "Select f from PackageFee f where f.retired=false and f.packege.id=" + packege.getId()
                + " and f.item.id = " + billItem.getItem().getId();
        List<PackageFee> packFee = getPackageFeeFacade().findByJpql(sql);
        for (Fee i : packFee) {
            f = new BillFee();
            f.setFee(i);
            f.setFeeValue(i.getFee());
            f.setFeeGrossValue(i.getFee());
            //      //////System.out.println("Fee Value is " + f.getFeeValue());
            // f.setBill(billItem.getBill());
            f.setBillItem(billItem);
            f.setCreatedAt(new Date());
            if (billItem.getItem().getDepartment() != null) {
                f.setDepartment(billItem.getItem().getDepartment());
            } else {
                //  f.setDepartment(billItem.getBill().getDepartment());
            }
            if (billItem.getItem().getInstitution() != null) {
                f.setInstitution(billItem.getItem().getInstitution());
            } else {
                //   f.setInstitution(billItem.getBill().getDepartment().getInstitution());
            }
            if (i.getStaff() != null) {
                f.setStaff(i.getStaff());
            } else {
                f.setStaff(null);
            }
            f.setSpeciality(i.getSpeciality());
            t.add(f);

        }
        return t;
    }

    public List<Fee> getMedicalPackageFee(Item packege, Item item) {
        String sql;
        sql = "Select f from MedicalPackageFee f where f.retired=false and f.packege.id=" + packege.getId() + " and f.item.id = " + item.getId();
        return getFeeFacade().findByJpql(sql);
    }

    public List<Fee> getPackageFee(Item packege, Item item) {
        String sql;
        sql = "Select f from PackageFee f where f.retired=false and f.packege.id=" + packege.getId() + " and f.item.id = " + item.getId();
        return getFeeFacade().findByJpql(sql);
    }

    public List<BillFee> billFeefromBillItemMedicalPackage(BillItem billItem, Item packege) {
        List<BillFee> t = new ArrayList<>();
        BillFee f;
        String sql;
        sql = "Select f from MedicalPackageFee f where f.retired=false and f.packege.id=" + packege.getId() + " and f.item.id = " + billItem.getItem().getId();
        List<PackageFee> packFee = getPackageFeeFacade().findByJpql(sql);
        for (Fee i : packFee) {
            f = new BillFee();
            f.setFee(i);
            f.setFeeValue(i.getFee());
            f.setFeeGrossValue(i.getFee());
            f.setBillItem(billItem);
            f.setCreatedAt(new Date());
            if (billItem.getItem().getDepartment() != null) {
                f.setDepartment(billItem.getItem().getDepartment());
            } else {
                //  f.setDepartment(billItem.getBill().getDepartment());
            }
            if (billItem.getItem().getInstitution() != null) {
                f.setInstitution(billItem.getItem().getInstitution());
            } else {
                //   f.setInstitution(billItem.getBill().getDepartment().getInstitution());
            }
            if (i.getStaff() != null) {
                f.setStaff(i.getStaff());
            } else {
                f.setStaff(null);
            }
            f.setSpeciality(i.getSpeciality());
            t.add(f);

        }
        return t;
    }

    public List<BillFeeBundleEntry> bundleFeesByName(List<BillFee> fs) {
        Map<String, BillFeeBundleEntry> map = new HashMap<>();
        for (BillFee f : fs) {
            String name = f.getFee().getName().toLowerCase();
            if (!map.containsKey(name)) {
                BillFeeBundleEntry entry = new BillFeeBundleEntry();
                entry.setSelectedBillFee(f);
                entry.setAvailableBillFees(new ArrayList<>());
                map.put(name, entry);
            }
            map.get(name).getAvailableBillFees().add(f);
        }
        return new ArrayList<>(map.values());
    }

    public List<BillFee> billFeesSelected(List<BillFeeBundleEntry> bundledBillFees) {
        List<BillFee> selectedFees = new ArrayList<>();
        for (BillFeeBundleEntry entry : bundledBillFees) {
            if (entry.getSelectedBillFee() != null) {
                selectedFees.add(entry.getSelectedBillFee());
            }
        }
        return selectedFees;
    }

    public List<BillFee> billFeefromBillItem(BillItem billItem) {
        return baseBillFeefromBillItem(billItem);
    }

    @Deprecated // Use BillService > fetchBillFees(BillItem bi)
    public List<BillFee> findSavedBillFeefromBillItem(BillItem billItem) {
        String jpql = "select bf "
                + "from BillFee bf "
                + " where bf.retired=:ret "
                + " and bf.billItem=:bi";
        Map m = new HashMap();
        m.put("bi", billItem);
        m.put("ret", false);
        return billFeeFacade.findByJpql(jpql, m);
    }

    public List<BillFee> BillFeefromBillItemByForInstitution(BillItem billItem) {
        return forInstitutionBillFeesFromBillItem(billItem, sessionController.getInstitution());
    }

    public List<BillFee> billFeefromBillItem(BillItem billItem, Institution forInstitution, Category forCategory) {
        List<BillFee> billFees = billFeefromBillItem(billItem, forInstitution);

        if (billFees == null || billFees.isEmpty()) {
            billFees = billFeefromBillItem(billItem, forCategory);
        }
        if (billFees == null || billFees.isEmpty()) {
            billFees = baseBillFeefromBillItem(billItem);
        }

        return billFees;
    }

    public List<BillFee> billFeefromBillItem(BillItem billItem, Category forCategory) {
        List<BillFee> t = new ArrayList<>();
        BillFee f;
        String jpql;
        Map params = new HashMap();
        if (billItem.getItem() instanceof Packege) {
            jpql = "Select i from PackageItem p join p.item i where p.retired=false and p.packege.id = " + billItem.getItem().getId();
            List<Item> packageItems = getItemFacade().findByJpql(jpql);
            for (Item pi : packageItems) {
                jpql = "Select f "
                        + " from PackageFee f "
                        + " where f.retired=:ret"
                        + " and f.packege=:packege"
                        + " and f.item=:item ";
                if (forCategory != null) {
                    jpql += " and f.forCategory=:fc ";
                    params.put("fc", forCategory);
                } else {
                    jpql += " and f.forCategory is null ";
                }
                jpql += " and f.forInstitution is null ";
                params.put("ret", false);
                params.put("packege", billItem.getItem());
                params.put("item", billItem.getItem());
                List<PackageFee> packFee = getPackageFeeFacade().findByJpql(jpql, params);
                for (Fee i : packFee) {
                    f = new BillFee();
                    f.setFee(i);
                    f.setFeeValue(i.getFee());
                    f.setFeeGrossValue(i.getFee());
                    //  f.setBill(billItem.getBill());
                    f.setBillItem(billItem);
                    f.setCreatedAt(new Date());
                    if (pi.getDepartment() != null) {
                        if (i.getFeeType() == FeeType.CollectingCentre && collectingCentreBillController.getCollectingCentre() != null) {
                            f.setDepartment(departmentController.getDefaultDepatrment(collectingCentreBillController.getCollectingCentre()));
                        } else {
                            f.setDepartment(pi.getDepartment());
                        }

                    } else {
                        // f.setDepartment(billItem.getBill().getDepartment());
                    }
                    if (pi.getInstitution() != null) {
                        if (i.getFeeType() == FeeType.CollectingCentre && collectingCentreBillController.getCollectingCentre() != null) {
                            f.setInstitution(collectingCentreBillController.getCollectingCentre());
                        } else {
                            f.setInstitution(pi.getInstitution());
                        }

                    } else {
                        // f.setInstitution(billItem.getBill().getDepartment().getInstitution());
                    }
                    if (i.getStaff() != null) {
                        f.setStaff(i.getStaff());
                    } else {
                        f.setStaff(null);
                    }
                    f.setSpeciality(i.getSpeciality());
                    f.setStaff(i.getStaff());

                    if (f.getBillItem().getItem().isVatable()) {
                        if (!(f.getFee().getFeeType() == FeeType.CollectingCentre && collectingCentreBillController.getCollectingCentre() != null)) {
                            f.setFeeVat(f.getFeeValue() * f.getBillItem().getItem().getVatPercentage() / 100);
                        }
                    }

                    f.setFeeVatPlusValue(f.getFeeValue() + f.getFeeVat());

                    t.add(f);

                }
            }
        } else {
            jpql = "Select f "
                    + " from ItemFee f "
                    + " where f.retired=:ret "
                    + " and f.item=:item ";
            if (forCategory != null) {
                jpql += " and f.forCategory=:fc ";
                params.put("fc", forCategory);
            } else {
                jpql += " and f.forCategory is null ";
            }
            jpql += " and f.forInstitution is null ";
            params.put("ret", false);
            params.put("item", billItem.getItem());

            List<ItemFee> itemFee = getItemFeeFacade().findByJpql(jpql, params);
            for (Fee i : itemFee) {
                f = new BillFee();
                f.setFee(i);
                f.setFeeValue(i.getFee() * billItem.getQty());
                f.setFeeGrossValue(i.getFee() * billItem.getQty());
                //////System.out.println("Fee Value is " + f.getFeeValue());
                // f.setBill(billItem.getBill());
                f.setBillItem(billItem);
                f.setCreatedAt(new Date());
                if (billItem.getItem().getDepartment() != null) {
                    if (i.getFeeType() == FeeType.CollectingCentre && collectingCentreBillController.getCollectingCentre() != null) {
                        f.setDepartment(departmentController.getDefaultDepatrment(collectingCentreBillController.getCollectingCentre()));
                    } else {
                        f.setDepartment(billItem.getItem().getDepartment());
                    }
                } else {
                    //  f.setDepartment(billItem.getBill().getDepartment());
                }
                if (billItem.getItem().getInstitution() != null) {
                    if (i.getFeeType() == FeeType.CollectingCentre && collectingCentreBillController.getCollectingCentre() != null) {
                        f.setInstitution(collectingCentreBillController.getCollectingCentre());
                    } else {
                        f.setInstitution(billItem.getItem().getInstitution());
                    }
                } else {
                    //   f.setInstitution(billItem.getBill().getDepartment().getInstitution());
                }
                if (i.getStaff() != null) {
                    f.setStaff(i.getStaff());
                } else {
                    f.setStaff(null);
                }
                f.setSpeciality(i.getSpeciality());

                if (f.getBillItem().getItem().isVatable()) {
                    if (!(f.getFee().getFeeType() == FeeType.CollectingCentre && collectingCentreBillController.getCollectingCentre() != null)) {
                        f.setFeeVat(f.getFeeValue() * f.getBillItem().getItem().getVatPercentage() / 100);
                    }
                }

                f.setFeeVatPlusValue(f.getFeeValue() + f.getFeeVat());

                t.add(f);
            }
        }
        return t;
    }

    public List<BillFee> billFeefromBillItem(BillItem billItem, Institution forInstitution) {
        List<BillFee> t = new ArrayList<>();
        BillFee f;
        String jpql;
        Map params = new HashMap();
        if (billItem.getItem() instanceof Packege) {
            jpql = "Select i from PackageItem p join p.item i where p.retired=false and p.packege.id = " + billItem.getItem().getId();
            List<Item> packageItems = getItemFacade().findByJpql(jpql);
            for (Item pi : packageItems) {
                jpql = "Select f "
                        + " from PackageFee f "
                        + " where f.retired=:ret"
                        + " and f.packege=:packege"
                        + " and f.item=:item ";
                if (forInstitution != null) {
                    jpql += " and f.forInstitution=:fi ";
                    params.put("fi", forInstitution);
                } else {
                    jpql += " and f.forInstitution is null ";
                }
                jpql += " and f.forCategory is null ";
                params.put("ret", false);
                params.put("packege", billItem.getItem());
                params.put("item", billItem.getItem());
                List<PackageFee> packFee = getPackageFeeFacade().findByJpql(jpql, params);
                for (Fee i : packFee) {
                    f = new BillFee();
                    f.setFee(i);
                    f.setFeeValue(i.getFee());
                    f.setFeeGrossValue(i.getFee());
                    //  f.setBill(billItem.getBill());
                    f.setBillItem(billItem);
                    f.setCreatedAt(new Date());
                    if (pi.getDepartment() != null) {
                        if (i.getFeeType() == FeeType.CollectingCentre && collectingCentreBillController.getCollectingCentre() != null) {
                            f.setDepartment(departmentController.getDefaultDepatrment(collectingCentreBillController.getCollectingCentre()));
                        } else {
                            f.setDepartment(pi.getDepartment());
                        }

                    } else {
                        // f.setDepartment(billItem.getBill().getDepartment());
                    }
                    if (pi.getInstitution() != null) {
                        if (i.getFeeType() == FeeType.CollectingCentre && collectingCentreBillController.getCollectingCentre() != null) {
                            f.setInstitution(collectingCentreBillController.getCollectingCentre());
                        } else {
                            f.setInstitution(pi.getInstitution());
                        }

                    } else {
                        // f.setInstitution(billItem.getBill().getDepartment().getInstitution());
                    }
                    if (i.getStaff() != null) {
                        f.setStaff(i.getStaff());
                    } else {
                        f.setStaff(null);
                    }
                    f.setSpeciality(i.getSpeciality());
                    f.setStaff(i.getStaff());

                    if (f.getBillItem().getItem().isVatable()) {
                        if (!(f.getFee().getFeeType() == FeeType.CollectingCentre && collectingCentreBillController.getCollectingCentre() != null)) {
                            f.setFeeVat(f.getFeeValue() * f.getBillItem().getItem().getVatPercentage() / 100);
                        }
                    }

                    f.setFeeVatPlusValue(f.getFeeValue() + f.getFeeVat());

                    t.add(f);

                }
            }
        } else {
            jpql = "Select f "
                    + " from ItemFee f "
                    + " where f.retired=:ret "
                    + " and f.item=:item ";
            if (forInstitution != null) {
                jpql += " and f.forInstitution=:fi ";
                params.put("fi", forInstitution);
            } else {
                jpql += " and f.forInstitution is null ";
            }
            jpql += " and f.forCategory is null ";
            params.put("ret", false);
            params.put("item", billItem.getItem());

            List<ItemFee> itemFee = getItemFeeFacade().findByJpql(jpql, params);
            for (Fee i : itemFee) {
                f = new BillFee();
                f.setFee(i);
                f.setFeeValue(i.getFee() * billItem.getQty());
                f.setFeeGrossValue(i.getFee() * billItem.getQty());
                //////System.out.println("Fee Value is " + f.getFeeValue());
                // f.setBill(billItem.getBill());
                f.setBillItem(billItem);
                f.setCreatedAt(new Date());
                if (billItem.getItem().getDepartment() != null) {
                    if (i.getFeeType() == FeeType.CollectingCentre && collectingCentreBillController.getCollectingCentre() != null) {
                        f.setDepartment(departmentController.getDefaultDepatrment(collectingCentreBillController.getCollectingCentre()));
                    } else {
                        f.setDepartment(billItem.getItem().getDepartment());
                    }
                } else {
                    //  f.setDepartment(billItem.getBill().getDepartment());
                }
                if (billItem.getItem().getInstitution() != null) {
                    if (i.getFeeType() == FeeType.CollectingCentre && collectingCentreBillController.getCollectingCentre() != null) {
                        f.setInstitution(collectingCentreBillController.getCollectingCentre());
                    } else {
                        f.setInstitution(billItem.getItem().getInstitution());
                    }
                } else {
                    //   f.setInstitution(billItem.getBill().getDepartment().getInstitution());
                }
                if (i.getStaff() != null) {
                    f.setStaff(i.getStaff());
                } else {
                    f.setStaff(null);
                }
                f.setSpeciality(i.getSpeciality());

                if (f.getBillItem().getItem().isVatable()) {
                    if (!(f.getFee().getFeeType() == FeeType.CollectingCentre && collectingCentreBillController.getCollectingCentre() != null)) {
                        f.setFeeVat(f.getFeeValue() * f.getBillItem().getItem().getVatPercentage() / 100);
                    }
                }

                f.setFeeVatPlusValue(f.getFeeValue() + f.getFeeVat());

                t.add(f);
            }
        }
        return t;
    }

    public List<BillFee> billFeefromBillItemForCollectingCenter(BillItem billItem, Institution collectingCenter) {
        List<BillFee> t = new ArrayList<>();
        BillFee feeForCollectingCenter;
        BillFee feeForInstitution;
        String jpql;

        Map params = new HashMap();
        if (billItem.getItem() instanceof Packege) {
            jpql = "Select i from PackageItem p join p.item i where p.retired=false and p.packege.id = " + billItem.getItem().getId();
            List<Item> packageItems = getItemFacade().findByJpql(jpql);
            for (Item pi : packageItems) {
                jpql = "Select f "
                        + " from PackageFee f "
                        + " where f.retired=:ret"
                        + " and f.packege=:packege"
                        + " and f.item=:item ";
                if (collectingCenter != null) {
                    jpql += " and f.forInstitution=:fi ";
                    params.put("fi", collectingCenter);
                } else {
                    jpql += " and f.forInstitution is null ";
                }
                jpql += " and f.forCategory is null ";
                params.put("ret", false);
                params.put("packege", billItem.getItem());
                params.put("item", billItem.getItem());
                List<PackageFee> packFee = getPackageFeeFacade().findByJpql(jpql, params);
                //System.out.println("packFee jpql = " + jpql);
                //System.out.println("packFee m = " + params);
                for (Fee i : packFee) {
                    double originalFeeValue;
                    double institutionFeeValue;
                    double collectingCenterFeeValue;
                    originalFeeValue = i.getFee();
                    collectingCenterFeeValue = originalFeeValue * collectingCenter.getPercentage() / 100;
                    institutionFeeValue = originalFeeValue - collectingCenterFeeValue;

                    feeForCollectingCenter = new BillFee();
                    feeForCollectingCenter.setFee(i);
                    feeForCollectingCenter.setFeeValue(collectingCenterFeeValue);
                    feeForCollectingCenter.setFeeGrossValue(collectingCenterFeeValue);
                    feeForCollectingCenter.setInstitution(collectingCenter);
                    feeForCollectingCenter.setBillItem(billItem);
                    feeForCollectingCenter.setCreatedAt(new Date());
                    feeForCollectingCenter.setDepartment(departmentController.getDefaultDepatrment(collectingCenter));
                    feeForCollectingCenter.setSpeciality(i.getSpeciality());
                    feeForCollectingCenter.setStaff(i.getStaff());
                    if (feeForCollectingCenter.getBillItem().getItem().isVatable()) {
                        if (!(feeForCollectingCenter.getFee().getFeeType() == FeeType.CollectingCentre && collectingCentreBillController.getCollectingCentre() != null)) {
                            feeForCollectingCenter.setFeeVat(feeForCollectingCenter.getFeeValue() * feeForCollectingCenter.getBillItem().getItem().getVatPercentage() / 100);
                        }
                    }

                    feeForCollectingCenter.setFeeVatPlusValue(feeForCollectingCenter.getFeeValue() + feeForCollectingCenter.getFeeVat());

                    t.add(feeForCollectingCenter);

                }
            }
        } else {
            jpql = "Select f "
                    + " from ItemFee f "
                    + " where f.retired=:ret "
                    + " and f.item=:item ";

            jpql += " and f.forInstitution=:fi ";
            params.put("fi", collectingCenter);
            jpql += " and f.forCategory is null ";
            params.put("ret", false);
            params.put("item", billItem.getItem());
            List<ItemFee> itemFees = getItemFeeFacade().findByJpql(jpql, params);

            itemFees = itemFeeManager.fillFees(billItem.getItem(), collectingCenter);

            if (itemFees == null || itemFees.isEmpty()) {
                params = new HashedMap();
                jpql = "Select f "
                        + " from ItemFee f "
                        + " where f.retired=:ret "
                        + " and f.item=:item "
                        + " and f.forCategory=:cat ";
                jpql += " and f.forInstitution is null ";
                params.put("ret", false);
                params.put("cat", collectingCenter.getFeeListType());
                params.put("item", billItem.getItem());
                itemFees = getItemFeeFacade().findByJpql(jpql, params);
                itemFees = itemFeeManager.fillFees(billItem.getItem(), collectingCenter.getFeeListType());
            }

            for (Fee i : itemFees) {
                double originalFeeValue;
                double institutionFeeValue;
                double collectingCenterFeeValue;
                originalFeeValue = i.getFee();
                collectingCenterFeeValue = originalFeeValue * collectingCenter.getPercentage() / 100;
                institutionFeeValue = originalFeeValue - collectingCenterFeeValue;

                feeForCollectingCenter = new BillFee();
                feeForCollectingCenter.setFee(i);
                feeForCollectingCenter.setFeeValue(collectingCenterFeeValue * billItem.getQty());
                feeForCollectingCenter.setFeeGrossValue(collectingCenterFeeValue * billItem.getQty());
                feeForCollectingCenter.setInstitution(collectingCenter);
                feeForCollectingCenter.setBillItem(billItem);
                feeForCollectingCenter.setCreatedAt(new Date());
                feeForCollectingCenter.setStaff(i.getStaff());
                feeForCollectingCenter.setSpeciality(i.getSpeciality());

                feeForInstitution = new BillFee();
                feeForInstitution.setFee(i);
                feeForInstitution.setFeeValue(i.getFee() - collectingCenterFeeValue);
                feeForInstitution.setFeeGrossValue(i.getFee() - collectingCenterFeeValue);
                feeForInstitution.setInstitution(i.getInstitution());
                feeForInstitution.setDepartment(i.getDepartment());
                feeForInstitution.setBillItem(billItem);
                feeForInstitution.setCreatedAt(new Date());
                feeForInstitution.setStaff(i.getStaff());
                feeForInstitution.setSpeciality(i.getSpeciality());

                t.add(feeForCollectingCenter);
                t.add(feeForInstitution);
            }
        }
        return t;
    }

    public List<BillFee> baseBillFeefromBillItem(BillItem billItem) {
        List<BillFee> t = new ArrayList<>();
        BillFee f;
        String jpql;
        Map params = new HashMap();
        if (billItem.getItem() instanceof Packege) {
            jpql = "Select i from PackageItem p join p.item i where p.retired=false and p.packege.id = " + billItem.getItem().getId();
            List<Item> packageItems = getItemFacade().findByJpql(jpql);
            for (Item pi : packageItems) {
                jpql = "Select f "
                        + " from PackageFee f "
                        + " where f.retired=:ret"
                        + " and f.packege=:packege"
                        + " and f.item=:item "
                        + " and f.forCategory is null "
                        + " and f.forInstitution is null ";
                params.put("ret", false);
                params.put("packege", billItem.getItem());
                params.put("item", billItem.getItem());
                List<PackageFee> packFee = getPackageFeeFacade().findByJpql(jpql, params);
                for (Fee i : packFee) {
                    f = new BillFee();
                    f.setFee(i);
                    f.setFeeValue(i.getFee());
                    f.setFeeGrossValue(i.getFee());
                    //  f.setBill(billItem.getBill());
                    f.setBillItem(billItem);
                    f.setCreatedAt(new Date());
                    if (pi.getDepartment() != null) {
                        if (i.getFeeType() == FeeType.CollectingCentre && collectingCentreBillController.getCollectingCentre() != null) {
                            f.setDepartment(departmentController.getDefaultDepatrment(collectingCentreBillController.getCollectingCentre()));
                        } else {
                            f.setDepartment(pi.getDepartment());
                        }

                    } else {
                        // f.setDepartment(billItem.getBill().getDepartment());
                    }
                    if (pi.getInstitution() != null) {
                        if (i.getFeeType() == FeeType.CollectingCentre && collectingCentreBillController.getCollectingCentre() != null) {
                            f.setInstitution(collectingCentreBillController.getCollectingCentre());
                        } else {
                            f.setInstitution(pi.getInstitution());
                        }

                    } else {
                        // f.setInstitution(billItem.getBill().getDepartment().getInstitution());
                    }
                    if (i.getStaff() != null) {
                        f.setStaff(i.getStaff());
                    } else {
                        f.setStaff(null);
                    }
                    f.setSpeciality(i.getSpeciality());
                    f.setStaff(i.getStaff());

                    if (f.getBillItem().getItem().isVatable()) {
                        if (!(f.getFee().getFeeType() == FeeType.CollectingCentre && collectingCentreBillController.getCollectingCentre() != null)) {
                            f.setFeeVat(f.getFeeValue() * f.getBillItem().getItem().getVatPercentage() / 100);
                        }
                    }

                    f.setFeeVatPlusValue(f.getFeeValue() + f.getFeeVat());

                    t.add(f);

                }
            }
        } else {
            jpql = "Select f "
                    + " from ItemFee f "
                    + " where f.retired=:ret "
                    + " and f.item=:item "
                    + " and f.forCategory is null "
                    + " and f.forInstitution is null ";
            params.put("ret", false);
            params.put("item", billItem.getItem());

            List<ItemFee> itemFee = getItemFeeFacade().findByJpql(jpql, params);
            for (Fee i : itemFee) {
                f = new BillFee();
                f.setFee(i);
                f.setFeeValue(i.getFee() * billItem.getQty());
                f.setFeeGrossValue(i.getFee() * billItem.getQty());
                //////System.out.println("Fee Value is " + f.getFeeValue());
                // f.setBill(billItem.getBill());
                f.setBillItem(billItem);
                f.setCreatedAt(new Date());
                if (billItem.getItem().getDepartment() != null) {
                    if (i.getFeeType() == FeeType.CollectingCentre && collectingCentreBillController.getCollectingCentre() != null) {
                        f.setDepartment(departmentController.getDefaultDepatrment(collectingCentreBillController.getCollectingCentre()));
                    } else {
                        f.setDepartment(billItem.getItem().getDepartment());
                    }
                } else {
                    //  f.setDepartment(billItem.getBill().getDepartment());
                }
                if (billItem.getItem().getInstitution() != null) {
                    if (i.getFeeType() == FeeType.CollectingCentre && collectingCentreBillController.getCollectingCentre() != null) {
                        f.setInstitution(collectingCentreBillController.getCollectingCentre());
                    } else {
                        f.setInstitution(billItem.getItem().getInstitution());
                    }
                } else {
                    //   f.setInstitution(billItem.getBill().getDepartment().getInstitution());
                }
                if (i.getStaff() != null) {
                    f.setStaff(i.getStaff());
                } else {
                    f.setStaff(null);
                }
                f.setSpeciality(i.getSpeciality());

                if (f.getBillItem().getItem().isVatable()) {
                    if (!(f.getFee().getFeeType() == FeeType.CollectingCentre && collectingCentreBillController.getCollectingCentre() != null)) {
                        f.setFeeVat(f.getFeeValue() * f.getBillItem().getItem().getVatPercentage() / 100);
                    }
                }

                f.setFeeVatPlusValue(f.getFeeValue() + f.getFeeVat());

                t.add(f);
            }
        }
        return t;
    }

    public List<BillFee> fetchBillFees(Bill bill) {
        List<BillFee> fetchingBillFees;
        String jpql;
        Map params = new HashMap();
        jpql = "Select bf "
                + " from BillFee bf "
                + "where bf.bill=:bill "
                + "order by bf.billItem.id";
        params.put("bill", bill);
        fetchingBillFees = billFeeFacade.findByJpql(jpql, params);
        return fetchingBillFees;
    }

    public List<BillFee> fetchBillFees(BillItem billItem) {
        List<BillFee> fetchingBillFees;
        String jpql;
        Map params = new HashMap();
        jpql = "Select bf "
                + " from BillFee bf "
                + "where bf.billItem=:bi "
                + "order by bf.billItem.id";
        params.put("bi", billItem);
        fetchingBillFees = billFeeFacade.findByJpql(jpql, params);
        return fetchingBillFees;
    }

    public List<BillComponent> fetchBillComponents(Bill bill) {
        List<BillComponent> fetchingBillComponents;
        String jpql;
        Map params = new HashMap();
        jpql = "Select bc "
                + " from BillComponent bc "
                + "where bc.bill=:bill "
                + "order by bc.id";
        params.put("bill", bill);
        fetchingBillComponents = billComponentFacade.findByJpql(jpql, params);
        return fetchingBillComponents;
    }

    public List<Payment> fetchBillPayments(Bill bill) {
        List<Payment> fetchingBillComponents;
        String jpql;
        Map params = new HashMap();
        jpql = "Select p "
                + " from Payment p "
                + " LEFT JOIN FETCH p.bank "
                + " LEFT JOIN FETCH p.institution "
                + " LEFT JOIN FETCH p.creditCompany "
                + " where p.bill=:bill "
                + " order by p.id";
        params.put("bill", bill);
        fetchingBillComponents = paymentFacade.findByJpql(jpql, params);

        // Debug: Print payment details
        System.out.println("=== BillBeanController.fetchBillPayments DEBUG ===");
        System.out.println("Bill ID: " + (bill != null ? bill.getId() : "null"));
        System.out.println("Found payments count: " + (fetchingBillComponents != null ? fetchingBillComponents.size() : "null"));
        if (fetchingBillComponents != null) {
            for (int i = 0; i < fetchingBillComponents.size(); i++) {
                Payment p = fetchingBillComponents.get(i);
                System.out.println("Payment[" + i + "] ID: " + p.getId());
                System.out.println("Payment[" + i + "] Method: " + p.getPaymentMethod());
                System.out.println("Payment[" + i + "] Bank: " + (p.getBank() != null ? p.getBank().getName() + " (ID: " + p.getBank().getId() + ")" : "null"));
                System.out.println("Payment[" + i + "] Institution: " + (p.getInstitution() != null ? p.getInstitution().getName() + " (ID: " + p.getInstitution().getId() + ")" : "null"));
                System.out.println("Payment[" + i + "] ReferenceNo: " + p.getReferenceNo());
            }
        }
        System.out.println("=== END fetchBillPayments DEBUG ===");

        return fetchingBillComponents;
    }

    /**
     * Generate bill fees for the given bill item limited to the specified
     * institution.
     *
     * @param billItem the bill item to process
     * @param forIns the institution for which fees should be calculated
     * @return calculated bill fees
     * @throws IllegalArgumentException if {@code forIns} is {@code null}
     */
    public List<BillFee> forInstitutionBillFeesFromBillItem(BillItem billItem, Institution forIns) {
        if (forIns == null) {
            throw new IllegalArgumentException("forIns must be specified");
        }
        return calculateBillFees(billItem, forIns, null);
    }

    /**
     * Generate bill fees for the given bill item limited to the specified
     * department.
     *
     * @param billItem the bill item to process
     * @param forDep the department for which fees should be calculated
     * @return calculated bill fees
     * @throws IllegalArgumentException if {@code forDep} is {@code null}
     */
    public List<BillFee> forDepartmentBillFeesFromBillItem(BillItem billItem, Department forDep) {
        if (forDep == null) {
            throw new IllegalArgumentException("forDep must be specified");
        }
        return calculateBillFees(billItem, null, forDep);
    }

    /**
     * Core fee calculation logic used by the institution/department specific
     * helpers.
     *
     * @param billItem the bill item to process
     * @param forIns institution to limit fees, or {@code null}
     * @param forDep department to limit fees, or {@code null}
     * @return list of calculated bill fees
     */
    private List<BillFee> calculateBillFees(BillItem billItem, Institution forIns, Department forDep) {
        List<BillFee> t = new ArrayList<>();
        BillFee f;
        String jpql;
        Map params = new HashMap();
        if (billItem.getItem() instanceof Packege) {
            jpql = "Select i from PackageItem p join p.item i where p.retired=false and p.packege.id = " + billItem.getItem().getId();
            List<Item> packageItems = getItemFacade().findByJpql(jpql);
            for (Item pi : packageItems) {
                jpql = "Select f "
                        + " from PackageFee f "
                        + " where f.retired=:ret"
                        + " and f.packege=:packege"
                        + " and f.item=:item "
                        + " and f.forCategory is null "
                        + " and f.forInstitution is null ";
                params.put("ret", false);
                params.put("packege", billItem.getItem());
                params.put("item", billItem.getItem());
                List<PackageFee> packFee = getPackageFeeFacade().findByJpql(jpql, params);
                for (Fee i : packFee) {
                    f = new BillFee();
                    f.setFee(i);
                    f.setFeeValue(i.getFee());
                    f.setFeeGrossValue(i.getFee());
                    f.setBillItem(billItem);
                    f.setCreatedAt(new Date());
                    if (pi.getDepartment() != null) {
                        if (i.getFeeType() == FeeType.CollectingCentre && collectingCentreBillController.getCollectingCentre() != null) {
                            f.setDepartment(departmentController.getDefaultDepatrment(collectingCentreBillController.getCollectingCentre()));
                        } else {
                            f.setDepartment(pi.getDepartment());
                        }

                    } else {
                        // f.setDepartment(billItem.getBill().getDepartment());
                    }
                    if (pi.getInstitution() != null) {
                        if (i.getFeeType() == FeeType.CollectingCentre && collectingCentreBillController.getCollectingCentre() != null) {
                            f.setInstitution(collectingCentreBillController.getCollectingCentre());
                        } else {
                            f.setInstitution(pi.getInstitution());
                        }

                    } else {
                        // f.setInstitution(billItem.getBill().getDepartment().getInstitution());
                    }
                    if (i.getStaff() != null) {
                        f.setStaff(i.getStaff());
                    } else {
                        f.setStaff(null);
                    }
                    f.setSpeciality(i.getSpeciality());
                    f.setStaff(i.getStaff());

                    if (f.getBillItem().getItem().isVatable()) {
                        if (!(f.getFee().getFeeType() == FeeType.CollectingCentre && collectingCentreBillController.getCollectingCentre() != null)) {
                            f.setFeeVat(f.getFeeValue() * f.getBillItem().getItem().getVatPercentage() / 100);
                        }
                    }

                    f.setFeeVatPlusValue(f.getFeeValue() + f.getFeeVat());

                    t.add(f);

                }
            }
        } else {
            jpql = "Select f "
                    + " from ItemFee f "
                    + " where f.retired=:ret "
                    + " and f.item=:item "
                    + " and f.forCategory is null ";
            if (forIns != null) {
                jpql += " and f.forDepartment is null "
                        + " and f.forInstitution=:forIns ";
            } else {
                jpql += " and f.forInstitution is null "
                        + " and f.forDepartment=:forDep ";
            }
            params.put("ret", false);
            params.put("item", billItem.getItem());
            if (forIns != null) {
                params.put("forIns", forIns);
            } else {
                params.put("forDep", forDep);
            }

            List<ItemFee> itemFee = getItemFeeFacade().findByJpql(jpql, params);

            for (Fee i : itemFee) {
                f = new BillFee();
                f.setFee(i);
                f.setFeeValue(i.getFee() * billItem.getQty());
                f.setFeeGrossValue(i.getFee() * billItem.getQty());
                f.setBillItem(billItem);
                f.setCreatedAt(new Date());
                if (billItem.getItem().getDepartment() != null) {
                    if (i.getFeeType() == FeeType.CollectingCentre && collectingCentreBillController.getCollectingCentre() != null) {
                        f.setDepartment(departmentController.getDefaultDepatrment(collectingCentreBillController.getCollectingCentre()));
                    } else {
                        f.setDepartment(billItem.getItem().getDepartment());
                    }
                } else {
                    //  f.setDepartment(billItem.getBill().getDepartment());
                }
                if (billItem.getItem().getInstitution() != null) {
                    if (i.getFeeType() == FeeType.CollectingCentre && collectingCentreBillController.getCollectingCentre() != null) {
                        f.setInstitution(collectingCentreBillController.getCollectingCentre());
                    } else {
                        f.setInstitution(billItem.getItem().getInstitution());
                    }
                } else {
                    //   f.setInstitution(billItem.getBill().getDepartment().getInstitution());
                }
                if (i.getStaff() != null) {
                    f.setStaff(i.getStaff());
                } else {
                    f.setStaff(null);
                }
                f.setSpeciality(i.getSpeciality());

                if (f.getBillItem().getItem().isVatable()) {
                    if (!(f.getFee().getFeeType() == FeeType.CollectingCentre && collectingCentreBillController.getCollectingCentre() != null)) {
                        f.setFeeVat(f.getFeeValue() * f.getBillItem().getItem().getVatPercentage() / 100);
                    }
                }

                f.setFeeVatPlusValue(f.getFeeValue() + f.getFeeVat());

                t.add(f);
            }
        }
        return t;
    }

    public List<BillFee> forDepartmentBillFeefromBillItem(BillItem billItem, Department forDep) {
        if (forDep == null) {
            throw new IllegalArgumentException("forDep must be specified");
        }
        List<BillFee> t = new ArrayList<>();
        BillFee f;
        String jpql;
        Map params = new HashMap();
        if (billItem.getItem() instanceof Packege) {
            jpql = "Select i from PackageItem p join p.item i where p.retired=false and p.packege.id = " + billItem.getItem().getId();
            List<Item> packageItems = getItemFacade().findByJpql(jpql);
            for (Item pi : packageItems) {
                jpql = "Select f "
                        + " from PackageFee f "
                        + " where f.retired=:ret"
                        + " and f.packege=:packege"
                        + " and f.item=:item "
                        + " and f.forCategory is null "
                        + " and f.forDepartment=:dept ";
                params.put("ret", false);
                params.put("packege", billItem.getItem());
                params.put("item", pi);
                params.put("dept", forDep);
                List<PackageFee> packFee = getPackageFeeFacade().findByJpql(jpql, params);
                for (Fee i : packFee) {
                    f = new BillFee();
                    f.setFee(i);
                    double qty = (billItem.getQty() == null || billItem.getQty() <= 0) ? 1.0 : billItem.getQty();
                    f.setFeeValue(i.getFee() * qty);
                    f.setFeeGrossValue(i.getFee() * qty);
                    f.setBillItem(billItem);
                    f.setCreatedAt(new Date());
                    if (pi.getDepartment() != null) {
                        f.setDepartment(pi.getDepartment());
                    }
                    if (pi.getInstitution() != null) {
                        f.setInstitution(pi.getInstitution());
                    }
                    if (i.getStaff() != null) {
                        f.setStaff(i.getStaff());
                    } else {
                        f.setStaff(null);
                    }
                    f.setSpeciality(i.getSpeciality());
                    f.setStaff(i.getStaff());
                    if (f.getBillItem().getItem().isVatable()) {
                        f.setFeeVat(f.getFeeValue() * f.getBillItem().getItem().getVatPercentage() / 100);
                    }
                    f.setFeeVatPlusValue(f.getFeeValue() + f.getFeeVat());
                    t.add(f);
                }
            }
        } else {
            jpql = "Select f "
                    + " from ItemFee f "
                    + " where f.retired=:ret "
                    + " and f.item=:item "
                    + " and f.forCategory is null "
                    + " and f.forDepartment=:dept";
            params.put("ret", false);
            params.put("item", billItem.getItem());
            params.put("dept", forDep);
            List<ItemFee> itemFees = getItemFeeFacade().findByJpql(jpql, params);
            for (Fee i : itemFees) {
                f = new BillFee();
                f.setFee(i);
                f.setFeeValue(i.getFee());
                f.setFeeGrossValue(i.getFee());
                f.setBillItem(billItem);
                f.setCreatedAt(new Date());
                if (billItem.getItem().getDepartment() != null) {
                    f.setDepartment(billItem.getItem().getDepartment());
                }
                if (billItem.getItem().getInstitution() != null) {
                    f.setInstitution(billItem.getItem().getInstitution());
                }
                if (i.getStaff() != null) {
                    f.setStaff(i.getStaff());
                } else {
                    f.setStaff(null);
                }
                f.setSpeciality(i.getSpeciality());
                if (f.getBillItem().getItem().isVatable()) {
                    f.setFeeVat(f.getFeeValue() * f.getBillItem().getItem().getVatPercentage() / 100);
                }
                f.setFeeVatPlusValue(f.getFeeValue() + f.getFeeVat());
                t.add(f);
            }
        }
        return t;
    }

    public double totalFeeforItem(Item item) {
        List<BillFee> t = new ArrayList<>();
        Double bf = 0.0;
        BillFee f;
        String sql;
        if (item instanceof Packege) {
            sql = "Select i from PackageItem p join p.item i where i.retired=false and p.packege.id = " + item.getId();
            List<Item> packageItems = getItemFacade().findByJpql(sql);
            for (Item pi : packageItems) {
                sql = "Select f from PackageFee f where f.retired=false and f.packege.id = " + item.getId() + " and f.item.id = " + pi.getId();
                List<PackageFee> packFee = getPackageFeeFacade().findByJpql(sql);
                for (Fee i : packFee) {
                    bf = +i.getFee();
                }
            }
        } else {
            sql = "Select f from ItemFee f where f.retired=false and f.item.id = " + item.getId();
            List<ItemFee> itemFee = getItemFeeFacade().findByJpql(sql);
            for (Fee i : itemFee) {
                bf = +i.getFee();
            }
        }
        return bf;
    }

    public void createBillFeePaymentAndPayment(BillFee bf, Payment p) {
        // BillFeePayment is deprecated and no longer used
    }

    public ItemFacade getItemFacade() {
        return itemFacade;
    }

    public void setItemFacade(ItemFacade aItemFacade) {
        itemFacade = aItemFacade;
    }

    public PackegeFacade getPackegeFacade() {
        return packegeFacade;
    }

    public void setPackegeFacade(PackegeFacade aPackegeFacade) {
        packegeFacade = aPackegeFacade;
    }

    public BillItemFacade getBillItemFacade() {
        return billItemFacade;
    }

    public void setBillItemFacade(BillItemFacade aBillItemFacade) {
        billItemFacade = aBillItemFacade;
    }

    public BillComponentFacade getBillComponentFacade() {
        return billComponentFacade;
    }

    public void setBillComponentFacade(BillComponentFacade aBillComponentFacade) {
        billComponentFacade = aBillComponentFacade;
    }

    public BillFeeFacade getBillFeeFacade() {
        return billFeeFacade;
    }

    public void setBillFeeFacade(BillFeeFacade aBillFeeFacade) {
        billFeeFacade = aBillFeeFacade;
    }

    public BillSessionFacade getBillSessionFacade() {
        return billSessionFacade;
    }

    public void setBillSessionFacade(BillSessionFacade aBillSessionFacade) {
        billSessionFacade = aBillSessionFacade;
    }

    public ItemFeeFacade getItemFeeFacade() {
        return itemFeeFacade;
    }

    public void setItemFeeFacade(ItemFeeFacade aItemFeeFacade) {
        itemFeeFacade = aItemFeeFacade;
    }

    public FeeFacade getFeeFacade() {
        return feeFacade;
    }

    public void setFeeFacade(FeeFacade feeFacade) {
        this.feeFacade = feeFacade;
    }

    public PatientInvestigationFacade getPatientInvestigationFacade() {
        return patientInvestigationFacade;
    }

    public void setPatientInvestigationFacade(PatientInvestigationFacade patientInvestigationFacade) {
        this.patientInvestigationFacade = patientInvestigationFacade;
    }

    public String checkPaymentMethod(PaymentMethod paymentMethod, Institution institution, String string, Date date) {
        switch (paymentMethod) {
            case Cheque:
                if (institution == null || string == null || date == null) {
                    return "Please select Cheque Number,Bank and Cheque Date";
                }

            case Slip:
                if (institution == null || string == null || date == null) {
                    return "Please Fill Memo,Bank and Slip Date ";
                }

            case Card:
                if (institution == null || string == null) {
                    return "Please Fill Credit Card Number and Bank";
                }
                if (string.trim().length() < 16) {
                    return "Enter 16 Digit";
                }
            case Credit:
                if (institution == null) {
                    return "Please Select Credit Company";
                }

        }

        if (institution != null && paymentMethod != PaymentMethod.Credit) {
            return "Please Select Payment Scheme with Credit";
        }

        return "";

    }

    public List<BillFee> getBillFee(Bill b) {
        String sql = "Select bf From BillFee bf "
                + " where bf.retired=false"
                + " and bf.bill=:b ";

        HashMap hm = new HashMap();
        hm.put("b", b);
        return getBillFeeFacade().findByJpql(sql, hm);
    }

    public List<BillFee> getBillFee(BillItem b) {
        HashMap hm = new HashMap();
        String sql = "Select bf From BillFee bf "
                + " where bf.retired=false"
                + " and bf.billItem.id=" + b.getId();

        //   hm.put("b", b);
        List<BillFee> list = getBillFeeFacade().findByJpql(sql);
        return list;
    }

    public List<BillFee> getBillFeeFromBills(List<Bill> list) {
        List<BillFee> billFees = new ArrayList<>();
        for (Bill b : list) {
            billFees.addAll(getBillFee(b));
        }

        return billFees;
    }
    @EJB
    private EncounterComponentFacade encounterComponentFacade;

    public List<EncounterComponent> getEncounterBillComponents(BillItem billItem) {

        String sql = "SELECT b FROM EncounterComponent b "
                + " WHERE b.retired=false "
                + " and b.billItem=:b ";
        HashMap hs = new HashMap();
        hs.put("b", billItem);
        List<EncounterComponent> list = getEncounterComponentFacade().findByJpql(sql, hs);

        return list;
    }

    public EncounterComponentFacade getEncounterComponentFacade() {
        return encounterComponentFacade;
    }

    public void setEncounterComponentFacade(EncounterComponentFacade encounterComponentFacade) {
        this.encounterComponentFacade = encounterComponentFacade;
    }

    public CategoryFacade getCategoryFacade() {
        return categoryFacade;
    }

    public void setCategoryFacade(CategoryFacade categoryFacade) {
        this.categoryFacade = categoryFacade;
    }

    public AllowedPaymentMethodFacade getAllowedPaymentMethodFacade() {
        return allowedPaymentMethodFacade;
    }

    public void setAllowedPaymentMethodFacade(AllowedPaymentMethodFacade allowedPaymentMethodFacade) {
        this.allowedPaymentMethodFacade = allowedPaymentMethodFacade;
    }

    public List<Bill> getBills() {
        return bills;
    }

    public void setBills(List<Bill> bills) {
        this.bills = bills;
    }

    public BillFeePaymentFacade getBillFeePaymentFacade() {
        return billFeePaymentFacade;
    }

    public void setBillFeePaymentFacade(BillFeePaymentFacade billFeePaymentFacade) {
        this.billFeePaymentFacade = billFeePaymentFacade;
    }

}
