package com.divudi.service;

import com.divudi.core.data.BillTypeAtomic;
import com.divudi.core.data.ChannelDoctorVoucherGroup;
import com.divudi.core.data.ProfessionalPaymentVoucherGroup;
import com.divudi.core.data.ServiceType;
import com.divudi.core.entity.Bill;
import com.divudi.core.entity.BillFee;
import com.divudi.core.entity.BillItem;
import com.divudi.core.entity.BillSession;
import com.divudi.core.entity.Department;
import com.divudi.core.entity.Item;
import com.divudi.core.entity.Institution;
import com.divudi.core.entity.Patient;
import com.divudi.core.entity.PatientEncounter;
import com.divudi.core.entity.Staff;
import com.divudi.core.facade.BillFacade;
import com.divudi.core.facade.BillItemFacade;
import com.divudi.core.util.CommonFunctions;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Date;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import javax.ejb.EJB;
import javax.ejb.Stateless;
import javax.persistence.TemporalType;

/**
 *
 * @author Dr M H Buddhika Ariyaratne
 *
 */
@Stateless
public class ProfessionalPaymentService {

    @EJB
    BillFacade billFacade;

    @EJB
    BillItemFacade billItemFacade;

    public boolean isProfessionalFeePaid(BillFee billFee) {
        if (billFee == null) {
            return false;
        }
        return billFee.getPaidValue() > 0;
    }

    public boolean isProfessionalFeePaid(BillItem billItem) {
        if (billItem == null) {
            return false;
        }

        String jpql = "SELECT SUM(bf.paidValue) FROM BillFee bf WHERE bf.billItem = :billItem";
        Map<String, Object> parameters = new HashMap<>();
        parameters.put("billItem", billItem);

        // Using the provided `findDoubleByJpql` method to execute the JPQL
        double totalPaid = billFacade.findDoubleByJpql(jpql, parameters, null); // No TemporalType needed here

        return totalPaid > 0;
    }

    public boolean isProfessionalFeePaid(Bill bill) {
        if (bill == null) {
            return false;
        }
        String jpql = "SELECT SUM(bf.paidValue) FROM BillFee bf WHERE bf.bill = :bill ";
        Map<String, Object> parameters = new HashMap<>();
        parameters.put("bill", bill);
        double totalPaid = billFacade.findDoubleByJpql(jpql, parameters, null); // No TemporalType needed here
        return totalPaid > 0;
    }

    public boolean isProfessionalFeePaid(Bill bill, BillItem billItem) {
        if (bill == null) {
            return false;
        }
        String jpql = "SELECT SUM(bf.paidValue) FROM BillFee bf "
                + " WHERE bf.bill = :bill "
                + " and bf.billItem= :item ";
        Map<String, Object> parameters = new HashMap<>();
        parameters.put("bill", bill);
        parameters.put("item", billItem);
        double totalPaid = billFacade.findDoubleByJpql(jpql, parameters, null); // No TemporalType needed here
        return totalPaid > 0;
    }

    public boolean isProfessionalFeePaidForBatchBill(Bill batchBill) {
        if (batchBill == null) {
            return false;
        }

        String jpql = "SELECT SUM(bf.paidValue) "
                + "FROM BillFee bf "
                + "WHERE bf.bill IN (SELECT b FROM Bill b WHERE b.backwardReferenceBill = :batchBill)";
        Map<String, Object> parameters = new HashMap<>();
        parameters.put("batchBill", batchBill);

        // Use the existing `findDoubleByJpql` method to execute the query
        double totalPaid = billFacade.findDoubleByJpql(jpql, parameters, null); // No TemporalType needed here

        return totalPaid > 0;
    }

    public Double findSumOfProfessionalPaymentsDone(
            Institution ins,
            Staff staff) {
        Date fromDate = CommonFunctions.getStartOfMonth();
        Date toDodate = CommonFunctions.getEndOfDay();
        return findSumOfProfessionalPaymentsDone(ins, null, staff, fromDate, toDodate);
    }

    public Double findSumOfProfessionalPaymentsDone(
            Institution ins,
            Department dep,
            Staff staff,
            Date fromDate,
            Date toDate) {
        List<BillTypeAtomic> billTypesAtomics = BillTypeAtomic.findByServiceType(ServiceType.PROFESSIONAL_PAYMENT);

        String jpql;
        Map params = new HashMap();

        jpql = "select sum(b.netTotal) "
                + " from Bill b "
                + " where b.billTypeAtomic in :billTypesAtomics "
                + " and b.createdAt between :fromDate and :toDate "
                + " and b.retired=false "
                + " and b.toStaff=:staff ";

        if (ins != null) {
            jpql += " and b.institution=:ins ";
            params.put("ins", ins);
        }

        if (dep != null) {
            jpql += " and b.department=:dep ";
            params.put("dep", dep);
        }

        params.put("billTypesAtomics", billTypesAtomics);
        params.put("fromDate", fromDate);
        params.put("toDate", toDate);
        params.put("staff", staff);


        Double sum = billFacade.findDoubleByJpql(jpql, params, TemporalType.TIMESTAMP);
        return sum;
    }

    /**
     * Groups a settled professional payment bill's items into one group per
     * BHT (inward) or per patient (OPD), preserving insertion order. Items
     * whose source bill has neither a patient encounter nor a patient (e.g.
     * miscellaneous staff fees) fall into a single "Miscellaneous" group.
     */
    public List<ProfessionalPaymentVoucherGroup> groupPaymentBillItemsByPatientOrBht(Bill paymentBill) {
        List<ProfessionalPaymentVoucherGroup> groups = new ArrayList<>();
        if (paymentBill == null) {
            return groups;
        }
        String jpql = "select bi from BillItem bi "
                + " left join fetch bi.paidForBillFee bf "
                + " left join fetch bf.bill sb "
                + " left join fetch sb.patientEncounter pe "
                + " left join fetch pe.patient pep "
                + " left join fetch sb.patient sp "
                + " where bi.retired=:ret "
                + " and bi.bill=:b "
                + " order by bi.id";
        Map<String, Object> params = new HashMap<>();
        params.put("ret", false);
        params.put("b", paymentBill);
        List<BillItem> paymentBillItems = billItemFacade.findByJpql(jpql, params);
        if (paymentBillItems == null) {
            return groups;
        }
        Map<String, ProfessionalPaymentVoucherGroup> groupsByKey = new LinkedHashMap<>();
        for (BillItem paymentBillItem : paymentBillItems) {
            Bill sourceBill = resolveSourceBillOfPaymentBillItem(paymentBillItem);
            PatientEncounter encounter = sourceBill == null ? null : sourceBill.getPatientEncounter();
            Patient patient = null;
            String key;
            if (encounter != null) {
                key = "bht:" + encounter.getId();
            } else {
                patient = sourceBill == null ? null : sourceBill.getPatient();
                key = patient == null ? "misc" : "pt:" + patient.getId();
            }
            ProfessionalPaymentVoucherGroup group = groupsByKey.get(key);
            if (group == null) {
                group = new ProfessionalPaymentVoucherGroup();
                group.setPatientEncounter(encounter);
                group.setPatient(encounter != null ? encounter.getPatient() : patient);
                groupsByKey.put(key, group);
            }
            group.addBillItem(paymentBillItem);
        }
        groups.addAll(groupsByKey.values());
        return groups;
    }

    /**
     * Groups the items of a channel doctor payment bill by service (the
     * category of the booked session item, for example Consultation or
     * Scanning). Items in a group are sorted by session date, then channel
     * number. Used by the channel doctor summary and detailed vouchers.
     */
    // Do not fetch-join rbi.billSession: some booked items have more than one
    // BillSession row, and a join would repeat the item and double its amount.
    public List<ChannelDoctorVoucherGroup> groupChannelPaymentBillItemsByService(Bill paymentBill) {
        List<ChannelDoctorVoucherGroup> groups = new ArrayList<>();
        if (paymentBill == null || paymentBill.getId() == null) {
            return groups;
        }
        String jpql = "select bi from BillItem bi "
                + " left join fetch bi.referanceBillItem rbi "
                + " left join fetch rbi.item rit "
                + " left join fetch rbi.bill rb "
                + " left join fetch rb.patient rp "
                + " where bi.retired=:ret "
                + " and bi.bill=:b "
                + " order by bi.id";
        Map<String, Object> params = new HashMap<>();
        params.put("ret", false);
        params.put("b", paymentBill);
        List<BillItem> found = billItemFacade.findByJpql(jpql, params);
        if (found == null) {
            return groups;
        }
        List<BillItem> paymentBillItems = new ArrayList<>(found);
        paymentBillItems.sort(Comparator
                .comparing(ProfessionalPaymentService::sessionDateOf, Comparator.nullsLast(Comparator.naturalOrder()))
                .thenComparingInt(ProfessionalPaymentService::channelNoOf)
                .thenComparing(BillItem::getId, Comparator.nullsLast(Comparator.naturalOrder())));
        Map<String, ChannelDoctorVoucherGroup> groupsByService = new TreeMap<>();
        for (BillItem paymentBillItem : paymentBillItems) {
            String serviceName = serviceNameOf(paymentBillItem);
            ChannelDoctorVoucherGroup group = groupsByService.get(serviceName);
            if (group == null) {
                group = new ChannelDoctorVoucherGroup(serviceName);
                groupsByService.put(serviceName, group);
            }
            group.addBillItem(paymentBillItem);
        }
        groups.addAll(groupsByService.values());
        return groups;
    }

    private static String serviceNameOf(BillItem paymentBillItem) {
        BillItem bookedItem = paymentBillItem.getReferanceBillItem();
        Item item = bookedItem == null ? null : bookedItem.getItem();
        if (item != null && item.getCategory() != null
                && item.getCategory().getName() != null
                && !item.getCategory().getName().trim().isEmpty()) {
            return item.getCategory().getName().trim();
        }
        return "Other";
    }

    private static Date sessionDateOf(BillItem paymentBillItem) {
        BillSession bs = bookedSessionOf(paymentBillItem);
        return bs == null ? null : bs.getSessionDate();
    }

    private static int channelNoOf(BillItem paymentBillItem) {
        BillSession bs = bookedSessionOf(paymentBillItem);
        return bs == null ? Integer.MAX_VALUE : bs.getSerialNo();
    }

    private static BillSession bookedSessionOf(BillItem paymentBillItem) {
        BillItem bookedItem = paymentBillItem == null ? null : paymentBillItem.getReferanceBillItem();
        return bookedItem == null ? null : bookedItem.getBillSession();
    }

    private Bill resolveSourceBillOfPaymentBillItem(BillItem paymentBillItem) {
        if (paymentBillItem.getPaidForBillFee() != null
                && paymentBillItem.getPaidForBillFee().getBill() != null) {
            return paymentBillItem.getPaidForBillFee().getBill();
        }
        if (paymentBillItem.getReferanceBillItem() != null
                && paymentBillItem.getReferanceBillItem().getBill() != null) {
            return paymentBillItem.getReferanceBillItem().getBill();
        }
        return paymentBillItem.getReferenceBill();
    }

}
