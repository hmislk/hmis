package com.divudi.service;

import com.divudi.bean.channel.ChannelReportController;
import com.divudi.bean.channel.OnlineBookingAgentController;
import com.divudi.bean.common.BillBeanController;
import com.divudi.bean.common.ConfigOptionApplicationController;
import com.divudi.bean.common.SecurityController;
import com.divudi.bean.common.SessionController;
import com.divudi.core.data.ApiKeyType;
import com.divudi.core.data.BillClassType;
import com.divudi.core.data.BillFinanceType;
import com.divudi.core.data.BillType;
import com.divudi.core.data.BillTypeAtomic;
import com.divudi.core.data.FeeType;
import com.divudi.core.data.IncomeBundle;
import com.divudi.core.data.IncomeRow;
import com.divudi.core.data.InstitutionType;
import com.divudi.core.data.OnlineBookingStatus;
import com.divudi.core.data.PaymentMethod;
import static com.divudi.core.data.PaymentMethod.Agent;
import static com.divudi.core.data.PaymentMethod.Card;
import static com.divudi.core.data.PaymentMethod.Cash;
import static com.divudi.core.data.PaymentMethod.Credit;
import static com.divudi.core.data.PaymentMethod.MultiplePaymentMethods;
import com.divudi.core.data.ReportTemplateRow;
import com.divudi.core.data.ReportTemplateRowBundle;
import com.divudi.core.data.ServiceType;
import com.divudi.core.data.dataStructure.ComponentDetail;
import com.divudi.core.data.dataStructure.PaymentMethodData;
import com.divudi.core.data.dataStructure.SearchKeyword;
import com.divudi.core.data.dto.ChannelServiceCategorywiseDetailsDTO;
import com.divudi.core.data.dto.ChannelServiceCategorywiseDetailsWrapperDTO;
import com.divudi.core.data.dto.OpdIncomeReportDTO;
import com.divudi.core.data.dto.PharmacyIncomeBillDTO;
import com.divudi.core.data.dto.channel.ChannelIncomeDTO;
import com.divudi.core.data.dto.channel.ChannelUserSummeryDTO;
import com.divudi.core.data.dto.channel.ChannelUserSummeryDTO.ChannelUserSummeryByDateDTO;
import com.divudi.ejb.BillNumberGenerator;
import com.divudi.ejb.ServiceSessionBean;
import com.divudi.core.entity.ApiKey;
import com.divudi.core.entity.Bill;
import com.divudi.core.entity.BillFee;
import com.divudi.core.entity.BillItem;
import com.divudi.core.entity.BillSession;
import com.divudi.core.entity.BilledBill;
import com.divudi.core.entity.CancelledBill;
import com.divudi.core.entity.Category;
import com.divudi.core.entity.Consultant;
import com.divudi.core.entity.Department;
import com.divudi.core.entity.Doctor;
import com.divudi.core.entity.Institution;
import com.divudi.core.entity.Item;
import com.divudi.core.entity.ItemFee;
import com.divudi.core.entity.OnlineBooking;
import com.divudi.core.entity.Patient;
import com.divudi.core.entity.Payment;
import com.divudi.core.entity.PriceMatrix;
import com.divudi.core.entity.RefundBill;
import com.divudi.core.entity.ServiceSession;
import com.divudi.core.entity.Speciality;
import com.divudi.core.entity.Staff;
import com.divudi.core.entity.WebUser;
import com.divudi.core.entity.channel.SessionInstance;
import com.divudi.core.facade.ApiKeyFacade;
import com.divudi.core.facade.BillFacade;
import com.divudi.core.facade.BillFeeFacade;
import com.divudi.core.facade.BillItemFacade;
import com.divudi.core.facade.BillSessionFacade;
import com.divudi.core.facade.ConsultantFacade;
import com.divudi.core.facade.DoctorFacade;
import com.divudi.core.facade.InstitutionFacade;
import com.divudi.core.facade.ItemFeeFacade;
import com.divudi.core.facade.OnlineBookingFacade;
import com.divudi.core.facade.PatientFacade;
import com.divudi.core.facade.PaymentFacade;
import com.divudi.core.facade.PersonFacade;
import com.divudi.core.facade.ServiceSessionFacade;
import com.divudi.core.facade.SessionInstanceFacade;
import com.divudi.core.facade.SpecialityFacade;
import com.divudi.core.facade.StaffFacade;
import com.divudi.core.facade.WebUserFacade;
import com.divudi.core.util.CommonFunctions;
import com.divudi.core.util.JsfUtil;
import com.google.common.collect.HashBiMap;
import java.lang.reflect.Array;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.text.ParseException;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Calendar;
import java.util.Collections;
import java.util.Comparator;
import java.util.Date;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Random;
import java.util.Set;
import java.util.UUID;
import java.util.logging.Level;
import java.util.logging.Logger;
import java.util.stream.Collectors;
import javax.annotation.security.PermitAll;
import com.divudi.service.ApiUserAuthenticationService;
import javax.ejb.EJB;
import javax.ejb.Stateless;
import javax.inject.Inject;
import javax.persistence.TemporalType;

import org.eclipse.persistence.internal.helper.Helper;

import com.divudi.service.WebSocketService;

/**
 *
 * @author Chinthaka Prasad
 */
@Stateless
public class ChannelService {

    @EJB
    private BillItemFacade billItemFacade;
    @EJB
    private BillSessionFacade billSessionFacade;
    @EJB
    private BillFacade billFacade;
    @EJB
    private ServiceSessionBean serviceSessionBean;
    @EJB
    private ItemFeeFacade itemFeeFacade;
    @EJB
    private BillFeeFacade billFeeFacade;
    @EJB
    private PaymentFacade paymentFacade;
    @EJB
    private SessionInstanceFacade sessionInstanceFacade;
    @EJB
    private InstitutionFacade institutionFacade;
    @EJB
    private SpecialityFacade specialityFacade;
    @EJB
    private ConsultantFacade consultantFacade;
    @EJB
    private StaffFacade staffFacade;
    @EJB
    BillService billService;
    @EJB
    private WebUserFacade webUserFacade;
    @EJB
    private ApiUserAuthenticationService apiUserAuthenticationService;

    @Inject
    ConfigOptionApplicationController configOptionApplicationController;

    private static final Logger LOGGER = Logger.getLogger(ChannelService.class.getName());

    @PermitAll //TODO: Fix this to appropriate roles .
    public void retireNonSettledOnlineBills() {
        String jpql = "select b "
                + " from Bill b "
                + " where b.retired=:ret ";
        jpql += " and b.billTypeAtomic=:bta ";
        jpql += " and b.createdAt < :createdAt ";
        jpql += " and b.paid=:paid ";

        Map params = new HashMap();
        params.put("ret", false);
        params.put("paid", false);

        Long minutesToCancelOnlineBooking = configOptionApplicationController.getLongValueByKey("Number of Minutes to keep online channel bookings active without finalizing the payment", 20L);
        params.put("createdAt", CommonFunctions.deductMinutesFromCurrentTime(minutesToCancelOnlineBooking.intValue()));
        params.put("bta", BillTypeAtomic.CHANNEL_BOOKING_FOR_PAYMENT_ONLINE_PENDING_PAYMENT);
        List<Bill> unpaidBills = billFacade.findByJpql(jpql, params, TemporalType.TIMESTAMP);
        if (unpaidBills == null) {
            return;
        }
        if (unpaidBills.isEmpty()) {
            return;
        }
        for (Bill b : unpaidBills) {
            b.setRetired(true);
            b.setRetireComments("Online Booking is NOT completed.");
            b.setRetiredAt(new Date());
            billFacade.edit(b);

            b.getSingleBillSession().setRetired(true);
            b.getSingleBillSession().setRetireComments("Online Booking is NOT completed.");
            b.getSingleBillSession().setRetiredAt(new Date());
            billSessionFacade.edit(b.getSingleBillSession());

            b.getSingleBillItem().setRetired(true);
            b.getSingleBillItem().setRetireComments("Online Booking is NOT completed.");
            billItemFacade.edit(b.getSingleBillItem());

            b.getOnlineBooking().setRetired(true);
            b.getOnlineBooking().setRetiredAt(new Date());
            b.getOnlineBooking().setRetireComments("Online Booking is NOT completed.");
            getOnlineBookingFacade().edit(b.getOnlineBooking());

            try {
                WebSocketService.broadcastToSessions("Temporary Booking Retired - " + b.getSingleBillSession().getSessionInstance().getId());
            } catch (Exception e) {
                LOGGER.severe("Web socket communication error at retire method " + e.getMessage());
            }

            if (b.getBillFees() != null) {
                for (BillFee bf : b.getBillFees()) {
                    bf.setRetired(true);
                    bf.setRetireComments("Online Booking is NOT completed.");
                    billFeeFacade.edit(bf);
                }
            }
        }
    }

    public PaymentFacade getPaymentFacade() {
        return paymentFacade;
    }

    public void setPaymentFacade(PaymentFacade paymentFacade) {
        this.paymentFacade = paymentFacade;
    }

    public SessionInstanceFacade getSessionInstanceFacade() {
        return sessionInstanceFacade;
    }

    public void setSessionInstanceFacade(SessionInstanceFacade sessionInstanceFacade) {
        this.sessionInstanceFacade = sessionInstanceFacade;
    }

    public InstitutionFacade getInstitutionFacade() {
        return institutionFacade;
    }

    public void setInstitutionFacade(InstitutionFacade institutionFacade) {
        this.institutionFacade = institutionFacade;
    }

    public ServiceSessionBean getServiceSessionBean() {
        return serviceSessionBean;
    }

    public void setServiceSessionBean(ServiceSessionBean serviceSessionBean) {
        this.serviceSessionBean = serviceSessionBean;
    }

    public ItemFeeFacade getItemFeeFacade() {
        return itemFeeFacade;
    }

    public void setItemFeeFacade(ItemFeeFacade itemFeeFacade) {
        this.itemFeeFacade = itemFeeFacade;
    }

    public BillFeeFacade getBillFeeFacade() {
        return billFeeFacade;
    }

    public void setBillFeeFacade(BillFeeFacade billFeeFacade) {
        this.billFeeFacade = billFeeFacade;
    }

    public BillNumberGenerator getBillNumberBean() {
        return billNumberBean;
    }

    public void setBillNumberBean(BillNumberGenerator billNumberBean) {
        this.billNumberBean = billNumberBean;
    }

    public PatientFacade getPatientFacade() {
        return patientFacade;
    }

    public void setPatientFacade(PatientFacade patientFacade) {
        this.patientFacade = patientFacade;
    }

    public PersonFacade getPersonFacade() {
        return personFacade;
    }

    public void setPersonFacade(PersonFacade personFacade) {
        this.personFacade = personFacade;
    }

    public BillBeanController getBillBeanController() {
        return billBeanController;
    }

    public void setBillBeanController(BillBeanController billBeanController) {
        this.billBeanController = billBeanController;
    }
    @EJB
    private BillNumberGenerator billNumberBean;
    @EJB
    private PatientFacade patientFacade;
    @EJB
    private PersonFacade personFacade;

    @Inject
    BillBeanController billBeanController;

    public BillFacade getBillFacade() {
        return billFacade;
    }

    public void setBillFacade(BillFacade billFacade) {
        this.billFacade = billFacade;
    }

    public BillItemFacade getBillItemFacade() {
        return billItemFacade;
    }

    public void setBillItemFacade(BillItemFacade billItemFacade) {
        this.billItemFacade = billItemFacade;
    }

    public BillSessionFacade getBillSessionFacade() {
        return billSessionFacade;
    }

    public void setBillSessionFacade(BillSessionFacade billSessionFacade) {
        this.billSessionFacade = billSessionFacade;
    }

    public void saveOrUpdatePatientDetails(Patient p) {
        if (p == null) {
            return;
        }
        if (p.getPerson() == null) {
            return;
        }
        if (p.getPerson().getId() == null) {
            p.getPerson().setCreatedAt(new Date());
            personFacade.create(p.getPerson());
        } else {
            personFacade.edit(p.getPerson());
        }
        if (p.getId() == null) {
            p.setCreatedAt(new Date());
            //     p.setCreatedInstitution(sessionController.getInstitution());
            patientFacade.create(p);
        } else {
            patientFacade.edit(p);
        }
    }

    public Map nextAvailableAppoinmentNumberForSession(SessionInstance session) {
        BillType[] billTypes = {
            BillType.ChannelAgent,
            BillType.ChannelCash,
            BillType.ChannelOnCall,
            BillType.ChannelStaff,
            BillType.ChannelCredit,
            BillType.ChannelResheduleWithPayment,
            BillType.ChannelResheduleWithOutPayment,};

        BillTypeAtomic[] billTypeAtomics = {
            BillTypeAtomic.CHANNEL_BOOKING_FOR_PAYMENT_ONLINE_PENDING_PAYMENT,
            BillTypeAtomic.CHANNEL_BOOKING_FOR_PAYMENT_ONLINE_COMPLETED_PAYMENT
        };

        List<BillType> bts = Arrays.asList(billTypes);
        String sql = "Select bs "
                + " From BillSession bs "
                + " where bs.retired=false"
                + " and bs.bill.billType in :bts"
                + " and type(bs.bill)=:class "
                + " and bs.sessionInstance=:ss "
                + " order by bs.serialNo ";
        HashMap<String, Object> hh = new HashMap<>();

        Bill b = new Bill();
        b.getBillTypeAtomic();
        hh.put("bts", bts);
        //hh.put("bta", Arrays.asList(billTypeAtomics));
        hh.put("class", BilledBill.class);
        hh.put("ss", session);
        List<BillSession> billSessionList = getBillSessionFacade().findByJpql(sql, hh, TemporalType.DATE);

        List<Integer> reservedNumbersList = CommonFunctions.convertStringToIntegerList(session.getReserveNumbers());
        if (reservedNumbersList == null) {
             reservedNumbersList = Collections.emptyList();
        }
        Set<Integer> reservedNumbers = new HashSet<>(reservedNumbersList);

        int nextNumber = 0;
        int activePatientCount = 0;

        if (billSessionList != null && !billSessionList.isEmpty()) {
            for (BillSession bs : billSessionList) {
                if (bs.getBill().getBillTypeAtomic() != BillTypeAtomic.CHANNEL_BOOKING_FOR_PAYMENT_ONLINE_PENDING_PAYMENT) {
                    if (!bs.getBill().isCancelled() && bs.getRescheduledToBillSession() == null) {
                        activePatientCount++;
                    }
                }
                if (Integer.parseInt(bs.getBill().getSingleBillSession().getSerialNoStr()) > nextNumber) {
                    nextNumber = Integer.parseInt(bs.getBill().getSingleBillSession().getSerialNoStr());
                }
            }
        }
        nextNumber++;

        // check for reserved numbers
        while (reservedNumbers.contains(nextNumber)) {
            nextNumber++;
        }

        Map data = new HashMap();
        data.put("nextNumber", nextNumber);
        data.put("activePatients", activePatientCount);

        return data;

    }

    private Object[] fetchShiftEndBillDetails(Long shiftStartBillId) {

        String sql = " Select COALESCE(bill.creater.name, ''), "
                + " bill.creater.id, "
                + " bill.createdAt, "
                + " rbill.createdAt,"
                + " rbill.id, "
                + " bill.institution "
                + " from Bill bill "
                + " left join bill.referenceBill rbill"
                + " where bill.id = :billId "
                + " and bill.billType = :bt "
                + " and bill.retired = :ret ";

        Map<String, Object> params = new HashMap();
        params.put("bt", BillType.ShiftStartFundBill);
        params.put("billId", shiftStartBillId);
        params.put("ret", false);

        return billFacade.findAggregate(sql, params, TemporalType.TIMESTAMP);
    }

    private List<ChannelServiceCategorywiseDetailsDTO> fetchChannelCategorywiseDetailsForShiftEnd(Long shiftStartBillId, Long shiftEndBillId, Long createrId) {

        String sql = " select new com.divudi.core.data.dto.ChannelServiceCategorywiseDetailsDTO("
                + " b.singleBillSession.sessionInstance.originatingSession.category.name, "
                + " SUM(CASE"
                + "        WHEN b.paymentMethod = :Cash THEN b.netTotal "
                + "        WHEN b.paymentMethod = :MultiplePaymentMethods THEN COALESCE(pCash.paidValue, 0) "
                + "        ELSE 0"
                + " END),"
                + " SUM(CASE"
                + "        WHEN b.paymentMethod = :Card THEN b.netTotal "
                + "        WHEN b.paymentMethod = :MultiplePaymentMethods THEN COALESCE(pCard.paidValue, 0) "
                + "        ELSE 0"
                + " END),"
                + " SUM(CASE"
                + "        WHEN b.paymentMethod = :Agent THEN b.netTotal "
                + "        ELSE 0"
                + " END),"
                + " SUM(CASE WHEN TYPE(b) = CancelledBill THEN b.netTotal ELSE 0 END),"
                + " SUM(CASE WHEN TYPE(b) = RefundBill THEN b.netTotal ELSE 0 END), "
                + " SUM(CASE"
                + "        WHEN b.cancelled = false THEN b.hospitalFee "
                + "        ELSE 0"
                + " END), "
                + " SUM(CASE"
                + "        WHEN b.cancelled = true THEN 0 "
                + "        WHEN b.cancelled = false THEN b.staffFee "
                + "        ELSE 0"
                + " END))"
                + " FROM Bill b "
                + " LEFT JOIN b.payments pCash ON pCash.paymentMethod = :Cash "
                + " LEFT JOIN b.payments pCard ON pCard.paymentMethod = :Card "
                + " where b.billTypeAtomic in :bta "
                + " and b.id > :shiftStartBillId  ";

        Map<String, Object> params = new HashMap<>();

        List<BillTypeAtomic> billTypeAtomics = BillTypeAtomic.findByFinanceType(BillFinanceType.CASH_IN);
        billTypeAtomics.addAll(BillTypeAtomic.findByFinanceType(BillFinanceType.CASH_OUT));

        params.put("bta", billTypeAtomics);
        params.put("shiftStartBillId", shiftStartBillId);

        params.put("createrId", createrId);
        params.put("Cash", PaymentMethod.Cash);
        params.put("Card", PaymentMethod.Card);
        params.put("Agent", PaymentMethod.Agent);
        params.put("MultiplePaymentMethods", PaymentMethod.MultiplePaymentMethods);

        if (shiftEndBillId != null) {
            sql += " AND b.id < :shiftEndBillId";
            params.put("shiftEndBillId", shiftEndBillId);
        }

        sql += " and b.creater.id = :createrId "
                + " GROUP BY b.singleBillSession.sessionInstance.originatingSession.category.name";

        List<ChannelServiceCategorywiseDetailsDTO> dtos = (List<ChannelServiceCategorywiseDetailsDTO>) billFacade.findDTOsByJpql(sql, params, TemporalType.TIMESTAMP);

        return dtos;

    }

    public ChannelReportController.WrapperDtoForChannelFutureIncome fetchChannelBookingBillsForShiftEnd(Long shiftStartBillId, Long shiftEndBillId, Long createrId, Institution hospital, List<Category> categoryList, List<PaymentMethod> paymentMethods) {
        String sql = "select new com.divudi.bean.channel.ChannelReportController.ChannelIncomeDetailDto(bs.id, "
                + "bill.id, "
                + "bill.deptId, "
                + "bill.billTypeAtomic, "
                + "session.sessionDate, "
                + "bill.createdAt, "
                + "bill.creater.name, "
                + "person.name, "
                + "person.phone, "
                + "bill.paymentMethod, "
                + "COALESCE(bill.staffFee, 0), "
                + "COALESCE(bill.hospitalFee, 0), "
                + "COALESCE(bill.netTotal, 0), "
                + "bill.comments, "
                + "bill.cancelled, "
                + "bill.refunded, "
                + "cb.id, "
                + "docPerson.name, "
                + "agent.name, "
                + "bill.agentRefNo ) "
                + "from BillSession bs "
                + "join bs.bill bill "
                + "join bs.sessionInstance session "
                + "left join session.staff staff "
                + "left join staff.person docPerson "
                + "join bill.patient patient "
                + "left join patient.person person "
                + "left join bill.cancelledBill cb "
                + "left join bill.creditCompany agent "
                + "where bill.billTypeAtomic in :bta "
                + "and bill.id > :shiftStartBillId ";

        List<BillTypeAtomic> btaList = new ArrayList<>();

        btaList.add(BillTypeAtomic.CHANNEL_BOOKING_WITH_PAYMENT);
        btaList.add(BillTypeAtomic.CHANNEL_PAYMENT_FOR_BOOKING_BILL);
        btaList.add(BillTypeAtomic.CHANNEL_CANCELLATION_WITH_PAYMENT);
        btaList.add(BillTypeAtomic.CHANNEL_REFUND_WITH_PAYMENT);

        Map<String, Object> params = new HashMap<>();
        params.put("bta", btaList);
        params.put("shiftStartBillId", shiftStartBillId);

        params.put("createrId", createrId);

        if (shiftEndBillId != null) {
            sql += "and bill.id < :shiftEndBillId ";
            params.put("shiftEndBillId", shiftEndBillId);
        }

        if (hospital != null) {
            sql += "and bill.institution = :ins ";
            params.put("ins", hospital);
        }

        if (categoryList != null && !categoryList.isEmpty()) {
            sql += "and session.originatingSession.category in :category ";
            params.put("category", categoryList);
        }

        boolean filterActive = paymentMethods != null && !paymentMethods.isEmpty();
        if (filterActive) {
            sql += "and (bill.paymentMethod in :pm or exists (select p.id from Payment p where p.bill = bill and p.retired = false and p.paymentMethod in :pm)) ";
            params.put("pm", paymentMethods);
        }

        sql += "and bill.creater.id = :createrId "
                + "order by bill.createdAt desc";

        List<ChannelReportController.ChannelIncomeDetailDto> dtoList = (List<ChannelReportController.ChannelIncomeDetailDto>) billSessionFacade.findLightsByJpql(sql, params, TemporalType.TIMESTAMP);

        ChannelReportController.WrapperDtoForChannelFutureIncome wrapperDto = new ChannelReportController.WrapperDtoForChannelFutureIncome();
        wrapperDto.setProcessDate(new Date());

        if (dtoList == null || dtoList.isEmpty()) {
            wrapperDto.setIncomeDtos(new ArrayList<>());
            wrapperDto.setSummeryDtos(new ArrayList<>());
            return wrapperDto;
        }

        wrapperDto.setIncomeDtos(dtoList);

        // One batched query for the payments of all bills (no per-row lookups)
        Set<Long> billIds = new LinkedHashSet<>();
        for (ChannelReportController.ChannelIncomeDetailDto dto : dtoList) {
            billIds.add(dto.getBillId());
        }
        Map<Long, List<Object[]>> paymentsByBill = fetchChannelCollectionPaymentRows(billIds);

        List<PaymentMethod> activeFilter = filterActive ? paymentMethods : new ArrayList<PaymentMethod>();
        for (ChannelReportController.ChannelIncomeDetailDto dto : dtoList) {
            enrichChannelCollectionRow(dto, paymentsByBill.get(dto.getBillId()), activeFilter);
        }

        buildChannelCollectionSections(wrapperDto, dtoList, activeFilter);

        List<ChannelReportController.ChannelIncomeSummeryDto> summeryDtoList = buildChannelCollectionSummaryByDate(dtoList, activeFilter);
        wrapperDto.setSummeryDtos(summeryDtoList);

        for (ChannelReportController.ChannelIncomeSummeryDto summery : summeryDtoList) {
            wrapperDto.setAllCancelTotal(wrapperDto.getAllCancelTotal() + summery.getCancelTotal());
            wrapperDto.setAllRefundTotal(wrapperDto.getAllRefundTotal() + summery.getRefundTotal());
            wrapperDto.setAllCancelAppoinments(wrapperDto.getAllCancelAppoinments() + summery.getTotalCancelAppoinments());
            wrapperDto.setAllRefundAppoinments(wrapperDto.getAllRefundAppoinments() + summery.getTotalRefundAppoinments());
            wrapperDto.setTotalValidAppoinments(wrapperDto.getTotalValidAppoinments() + summery.getTotalActiveAppoinments());
        }

        // fee totals are the full sums over all rows
        double hosTotal = 0;
        double docTotal = 0;
        double amountTotal = 0;
        for (ChannelReportController.ChannelIncomeDetailDto dto : dtoList) {
            hosTotal += dto.getHosFee();
            docTotal += dto.getDoctorFee();
            amountTotal += dto.getTotalAppoinmentFee();
        }
        wrapperDto.setAllHosFeeTotal(hosTotal);
        wrapperDto.setAllDoctorFeeTotal(docTotal);
        wrapperDto.setAllTotalAmount(amountTotal);

        for (ChannelReportController.PaymentMethodCollectionDto c : wrapperDto.getCollections()) {
            if (c.getPaymentMethod() == PaymentMethod.Cash) {
                wrapperDto.setAllCashTotal(c.getAmount());
            } else if (c.getPaymentMethod() == PaymentMethod.Card) {
                wrapperDto.setAllCardTotal(c.getAmount());
            } else if (c.getPaymentMethod() == PaymentMethod.Credit) {
                wrapperDto.setAllCreditTotal(c.getAmount());
            }
        }

        return wrapperDto;

    }

    /**
     * Loads the payment rows (bill id, method, paid value, card ref, bank
     * name) of the given bills with batched JPQL queries.
     */
    private Map<Long, List<Object[]>> fetchChannelCollectionPaymentRows(Set<Long> billIds) {
        Map<Long, List<Object[]>> result = new HashMap<>();
        if (billIds == null || billIds.isEmpty()) {
            return result;
        }
        String jpql = "select p.bill.id, p.paymentMethod, p.paidValue, p.creditCardRefNo, bnk.name "
                + "from Payment p left join p.bank bnk "
                + "where p.retired = false and p.bill.id in :ids";
        List<Long> all = new ArrayList<>(billIds);
        int chunk = 1000;
        for (int i = 0; i < all.size(); i += chunk) {
            List<Long> part = new ArrayList<>(all.subList(i, Math.min(i + chunk, all.size())));
            Map<String, Object> pp = new HashMap<>();
            pp.put("ids", part);
            List<Object[]> rows = paymentFacade.findObjectArrayByJpql(jpql, pp, TemporalType.TIMESTAMP);
            if (rows == null) {
                continue;
            }
            for (Object[] r : rows) {
                Long id = ((Number) r[0]).longValue();
                result.computeIfAbsent(id, k -> new ArrayList<>()).add(r);
            }
        }
        return result;
    }

    private void enrichChannelCollectionRow(ChannelReportController.ChannelIncomeDetailDto dto, List<Object[]> paymentRows, List<PaymentMethod> filter) {
        if (isChannelCancellationBill(dto.getBillTypeAtomic())) {
            dto.setStatus("Cancellation");
        } else if (dto.getBillTypeAtomic() == BillTypeAtomic.CHANNEL_REFUND_WITH_PAYMENT) {
            dto.setStatus("Refund");
        } else if (dto.isIsCancelled()) {
            dto.setStatus("Cancelled");
        } else if (dto.isIsRefunded()) {
            dto.setStatus("Refunded");
        } else {
            dto.setStatus("Active");
        }

        Map<PaymentMethod, Double> splits = new LinkedHashMap<>();
        List<String> cardRefs = new ArrayList<>();
        List<String> cardBanks = new ArrayList<>();
        if (paymentRows != null) {
            for (Object[] r : paymentRows) {
                PaymentMethod m = (PaymentMethod) r[1];
                if (m == null) {
                    continue;
                }
                double v = r[2] == null ? 0.0 : ((Number) r[2]).doubleValue();
                splits.merge(m, v, Double::sum);
                if (m == PaymentMethod.Card) {
                    String ref = r[3] == null ? "" : r[3].toString().trim();
                    String bnk = r[4] == null ? "" : r[4].toString().trim();
                    if (!ref.isEmpty() && !cardRefs.contains(ref)) {
                        cardRefs.add(ref);
                    }
                    if (!bnk.isEmpty() && !cardBanks.contains(bnk)) {
                        cardBanks.add(bnk);
                    }
                }
            }
        }

        PaymentMethod pm = dto.getPaymentMethod();
        if (pm == PaymentMethod.MultiplePaymentMethods || (pm == null && !splits.isEmpty())) {
            dto.setPaymentSplits(splits);
        }
        if (pm == PaymentMethod.Card || !dto.getPaymentSplits().isEmpty()) {
            // a Multiple Payment Methods bill also keeps its card details for its card part row
            dto.setCardRefNo(String.join(", ", cardRefs));
            dto.setCardBank(String.join(", ", cardBanks));
        }

        double collection = 0;
        for (Double d : channelCollectedByMethod(dto, filter).values()) {
            collection += d;
        }
        dto.setCollectionValue(collection);
    }

    private boolean isChannelCancellationBill(BillTypeAtomic bta) {
        return bta == BillTypeAtomic.CHANNEL_CANCELLATION_WITH_PAYMENT
                || bta == BillTypeAtomic.CHANNEL_CANCELLATION_WITH_PAYMENT_ONLINE_BOOKING;
    }

    /**
     * The payment method bucket a row belongs to. A bill with no payment
     * method is treated as Multiple when it has payment rows, otherwise as
     * None ("Other").
     */
    private PaymentMethod channelCollectionSectionMethod(ChannelReportController.ChannelIncomeDetailDto dto) {
        PaymentMethod pm = dto.getPaymentMethod();
        if (pm == null) {
            return dto.getPaymentSplits() != null && !dto.getPaymentSplits().isEmpty() ? PaymentMethod.MultiplePaymentMethods : PaymentMethod.None;
        }
        return pm;
    }

    /**
     * What a row contributes to the collection, per payment method. Multiple
     * payment bills contribute their splits (only the splits matching the
     * filter, when one is active); every other bill contributes its signed
     * total to its own method.
     */
    private Map<PaymentMethod, Double> channelCollectedByMethod(ChannelReportController.ChannelIncomeDetailDto dto, List<PaymentMethod> filter) {
        Map<PaymentMethod, Double> result = new LinkedHashMap<>();
        PaymentMethod key = channelCollectionSectionMethod(dto);
        if (key == PaymentMethod.MultiplePaymentMethods) {
            boolean countAll = filter == null || filter.isEmpty() || filter.contains(PaymentMethod.MultiplePaymentMethods);
            for (Map.Entry<PaymentMethod, Double> e : dto.getPaymentSplits().entrySet()) {
                if (countAll || filter.contains(e.getKey())) {
                    result.merge(e.getKey(), e.getValue(), Double::sum);
                }
            }
        } else {
            result.put(key, dto.getTotalAppoinmentFee());
        }
        return result;
    }

    private int channelCollectionMethodRank(PaymentMethod pm) {
        if (pm == PaymentMethod.Cash) {
            return 0;
        }
        if (pm == PaymentMethod.Card) {
            return 1;
        }
        if (pm == PaymentMethod.Agent) {
            return 2;
        }
        if (pm == PaymentMethod.Credit) {
            return 3;
        }
        if (pm == PaymentMethod.MultiplePaymentMethods) {
            return Integer.MAX_VALUE;
        }
        return 10 + pm.ordinal();
    }

    private String channelCollectionMethodLabel(PaymentMethod pm) {
        if (pm == PaymentMethod.Card) {
            return "Card (Credit/Debit)";
        }
        if (pm == PaymentMethod.MultiplePaymentMethods) {
            return "Multiple Payment Methods";
        }
        if (pm == PaymentMethod.None) {
            return "Other";
        }
        return pm.getLabel();
    }

    /**
     * Splits a Multiple Payment Methods row into one row per paid method.
     * Hospital fee, doctor fee and total fee are pro-rated by the paid amount
     * of each method, rounded to cents; the last part takes the remainder so
     * the parts add up exactly to the bill fees. Parts with a zero amount are
     * skipped; negative parts (cancellations, refunds) are kept. A bill with
     * no non-zero part is returned whole, under "Other", so it stays visible
     * and the section totals still match the report totals. When a payment
     * method filter is active, only the parts that match it are returned.
     */
    private List<ChannelReportController.ChannelIncomeDetailDto> splitChannelCollectionRowByPaymentMethod(ChannelReportController.ChannelIncomeDetailDto dto, List<PaymentMethod> filter) {
        List<ChannelReportController.ChannelIncomeDetailDto> parts = new ArrayList<>();

        Map<PaymentMethod, BigDecimal> paidByMethod = new LinkedHashMap<>();
        if (dto.getPaymentSplits() != null) {
            for (Map.Entry<PaymentMethod, Double> e : dto.getPaymentSplits().entrySet()) {
                if (e.getKey() == null || e.getValue() == null) {
                    continue;
                }
                BigDecimal paid = BigDecimal.valueOf(e.getValue());
                if (paid.signum() != 0) {
                    paidByMethod.put(e.getKey(), paid);
                }
            }
        }

        if (paidByMethod.isEmpty()) {
            parts.add(dto.copyForPaymentPart(PaymentMethod.None, dto.getCollectionValue(), dto.getHosFee(), dto.getDoctorFee(), dto.getTotalAppoinmentFee()));
            return parts;
        }

        boolean countAll = filter == null || filter.isEmpty() || filter.contains(PaymentMethod.MultiplePaymentMethods);

        List<PaymentMethod> methods = new ArrayList<>(paidByMethod.keySet());
        methods.sort((x, y) -> Integer.compare(channelCollectionMethodRank(x), channelCollectionMethodRank(y)));

        BigDecimal paidTotal = BigDecimal.ZERO;
        for (BigDecimal v : paidByMethod.values()) {
            paidTotal = paidTotal.add(v);
        }

        BigDecimal hosFee = BigDecimal.valueOf(dto.getHosFee());
        BigDecimal docFee = BigDecimal.valueOf(dto.getDoctorFee());
        BigDecimal totalFee = BigDecimal.valueOf(dto.getTotalAppoinmentFee());
        BigDecimal hosLeft = hosFee;
        BigDecimal docLeft = docFee;
        BigDecimal totalLeft = totalFee;
        for (int i = 0; i < methods.size(); i++) {
            PaymentMethod m = methods.get(i);
            BigDecimal paid = paidByMethod.get(m);
            BigDecimal hosPart;
            BigDecimal docPart;
            BigDecimal totalPart;
            if (i == methods.size() - 1) {
                hosPart = hosLeft;
                docPart = docLeft;
                totalPart = totalLeft;
            } else {
                hosPart = proRateToCents(hosFee, paid, paidTotal);
                docPart = proRateToCents(docFee, paid, paidTotal);
                totalPart = proRateToCents(totalFee, paid, paidTotal);
                hosLeft = hosLeft.subtract(hosPart);
                docLeft = docLeft.subtract(docPart);
                totalLeft = totalLeft.subtract(totalPart);
            }
            if (countAll || filter.contains(m)) {
                parts.add(dto.copyForPaymentPart(m, paid.doubleValue(),
                        hosPart.setScale(2, RoundingMode.HALF_UP).doubleValue(),
                        docPart.setScale(2, RoundingMode.HALF_UP).doubleValue(),
                        totalPart.setScale(2, RoundingMode.HALF_UP).doubleValue()));
            }
        }
        return parts;
    }

    /**
     * fee * paid / paidTotal, rounded once to cents. Zero when paidTotal is
     * zero (the last part then takes the whole fee as the remainder).
     */
    private BigDecimal proRateToCents(BigDecimal fee, BigDecimal paid, BigDecimal paidTotal) {
        if (paidTotal.signum() == 0) {
            return BigDecimal.ZERO;
        }
        return fee.multiply(paid).divide(paidTotal, 2, RoundingMode.HALF_UP);
    }

    private void buildChannelCollectionSections(ChannelReportController.WrapperDtoForChannelFutureIncome wrapperDto, List<ChannelReportController.ChannelIncomeDetailDto> dtoList, List<PaymentMethod> filter) {
        Map<PaymentMethod, ChannelReportController.PaymentMethodSectionDto> sectionMap = new HashMap<>();
        Map<PaymentMethod, Double> collected = new HashMap<>();

        for (ChannelReportController.ChannelIncomeDetailDto dto : dtoList) {
            PaymentMethod key = channelCollectionSectionMethod(dto);
            // A Multiple Payment Methods bill has no section of its own: each paid part
            // goes to the section of its payment method (#26843)
            List<ChannelReportController.ChannelIncomeDetailDto> sectionRows = key == PaymentMethod.MultiplePaymentMethods
                    ? splitChannelCollectionRowByPaymentMethod(dto, filter)
                    : Collections.singletonList(dto);
            for (ChannelReportController.ChannelIncomeDetailDto row : sectionRows) {
                PaymentMethod sectionKey = row.getPaymentMethod() == null ? PaymentMethod.None : row.getPaymentMethod();
                ChannelReportController.PaymentMethodSectionDto section = sectionMap.get(sectionKey);
                if (section == null) {
                    section = new ChannelReportController.PaymentMethodSectionDto();
                    section.setPaymentMethod(sectionKey);
                    section.setLabel(channelCollectionMethodLabel(sectionKey));
                    sectionMap.put(sectionKey, section);
                }
                section.getRows().add(row);
                section.setBillCount(section.getBillCount() + 1);
                section.setHosFeeTotal(section.getHosFeeTotal() + row.getHosFee());
                section.setDoctorFeeTotal(section.getDoctorFeeTotal() + row.getDoctorFee());
                section.setTotalAmount(section.getTotalAmount() + row.getTotalAppoinmentFee());
                section.setCollectionTotal(section.getCollectionTotal() + row.getCollectionValue());
            }

            for (Map.Entry<PaymentMethod, Double> e : channelCollectedByMethod(dto, filter).entrySet()) {
                collected.merge(e.getKey(), e.getValue(), Double::sum);
            }
        }

        List<ChannelReportController.PaymentMethodSectionDto> sections = new ArrayList<>(sectionMap.values());
        sections.sort((x, y) -> Integer.compare(channelCollectionMethodRank(x.getPaymentMethod()), channelCollectionMethodRank(y.getPaymentMethod())));
        wrapperDto.setSections(sections);

        List<PaymentMethod> collectedMethods = new ArrayList<>(collected.keySet());
        collectedMethods.sort((x, y) -> Integer.compare(channelCollectionMethodRank(x), channelCollectionMethodRank(y)));
        List<ChannelReportController.PaymentMethodCollectionDto> collections = new ArrayList<>();
        double grand = 0;
        for (PaymentMethod m : collectedMethods) {
            ChannelReportController.PaymentMethodCollectionDto c = new ChannelReportController.PaymentMethodCollectionDto();
            c.setPaymentMethod(m);
            c.setLabel(channelCollectionMethodLabel(m));
            c.setAmount(collected.get(m));
            collections.add(c);
            grand += c.getAmount();
        }
        wrapperDto.setCollections(collections);
        wrapperDto.setGrandCollectionTotal(grand);
        wrapperDto.setSummaryMethods(new ArrayList<>(collectedMethods));
    }

    private List<ChannelReportController.ChannelIncomeSummeryDto> buildChannelCollectionSummaryByDate(List<ChannelReportController.ChannelIncomeDetailDto> dtoList, List<PaymentMethod> filter) {
        Map<Date, ChannelReportController.ChannelIncomeSummeryDto> byDate = new LinkedHashMap<>();
        // Cancellation bills of this shift; their originals are not counted as active
        Set<Long> cancelledBillIds = new HashSet<>();
        for (ChannelReportController.ChannelIncomeDetailDto dto : dtoList) {
            if (isChannelCancellationBill(dto.getBillTypeAtomic())) {
                cancelledBillIds.add(dto.getBillId());
            }
        }

        for (ChannelReportController.ChannelIncomeDetailDto dto : dtoList) {
            ChannelReportController.ChannelIncomeSummeryDto sum = byDate.get(dto.getAppoinmentDate());
            if (sum == null) {
                sum = new ChannelReportController.ChannelIncomeSummeryDto();
                sum.setAppoimentDate(dto.getAppoinmentDate());
                byDate.put(dto.getAppoinmentDate(), sum);
            }

            for (Map.Entry<PaymentMethod, Double> e : channelCollectedByMethod(dto, filter).entrySet()) {
                sum.getMethodTotals().merge(e.getKey(), e.getValue(), Double::sum);
            }

            if (dto.isIsCancelled()) {
                if (!cancelledBillIds.contains(dto.getCancelBillId())) {
                    sum.setTotalActiveAppoinments(sum.getTotalActiveAppoinments() + 1);
                }
            } else if (dto.getBillTypeAtomic() == BillTypeAtomic.CHANNEL_REFUND_WITH_PAYMENT) {
                sum.setTotalRefundAppoinments(sum.getTotalRefundAppoinments() + 1);
                sum.setRefundTotal(sum.getRefundTotal() + dto.getTotalAppoinmentFee());
            } else if (isChannelCancellationBill(dto.getBillTypeAtomic())) {
                sum.setTotalCancelAppoinments(sum.getTotalCancelAppoinments() + 1);
                sum.setCancelTotal(sum.getCancelTotal() + dto.getTotalAppoinmentFee());
            } else {
                sum.setTotalActiveAppoinments(sum.getTotalActiveAppoinments() + 1);
            }

            sum.setTotalDocFee(sum.getTotalDocFee() + dto.getDoctorFee());
            sum.setTotalHosFee(sum.getTotalHosFee() + dto.getHosFee());
            sum.setTotalAmount(sum.getTotalAmount() + dto.getTotalAppoinmentFee());
        }

        for (ChannelReportController.ChannelIncomeSummeryDto sum : byDate.values()) {
            sum.setCashTotal(sum.getMethodTotal(PaymentMethod.Cash));
            sum.setCardTotal(sum.getMethodTotal(PaymentMethod.Card));
            sum.setCreditTotal(sum.getMethodTotal(PaymentMethod.Credit));
            sum.setAgentTotal(sum.getMethodTotal(PaymentMethod.Agent));
        }
        return new ArrayList<>(byDate.values());
    }


    public ChannelServiceCategorywiseDetailsWrapperDTO fetchAndGenerateChannelCategorywiseDetailsForShiftEnd(Long shiftStartBillId) {
        if (shiftStartBillId == null) {
            return null;
        }

        Object[] billMetaData = fetchShiftEndBillDetails(shiftStartBillId);

        if (billMetaData == null) {
            return null;
        }

        String creatorName = (String) billMetaData[0];
        Long creatorId = (Long) billMetaData[1];
        Date shiftStartAt = (Date) billMetaData[2];
        Date shiftEndAt = (Date) billMetaData[3];
        Long shiftEndBillId = (Long) billMetaData[4];

        List<ChannelServiceCategorywiseDetailsDTO> dtoList = fetchChannelCategorywiseDetailsForShiftEnd(shiftStartBillId, shiftEndBillId, creatorId);
        
        List<PharmacyIncomeBillDTO> pharmacyIncomeDtos = billService.fetchBillsAsPharmacyIncomeBillDTOs(shiftStartBillId, shiftEndBillId, creatorId);

        IncomeBundle pharmacyBundle = new IncomeBundle(pharmacyIncomeDtos);

        pharmacyBundle.fixDiscountsAndMarginsInRows();
        for (IncomeRow r : pharmacyBundle.getRows()) {
            if (r.getBill() == null) {
                continue;
            }
            if (r.getBill().getPaymentMethod() == null) {
                continue;
            }
            if (r.getBill().getPaymentMethod().equals(PaymentMethod.MultiplePaymentMethods)) {
                r.setPayments(billService.fetchBillPayments(r.getBill()));
            }
        }
        pharmacyBundle.generatePaymentDetailsForBills();
        
        List<OpdIncomeReportDTO> opdIncomeReportDtos = billService.fetchOpdIncomeReportDTOs(shiftStartBillId, shiftEndBillId, creatorId);

        IncomeBundle opdBundle = new IncomeBundle(opdIncomeReportDtos);
        for (IncomeRow dto : opdBundle.getRows()) {
            if (dto.getBill().getPaymentMethod() == PaymentMethod.MultiplePaymentMethods) {
                Bill batchBill = billService.fetchBatchBillOfIndividualBill(dto.getBill());
                dto.setBatchBill(batchBill);
                dto.setPayments(billService.fetchBillPayments(dto.getBill(), dto.getBatchBill()));
            }
        }

        opdBundle.generatePaymentDetailsForBillsAndBatchBills();

        ChannelServiceCategorywiseDetailsWrapperDTO wrapperDto = new ChannelServiceCategorywiseDetailsWrapperDTO();
        wrapperDto.setOpdBundle(opdBundle);
        wrapperDto.setPharmacyBundle(pharmacyBundle);
        wrapperDto.setDtoList(dtoList);
        wrapperDto.setBillingEndDate(shiftEndAt);
        wrapperDto.setCashierUserName(creatorName);
        wrapperDto.setBillingStartDate(shiftStartAt);

        return wrapperDto;

    }

    public ChannelReportController.WrapperDtoForChannelFutureIncome fetchAndGenerateChannelBookingBillsForShiftEnd(Long shiftStartBillId, List<Category> categoryList, List<PaymentMethod> paymentMethods) {
        if (shiftStartBillId == null) {
            return null;
        }

        Object[] billMetaData = fetchShiftEndBillDetails(shiftStartBillId);

        if (billMetaData == null) {
            return null;
        }

        String creatorName = (String) billMetaData[0];
        Long creatorId = (Long) billMetaData[1];
        Date shiftStartAt = (Date) billMetaData[2];
        Date shiftEndAt = (Date) billMetaData[3];
        Long shiftEndBillId = (Long) billMetaData[4];
        Institution hospital = (Institution) billMetaData[5];

        ChannelReportController.WrapperDtoForChannelFutureIncome  wrapperDto = fetchChannelBookingBillsForShiftEnd(shiftStartBillId, shiftEndBillId, creatorId, hospital, categoryList, paymentMethods);

        if (wrapperDto == null) {
            return null;
        }

        wrapperDto.setShiftStartAt(shiftStartAt);
        wrapperDto.setShiftEndAt(shiftEndAt);
        wrapperDto.setCashierUserName(creatorName);
        wrapperDto.setCashierId(creatorId);
        wrapperDto.setShiftStartBillId(shiftStartBillId);
        wrapperDto.setShiftEndBillId(shiftEndBillId);
        wrapperDto.setHospital(hospital);
        fillDoctorVoucherPaymentsForShiftEnd(wrapperDto, shiftStartBillId, shiftEndBillId, creatorId);

        return wrapperDto;

    }

    public ChannelReportController.WrapperDtoForChannelFutureIncome updateChannelBookingBillsForShitEnd(Long shiftStartBillId, Long shiftEndBillId, Long createrId, Institution hospital, List<Category> categoryList, List<PaymentMethod> paymentMethods,
                                                                                                Date shiftStartAt, Date shiftEndAt, String casherUserName) {
        ChannelReportController.WrapperDtoForChannelFutureIncome tempDto = fetchChannelBookingBillsForShiftEnd(shiftStartBillId, shiftEndBillId, createrId, hospital, categoryList, paymentMethods);

        if (tempDto == null) {
            return null;
        }                                                                                               

        tempDto.setShiftStartAt(shiftStartAt);
        tempDto.setShiftEndAt(shiftEndAt);
        tempDto.setCashierUserName(casherUserName);
        tempDto.setCashierId(createrId);
        tempDto.setShiftStartBillId(shiftStartBillId);
        tempDto.setShiftEndBillId(shiftEndBillId);
        tempDto.setHospital(hospital);
        fillDoctorVoucherPaymentsForShiftEnd(tempDto, shiftStartBillId, shiftEndBillId, createrId);

        return tempDto;
    }

    /**
     * Adds the channel doctor payments (vouchers) and their cancellations that the cashier made in
     * the shift. Both ways to pay a doctor are included: the Pay Doctor button after a completed
     * session and Payments - Pay Doctor. Only the shift and cashier filters apply: the cash leaves
     * the cashier's drawer whatever the institution, so the page's category and payment method
     * filters and the shift hospital are not used (#26849).
     */
    private void fillDoctorVoucherPaymentsForShiftEnd(ChannelReportController.WrapperDtoForChannelFutureIncome wrapperDto, Long shiftStartBillId, Long shiftEndBillId, Long createrId) {
        String jpql = "select new com.divudi.bean.channel.ChannelReportController.DoctorVoucherPaymentDto("
                + " b.id, "
                + " b.deptId, "
                + " b.billTypeAtomic, "
                + " b.createdAt, "
                + " sp.name, "
                + " b.paymentMethod, "
                + " COALESCE(b.netTotal, 0), "
                + " b.cancelled, "
                + " pb.id) "
                + " from Bill b "
                + " left join b.staff st "
                + " left join st.person sp "
                + " left join b.billedBill pb "
                + " where b.retired = :ret "
                + " and b.billTypeAtomic in :bta "
                + " and b.id > :shiftStartBillId "
                + " and b.creater.id = :createrId ";

        Map<String, Object> params = new HashMap<>();
        params.put("ret", false);
        params.put("bta", Arrays.asList(
                BillTypeAtomic.PROFESSIONAL_PAYMENT_FOR_STAFF_FOR_CHANNELING_SERVICE,
                BillTypeAtomic.PROFESSIONAL_PAYMENT_FOR_STAFF_FOR_CHANNELING_SERVICE_SESSION,
                BillTypeAtomic.PROFESSIONAL_PAYMENT_FOR_STAFF_FOR_CHANNELING_SERVICE_RETURN));
        params.put("shiftStartBillId", shiftStartBillId);
        params.put("createrId", createrId);

        if (shiftEndBillId != null) {
            jpql += " and b.id < :shiftEndBillId ";
            params.put("shiftEndBillId", shiftEndBillId);
        }

        jpql += " order by b.createdAt, b.id";

        // Strict: a failed query must not look like a shift with no doctor payments
        List<ChannelReportController.DoctorVoucherPaymentDto> rows = (List<ChannelReportController.DoctorVoucherPaymentDto>) billFacade.findLightsByJpqlStrict(jpql, params);
        if (rows == null) {
            rows = new ArrayList<>();
        }
        fillDoctorVoucherPaymentSessions(rows);

        double total = 0;
        for (ChannelReportController.DoctorVoucherPaymentDto row : rows) {
            total += row.getAmount();
        }
        wrapperDto.setDoctorVoucherPayments(rows);
        wrapperDto.setDoctorVoucherPaymentTotal(total);
    }

    /**
     * Sets the session of each doctor voucher row. Pay Doctor after a completed session saves the
     * session only on the BillSession that refers to the payment bill (the bill's singleBillSession
     * link is not stored), so the session is read from there. A cancellation shows the session of
     * the payment it cancels. One batched query; rows without a session stay blank (#26849).
     */
    private void fillDoctorVoucherPaymentSessions(List<ChannelReportController.DoctorVoucherPaymentDto> rows) {
        Set<Long> sessionBillIds = new LinkedHashSet<>();
        for (ChannelReportController.DoctorVoucherPaymentDto row : rows) {
            if (row.getSessionBillId() != null) {
                sessionBillIds.add(row.getSessionBillId());
            }
        }
        if (sessionBillIds.isEmpty()) {
            return;
        }

        String jpql = "select bs.bill.id, si.sessionDate, si.name "
                + " from BillSession bs "
                + " join bs.sessionInstance si "
                + " where bs.retired = :ret "
                + " and bs.bill.id in :billIds "
                + " order by bs.id";
        Map<String, Object> params = new HashMap<>();
        params.put("ret", false);
        params.put("billIds", new ArrayList<>(sessionBillIds));

        List<Object[]> sessionRows = (List<Object[]>) billSessionFacade.findLightsByJpqlStrict(jpql, params);
        Map<Long, Object[]> sessionByBill = new HashMap<>();
        if (sessionRows != null) {
            for (Object[] r : sessionRows) {
                // First session per bill wins, so a payment never gets more than one row
                sessionByBill.putIfAbsent((Long) r[0], r);
            }
        }

        for (ChannelReportController.DoctorVoucherPaymentDto row : rows) {
            Object[] r = sessionByBill.get(row.getSessionBillId());
            if (r != null) {
                row.setSession((Date) r[1], (String) r[2]);
            }
        }
    }

    public Map getForeignFeesForDoctorAndInstitutionFromServiceSession(ServiceSession ss) {

        String sql = "Select fee From ItemFee fee "
                + " where fee.retired = false "
                + " and fee.serviceSession = :ss ";

        Map params = new HashMap<>();
        params.put("ss", ss);

        List<ItemFee> itemFeeList = itemFeeFacade.findAggregates(sql, params);

        double docForeignFee = 0;
        double hosForeignFee = 0;

        for (ItemFee f : itemFeeList) {
            if (f.getFeeType() == FeeType.OwnInstitution && f.getFee() > 0) {
                hosForeignFee += f.getFfee();
            } else if (f.getFeeType() == FeeType.Staff && f.getFee() > 0) {
                docForeignFee += f.getFfee();
            }
        }

        Map<String, Double> fees = new HashMap<>();

        fees.put("docForeignFee", docForeignFee);
        fees.put("hosForeignFee", hosForeignFee);

        return fees;

//        ItemFee fee = new ItemFee();
//        fee.isRetired();
//        fee.getServiceSession();
//        fee.getFeeType();
//        fee.getName();
    }

    public Map getLocalFeesForDoctorAndInstitutionFromServiceSession(ServiceSession ss) {

        String sql = "Select fee From ItemFee fee "
                + " where fee.retired = false "
                + " and fee.serviceSession = :ss ";

        Map params = new HashMap<>();
        params.put("ss", ss);

        List<ItemFee> itemFeeList = itemFeeFacade.findAggregates(sql, params);

        double docFee = 0;
        double hosFee = 0;

        for (ItemFee f : itemFeeList) {
            if (f.getFeeType() == FeeType.OwnInstitution && f.getFee() > 0) {
                hosFee += f.getFee();
            } else if (f.getFeeType() == FeeType.Staff && f.getFee() > 0) {
                docFee += f.getFee();
            }
        }

        Map<String, Double> fees = new HashMap<>();

        fees.put("docFee", docFee);
        fees.put("hosFee", hosFee);

        return fees;

    }
    @EJB
    private OnlineBookingFacade onlineBookingFacade;

    public void updateAndSaveOnlineBooking(OnlineBooking newBooking, SessionInstance session) {
        newBooking.setHospital(session.getInstitution());
        newBooking.setDepartment(session.getDepartment());
        newBooking.setPaid(false);
        newBooking.setOnlineBookingStatus(OnlineBookingStatus.PENDING);

        if (newBooking.getId() == null) {
            onlineBookingFacade.create(newBooking);
        } else {
            onlineBookingFacade.edit(newBooking);
        }
    }

    /**
     * Locks the session row in the database, recounts its bookings and, only if it still has room,
     * reserves the agent booking, all in one transaction. The row lock keeps the maximum when more
     * than one application server books against the same database, which SessionBookingLock alone
     * cannot (#25050).
     *
     * @throws ChannelSessionFullException when the session has reached its maximum
     */
    public Bill reserveAgentBookingThroughApiWithinCapacity(OnlineBooking newBooking, SessionInstance session, String refNo, Institution creditCompany) {
        SessionInstance locked = lockAndRecountSession(session);
        // Open holds are left out of the booked count, but each will need a place when completed (#25053)
        if (isFullyBookedSession(locked, countOpenAgentHolds(locked))) {
            throw new ChannelSessionFullException("Session is Full. Can't add online bookings");
        }
        return addToReserveAgentBookingThroughApi(false, newBooking, locked, refNo, null, creditCompany);
    }

    /**
     * Locks the session row, recounts its bookings and settles the held agent booking only if the
     * session still has room, all in one transaction (#25050).
     *
     * @throws ChannelSessionFullException when the session has reached its maximum
     */
    public Bill settleOnlineAgentInitialBookingWithinCapacity(BillSession preBillSession, String refNo, double agencyCharge) {
        SessionInstance locked = lockAndRecountSession(preBillSession.getSessionInstance());
        // A /complete for the same hold on another server may have settled it while this one waited for the lock
        rejectIfHoldNoLongerOpen(preBillSession);
        if (isFullyBookedSession(locked)) {
            throw new ChannelSessionFullException("Session is Full. Can't add online bookings");
        }
        return settleOnlineAgentInitialBooking(preBillSession, refNo, agencyCharge);
    }

    /**
     * Agent API holds (/save) on the session that are neither completed nor cancelled (#25053).
     * A cancelled hold only changes its OnlineBooking, so the booking status decides.
     */
    public long countOpenAgentHolds(SessionInstance session) {
        String jpql = "select count(bs) from BillSession bs join bs.bill b join b.onlineBooking ob "
                + " where bs.retired=false"
                + " and bs.sessionInstance=:si"
                + " and b.retired=false"
                + " and b.cancelled=false"
                + " and b.billTypeAtomic=:bta"
                + " and b.paidBill is null"
                + " and ob.canceled=false"
                + " and ob.onlineBookingStatus=:pending";
        Map<String, Object> params = new HashMap<>();
        params.put("si", session);
        params.put("bta", BillTypeAtomic.CHANNEL_BOOKING_FOR_PAYMENT_ONLINE_PENDING_PAYMENT);
        params.put("pending", OnlineBookingStatus.PENDING);
        Long count = getBillSessionFacade().findLongByJpql(jpql, params);
        return count == null ? 0L : count;
    }

    /**
     * The one capacity check for staff booking screens (main screen and month view). Recounts the
     * session's bookings from the booking rows and compares them, plus open agent holds, with the
     * session maximum, so the stored counts being stale cannot let a full session through (#25074).
     * Do not reimplement this in a controller; change it here.
     * <p>
     * Limits: the session row lock taken here does NOT outlive this call (it is released when the
     * method returns, before the caller saves), so it gives a fresh recount, not a serialising
     * guard. Serialising check and save on one server comes from SessionBookingLock, which the
     * caller must hold around both. Across several servers these screens are still not covered
     * (tracked in issue #25066).
     *
     * @param reservedBooking true when the booking takes one of the session's reserved numbers
     * @return true when the session has no room for the booking
     */
    public boolean isSessionFullForNewBooking(SessionInstance session, boolean reservedBooking) {
        SessionInstance locked = lockAndRecountSession(session);
        return isFullyBookedSession(locked, countOpenAgentHolds(locked), reservedBooking);
    }

    // A projection reads the database row, not an entity another server may have left stale in this server's cache
    private void rejectIfHoldNoLongerOpen(BillSession preBillSession) {
        String jpql = "select b.paid, b.cancelled, b.refunded, b.retired, bs.retired, pb.id "
                + " from BillSession bs join bs.bill b left join b.paidBill pb "
                + " where bs.id=:id";
        Map<String, Object> params = new HashMap<>();
        params.put("id", preBillSession.getId());
        List<Object[]> rows = getBillSessionFacade().findObjectArrayByJpql(jpql, params, TemporalType.TIMESTAMP);
        if (rows == null || rows.isEmpty() || rows.get(0) == null) {
            throw new ChannelBookingNotAvailableException("Appoinment : No Appoinment available for the ref no.");
        }
        Object[] row = rows.get(0);
        if (Boolean.TRUE.equals(row[0]) || row[5] != null) {
            throw new ChannelBookingNotAvailableException("Appoinment : Appoinment Booking for the ref no is already completed.");
        }
        if (Boolean.TRUE.equals(row[1]) || Boolean.TRUE.equals(row[2]) || Boolean.TRUE.equals(row[3]) || Boolean.TRUE.equals(row[4])) {
            throw new ChannelBookingNotAvailableException("Appoinment : Appoinment is no longer available. Cant complete the booking.");
        }
    }

    // Must be the first database access of the transaction: MySQL's consistent reads that follow
    // then see every booking another server committed before it released the row lock.
    private SessionInstance lockAndRecountSession(SessionInstance session) {
        SessionInstance locked = sessionInstanceFacade.findWithLock(session.getId());
        fillBillSessionsAndUpdateBookingsCountInSessionInstance(locked);
        return locked;
    }

    public Bill addToReserveAgentBookingThroughApi(boolean forReservedNumbers, OnlineBooking newBooking, SessionInstance session, String refNo, WebUser user, Institution creditCompany) {
        //saveOrUpdatePatientDetails(patient);
        updateAndSaveOnlineBooking(newBooking, session);
        Bill savingTemporaryBill = createAgentInitialBookingBill(newBooking, session);
        if (savingTemporaryBill == null) {
            return null;
        }
        BillItem savingBillItemForSession = createSessionItem(savingTemporaryBill, refNo, session);
        savingTemporaryBill.setAgentRefNo(refNo);
        savingTemporaryBill.setCreditCompany(creditCompany);

        BillSession savingTemporaryBillSession = createBillSession(savingTemporaryBill, savingBillItemForSession, forReservedNumbers, session);

        List<BillFee> savingBillFees = new ArrayList<>();

        List<BillFee> savingBillFeesFromSession = createBillFeeForSessions(savingTemporaryBill, savingBillItemForSession, false, null);

        List<BillFee> savingBillFeesFromAdditionalItems = new ArrayList<>();

        if (savingBillFeesFromSession != null) {
            savingBillFees.addAll(savingBillFeesFromSession);
        }
        if (!savingBillFeesFromAdditionalItems.isEmpty()) {
            savingBillFees.addAll(savingBillFeesFromAdditionalItems);
        }

        List<BillItem> savingBillItems = new ArrayList<>();
        savingBillItems.add(savingBillItemForSession);
        getBillItemFacade().edit(savingBillItemForSession);
        savingBillItemForSession.setHospitalFee(billBeanController.calFeeValue(FeeType.OwnInstitution, savingBillItemForSession));
        savingBillItemForSession.setStaffFee(billBeanController.calFeeValue(FeeType.Staff, savingBillItemForSession));
        savingBillItemForSession.setBillSession(savingTemporaryBillSession);

        getBillSessionFacade().edit(savingTemporaryBillSession);
        savingTemporaryBill.setHospitalFee(billBeanController.calFeeValue(FeeType.OwnInstitution, savingTemporaryBill));
        savingTemporaryBill.setStaffFee(billBeanController.calFeeValue(FeeType.Staff, savingTemporaryBill));
        savingTemporaryBill.setSingleBillItem(savingBillItemForSession);
        savingTemporaryBill.setSingleBillSession(savingTemporaryBillSession);
        savingTemporaryBill.setBillItems(savingBillItems);
        savingTemporaryBill.setBillFees(savingBillFees);

        newBooking.setHospitalFee(savingTemporaryBill.getHospitalFee());
        newBooking.setDoctorFee(savingTemporaryBill.getStaffFee());

        savingTemporaryBill.setBalance(savingTemporaryBill.getNetTotal());
        calculateBillTotalsFromBillFees(savingTemporaryBill, savingBillFees);

        getBillFacade().edit(savingTemporaryBill);
        getBillSessionFacade().edit(savingTemporaryBillSession);
        getOnlineBookingFacade().edit(newBooking);

        return savingTemporaryBill;
    }

    public OnlineBookingFacade getOnlineBookingFacade() {
        return onlineBookingFacade;
    }

    public void setOnlineBookingFacade(OnlineBookingFacade onlineBookingFacade) {
        this.onlineBookingFacade = onlineBookingFacade;
    }

    public List<ItemFee> findServiceSessionFees(ServiceSession ss) {
        String sql;
        Map m = new HashMap();
        sql = "Select f from ItemFee f "
                + " where f.retired=false "
                + " and (f.serviceSession=:ses "
                + " or f.item=:ses )"
                + " order by f.id";
        m.put("ses", ss);
        List<ItemFee> tfs = itemFeeFacade.findByJpql(sql, m);
        return tfs;
    }

    private void calculateBillTotalsFromBillFees(Bill billToCaclculate, List<BillFee> billfeesAvailable) {
        double calculatingGrossBillTotal = 0.0;
        double calculatingNetBillTotal = 0.0;

        for (BillFee iteratingBillFee : billfeesAvailable) {
            if (iteratingBillFee.getFee() == null) {
                continue;
            }

            calculatingGrossBillTotal += iteratingBillFee.getFeeGrossValue();
            calculatingNetBillTotal += iteratingBillFee.getFeeValue();

        }
        billToCaclculate.setDiscount(calculatingGrossBillTotal - calculatingNetBillTotal);
        billToCaclculate.setNetTotal(calculatingNetBillTotal);
        billToCaclculate.setTotal(calculatingGrossBillTotal);
        getBillFacade().edit(billToCaclculate);
    }

    @Deprecated
    private String generateBillNumberDeptId(Bill bill) {
        String suffix = bill.getDepartment().getDepartmentCode();
        BillClassType billClassType = null;
        BillType[] billTypes = {BillType.ChannelAgent, BillType.ChannelCash, BillType.ChannelOnCall, BillType.ChannelStaff, BillType.ChannelCredit};
        List<BillType> bts = Arrays.asList(billTypes);
        BillType billType = null;
        String deptId = null;
        if (bill instanceof BilledBill) {

            billClassType = BillClassType.BilledBill;
            if (bill.getBillType() == BillType.ChannelOnCall || bill.getBillType() == BillType.ChannelStaff) {
                billType = bill.getBillType();
                if (billType == BillType.ChannelOnCall) {
                    suffix += "BKONCALL";
                } else {
                    suffix += "BKSTAFF";
                }
                deptId = billNumberBean.departmentBillNumberGenerator(bill.getInstitution(), bill.getDepartment(), billType, billClassType, suffix);
            } else {
                suffix += "CHANN";
                deptId = billNumberBean.departmentBillNumberGenerator(bill.getInstitution(), bill.getDepartment(), bts, billClassType, suffix);
            }
        }

        if (bill instanceof CancelledBill) {
            suffix += "CHANNCAN";
            billClassType = BillClassType.CancelledBill;
            deptId = billNumberBean.departmentBillNumberGenerator(bill.getInstitution(), bill.getDepartment(), bts, billClassType, suffix);
        }

        if (bill instanceof RefundBill) {
            suffix += "CHANNREF";
            billClassType = BillClassType.RefundBill;
            deptId = billNumberBean.departmentBillNumberGenerator(bill.getInstitution(), bill.getDepartment(), bts, billClassType, suffix);
        }

        return deptId;
    }

    public List<Bill> fetchOnlineBookingsAgentPaidToHospitalBills(Date fromDate, Date toDate, Institution hospital, Institution agent, String billStatus) {

        String sql = "select bill from Bill bill "
                + " where bill.retired = :ret "
                + " and bill.toInstitution = :toIns"
                + " and bill.createdAt between :fromDate and :toDate";

        Map params = new HashMap();

        params.put("fromDate", fromDate);
        params.put("toDate", toDate);
        params.put("ret", false);
        params.put("toIns", hospital);

        if (agent != null) {
            sql += " and bill.fromInstitution = :fromIns";
            params.put("fromIns", agent);
        }
        if (billStatus != null && !billStatus.isEmpty()) {
            switch (billStatus) {
                case "Completed":
                    sql += " and bill.billType = :type";
                    params.put("type", BillType.ChannelOnlineBookingAgentPaidToHospital);
                    break;

                case "Cancelled":
                    sql += " and bill.billType = :type";
                    params.put("type", BillType.ChannelOnlineBookingAgentPaidToHospitalBillCancellation);
                    break;

                default:
                    sql += " and bill.billType in :type";
                    BillType[] bts = {BillType.ChannelOnlineBookingAgentPaidToHospital, BillType.ChannelOnlineBookingAgentPaidToHospitalBillCancellation};
                    params.put("type", Arrays.asList(bts));
                    break;
            }
        }

        sql += " order by bill.createdAt desc";

        return getBillFacade().findByJpql(sql, params, TemporalType.TIMESTAMP);
    }

    public List<OnlineBooking> fetchOnlineBookings(Date fromDate, Date toDate, Institution agent, Institution hospital, boolean paid, List<OnlineBookingStatus> status) {
        String sql = "Select ob from OnlineBooking ob"
                + " where ob.onlineBookingStatus in :status "
                + " and ob.retired = :retire "
                + " and ob.paidToHospital = :paid "
                + " and ob.createdAt between :from and :to";

        Map params = new HashMap<>();
        params.put("status", status);
        params.put("retire", false);
        params.put("from", fromDate);
        params.put("to", toDate);
        params.put("paid", paid);

        if (agent != null) {
            sql += " and ob.agency = :agent";
            params.put("agent", agent);
        }
        if (hospital != null) {
            sql += " and ob.hospital = :hospital";
            params.put("hospital", hospital);
        }

        sql += " order by ob.createdAt desc";

        List<OnlineBooking> list = getOnlineBookingFacade().findByJpql(sql, params, TemporalType.TIMESTAMP);
        List<OnlineBooking> listNew = new ArrayList<>();

        for (OnlineBooking ob : list) {
            if (ob.getOnlineBookingStatus() == OnlineBookingStatus.DOCTOR_CANCELED) {
                if (findBillFromOnlineBooking(ob).getPaidBill() != null && findBillFromOnlineBooking(ob).getPaidBill().getCancelledBill().getPaymentMethod() != PaymentMethod.OnlineBookingAgent) {
                    listNew.add(ob);
                }
            } else {
                listNew.add(ob);
            }
        }

        return listNew;
    }

    public List<OnlineBooking> fetchAllOnlineBookings(Date fromDate, Date toDate, Institution agent, Institution hospital, Boolean paid, List<OnlineBookingStatus> status) {
        String sql = "Select ob from OnlineBooking ob"
                + " where ob.onlineBookingStatus in :status "
                + " and ob.retired = :retire "
                + " and ob.createdAt between :from and :to";

        Map params = new HashMap<>();
        params.put("status", status);
        params.put("retire", false);
        params.put("from", fromDate);
        params.put("to", toDate);

        if (agent != null) {
            sql += " and ob.agency = :agent";
            params.put("agent", agent);
        }
        if (hospital != null) {
            sql += " and ob.hospital = :hospital";
            params.put("hospital", hospital);
        }
        if (paid != null) {
            sql += " and ob.paidToHospital = :paid ";
            params.put("paid", paid);
        }

        sql += " order by ob.createdAt desc";

        return getOnlineBookingFacade().findByJpql(sql, params, TemporalType.TIMESTAMP);
    }

    public Institution findCreditCompany(String code, String name, InstitutionType type) {
        Map params = new HashMap();

        String jpql = "Select i from Institution i where i.retired = false "
                + " and UPPER(i.code) = UPPER(:code) "
                + " and i.institutionType = :type";

        if (name != null && !name.isEmpty()) {
            jpql += " and i.name = :name ";
            params.put("name", name.trim());
        }

        params.put("code", code);
        params.put("type", type);

        return institutionFacade.findFirstByJpql(jpql, params);
    }

    private Bill createAgentInitialBookingBill(OnlineBooking newBooking, SessionInstance session) {
        Bill bill = new BilledBill();
        bill.setStaff(session.getOriginatingSession().getStaff());
        //bill.setToStaff(toStaff);
        bill.setAppointmentAt(session.getSessionDate());

        if (newBooking.isForeignStatus()) {
            bill.setTotal(session.getOriginatingSession().getTotalFfee());
            bill.setNetTotal(session.getOriginatingSession().getTotalFfee());
        } else {
            bill.setTotal(session.getOriginatingSession().getTotal());
            bill.setNetTotal(session.getOriginatingSession().getTotal());
        }

        bill.setPaymentMethod(PaymentMethod.OnCall);
        bill.setOnlineBooking(newBooking);
        bill.setPaid(false);
        bill.setPaidAmount(0.0);
        bill.setPaidBill(null);
        bill.setBillType(BillType.ChannelOnCall);
        bill.setBillTypeAtomic(BillTypeAtomic.CHANNEL_BOOKING_FOR_PAYMENT_ONLINE_PENDING_PAYMENT);
        String deptId = billNumberBean.departmentBillNumberGeneratorYearlyInNewTransaction(session.getDepartment(), BillTypeAtomic.CHANNEL_BOOKING_FOR_PAYMENT_ONLINE_PENDING_PAYMENT);

        if (deptId.equals("")) {
            return null;
        }
        bill.setDeptId(deptId);
        bill.setInsId(deptId);

        bill.setBillDate(new Date());
        bill.setBillTime(new Date());
        bill.setCreatedAt(new Date());

        bill.setToDepartment(session.getDepartment());
        bill.setDepartment(session.getDepartment());
        bill.setToInstitution(session.getInstitution());
        bill.setInstitution(session.getInstitution());

        getBillFacade().create(bill);
        newBooking.setBill(bill);

        if (bill.getBillType() == BillType.ChannelCash || bill.getBillType() == BillType.ChannelAgent || bill.getBillType() == BillType.ChannelStaff) {
            bill.setPaidBill(bill);
            getBillFacade().edit(bill);
        }
        return bill;
    }

    public List<BillItem> findBillItemFromRefNo(String refNo) {
        Map params = new HashMap();
        String jpql = "Select bi from BillItem bi"
                + " where bi.AgentRefNo = :ref"
                + " And bi.retired = false";

        params.put("ref", refNo);
        return billItemFacade.findByJpql(jpql, params);

    }

    //this is for physical agentBookings not for online bookings
    public boolean checkDuplicateAgentRefNo(Institution creditCompany, String refNo) {

        Map params = new HashMap();
        params.put("type", BillType.ChannelAgent);
        params.put("bta", BillTypeAtomic.CHANNEL_BOOKING_WITH_PAYMENT);
        params.put("retire", false);
        params.put("refNo", refNo);

        StringBuilder sql = new StringBuilder("Select count(bill) from Bill bill where "
                + " bill.billType = :type and bill.billTypeAtomic = :bta and bill.agentRefNo = :refNo and"
                + " bill.retired = :retire");

        if (creditCompany != null) {
            sql.append(" and bill.creditCompany = :company");
            params.put("company", creditCompany);
        }

        Long count = getBillFacade().countByJpql(sql.toString(), params);

        if (count != null && count > 0) {
            return true;
        }

        return false;
    }

    private BillItem createSessionItem(Bill bill, String refNo, SessionInstance session) {
        BillItem bi = new BillItem();
        bi.setAdjustedValue(0.0);
        bi.setAgentRefNo(refNo);
        bi.setBill(bill);
        bi.setBillTime(new Date());
        bi.setCreatedAt(new Date());
        bi.setItem(session.getOriginatingSession());
        bi.setQty(1.0);
        bi.setSessionDate(session.getSessionAt());

        if (bill.getOnlineBooking() != null && bill.getOnlineBooking().isForeignStatus()) {
            bi.setGrossValue(session.getOriginatingSession().getTotalFfee());
            bi.setNetRate(session.getOriginatingSession().getTotalFfee());
            bi.setNetValue(session.getOriginatingSession().getTotalFfee());
            bi.setRate(session.getOriginatingSession().getTotalFfee());
        } else {
            bi.setGrossValue(session.getOriginatingSession().getTotal());
            bi.setNetRate(session.getOriginatingSession().getTotal());
            bi.setNetValue(session.getOriginatingSession().getTotal());
            bi.setRate(session.getOriginatingSession().getTotal());
        }

        billItemFacade.create(bi);
        return bi;
    }

    private List<BillSession> getAllBillSessionForSessionInstance(SessionInstance ss) {
        List<BillSession> allBillSessions = new ArrayList<>();
        BillType[] billTypes = {
            BillType.ChannelAgent,
            BillType.ChannelCash,
            BillType.ChannelOnCall,
            BillType.ChannelStaff,
            BillType.ChannelCredit,
            BillType.ChannelResheduleWithPayment,
            BillType.ChannelResheduleWithOutPayment,};

        List<BillType> bts = Arrays.asList(billTypes);
        String sql = "Select bs "
                + " From BillSession bs "
                + " where bs.retired=false"
                + " and bs.bill.billType in :bts"
                + " and type(bs.bill)=:class "
                + " and bs.sessionInstance=:ss "
                + " order by bs.serialNo ";
        HashMap<String, Object> hh = new HashMap<>();

        Bill b = new Bill();
        b.getBillTypeAtomic();
        hh.put("bts", bts);
        hh.put("class", BilledBill.class);
        hh.put("ss", ss);
        return getBillSessionFacade().findByJpql(sql, hh, TemporalType.DATE);
    }

    private List<Integer> getAllBillSessionSerialNumbersForSessionInstance(SessionInstance ss) {
        List<BillSession> allBillSessions = new ArrayList<>();
        BillType[] billTypes = {
            BillType.ChannelAgent,
            BillType.ChannelCash,
            BillType.ChannelOnCall,
            BillType.ChannelStaff,
            BillType.ChannelCredit,
            BillType.ChannelResheduleWithPayment,
            BillType.ChannelResheduleWithOutPayment,};

        List<BillType> bts = Arrays.asList(billTypes);
        String sql = "Select bs.serialNo "
                + " From BillSession bs "
                + " where bs.retired=false"
                + " and bs.bill.billType in :bts"
                + " and type(bs.bill)=:class "
                + " and bs.sessionInstance=:ss "
                + " order by bs.serialNo ";
        HashMap<String, Object> hh = new HashMap<>();

        Bill b = new Bill();
        b.getBillTypeAtomic();
        hh.put("bts", bts);
        hh.put("class", BilledBill.class);
        hh.put("ss", ss);
        return (List<Integer>) getBillSessionFacade().findLightsByJpql(sql, hh, TemporalType.DATE);
    }

    public List getReleasedAppoinmentNumbersForApiBookings(SessionInstance ss, List<Integer> reservedNumbers) {
        long nextNumber = 1L;

        if (ss.getNextAvailableAppointmentNumber() != null) {
            nextNumber = ss.getNextAvailableAppointmentNumber();
        }

        List releasedNumberList = new ArrayList();

        List<Integer> reservedSerialNumbers = getAllBillSessionSerialNumbersForSessionInstance(ss);

        Set<Integer> unavailableNumbers = new HashSet<>(reservedSerialNumbers);
        unavailableNumbers.addAll(reservedNumbers);

        for (int i = 1; i < nextNumber; ++i) {
            if (!unavailableNumbers.contains(i)) {
                releasedNumberList.add(i);
            }
        }
        return releasedNumberList;
    }

    /**
     * Recounts one session after staff moved a booking. Works on a fresh read of the session, so
     * no stale copy is saved over its other fields. Returns the recounted session, or null when
     * it cannot be read. The caller copies the counts to its own copy.
     */
    public SessionInstance recountSessionAfterMove(SessionInstance pageCopy) {
        if (pageCopy == null || pageCopy.getId() == null) {
            return null;
        }
        SessionInstance fresh = sessionInstanceFacade.findWithoutCache(pageCopy.getId());
        if (fresh == null) {
            return null;
        }
        fillBillSessionsAndUpdateBookingsCountInSessionInstance(fresh);
        return fresh;
    }

    public void fillBillSessionsAndUpdateBookingsCountInSessionInstance(SessionInstance session) {

        if (session == null) {
            return;
        }

        BillType[] billTypes = {
            BillType.ChannelAgent,
            BillType.ChannelCash,
            BillType.ChannelOnCall,
            BillType.ChannelStaff,
            BillType.ChannelCredit,
            BillType.ChannelResheduleWithPayment,
            BillType.ChannelResheduleWithOutPayment,};

        List<BillType> bts = Arrays.asList(billTypes);
        // One projection query instead of loading BillSession entities and lazily touching bill/paidBillSession per row (#24923)
        // fb1..fb3 are the bills of the earlier bill sessions of a reschedule chain: an online origin shows there (#27090)
        String sql = "Select bs.serialNo, bs.reservedBooking, bs.completed, b.billTypeAtomic, b.cancelled, b.refunded, pbs.id, "
                + " rts.id, fb1.billTypeAtomic, fb2.billTypeAtomic, fb3.billTypeAtomic "
                + " From BillSession bs "
                + " join bs.bill b "
                + " left join bs.paidBillSession pbs "
                + " left join bs.rescheduledToBillSession rts "
                + " left join bs.rescheduledFromBillSession f1 left join f1.bill fb1 "
                + " left join f1.rescheduledFromBillSession f2 left join f2.bill fb2 "
                + " left join f2.rescheduledFromBillSession f3 left join f3.bill fb3 "
                + " where bs.retired=false"
                + " and b.billType in :bts"
                + " and type(b)=:class "
                + " and b.billTypeAtomic != :bta"
                + " and bs.sessionInstance=:ss "
                + " order by bs.serialNo ";
        HashMap<String, Object> hh = new HashMap<>();

        hh.put("bts", bts);
        hh.put("bta", BillTypeAtomic.CHANNEL_BOOKING_FOR_PAYMENT_ONLINE_PENDING_PAYMENT);
        hh.put("class", BilledBill.class);
        hh.put("ss", session);

        List<Object[]> billSessions = getBillSessionFacade().findObjectArrayByJpql(sql, hh, TemporalType.DATE);

        // Initialize counts
        long bookedPatientCount = 0;
        long paidPatientCount = 0;
        long completedPatientCount = 0;
        long cancelPatientCount = 0;
        long refundedPatientCount = 0;
        long onCallPatientCount = 0;
        long reservedBookingCount = 0;
        long sessionStartingNumber = 0;
        long nextAvailableAppointmentNumber = 0;

        if (session.getOriginatingSession()
                .getSessionStartingNumber() != null
                && !session.getOriginatingSession().getSessionStartingNumber().trim().equals("")) {

            int ssn = Integer.parseInt(session.getOriginatingSession().getSessionStartingNumber().trim());
            sessionStartingNumber = ssn;
        } else {
            sessionStartingNumber = 1; // Use 1 instead of 01 since it's an integer
        }

        if (billSessions == null) {
            session.setBookedPatientCount(0l);
            session.setPaidPatientCount(0l);
            session.setCompletedPatientCount(0l);
            session.setRemainingPatientCount(0l);
            session.setNextAvailableAppointmentNumber(sessionStartingNumber);
            sessionInstanceFacade.edit(session);
            return;
        }
        List<Integer> serialnumbersBySelectedSessionInstance = new ArrayList<>();
        // Loop through billSessions to calculate counts
        for (Object[] row : billSessions) {
            if (row == null) {
                continue;
            }
            Integer serialNo = (Integer) row[0];
            boolean reservedBooking = row[1] != null && (Boolean) row[1];
            boolean completed = row[2] != null && (Boolean) row[2];
            BillTypeAtomic billTypeAtomic = (BillTypeAtomic) row[3];
            boolean cancelled = row[4] != null && (Boolean) row[4];
            boolean refunded = row[5] != null && (Boolean) row[5];
            boolean hasPaidBillSession = row[6] != null;
            boolean rescheduledAway = row[7] != null;
            boolean onlineOrigin = row[8] == BillTypeAtomic.CHANNEL_BOOKING_FOR_PAYMENT_ONLINE_COMPLETED_PAYMENT
                    || row[9] == BillTypeAtomic.CHANNEL_BOOKING_FOR_PAYMENT_ONLINE_COMPLETED_PAYMENT
                    || row[10] == BillTypeAtomic.CHANNEL_BOOKING_FOR_PAYMENT_ONLINE_COMPLETED_PAYMENT;

            bookedPatientCount++;
            serialnumbersBySelectedSessionInstance.add(serialNo);
            if (reservedBooking) {
                reservedBookingCount++;
            }
            if (completed) {
                completedPatientCount++;
            }
            if (com.divudi.bean.channel.ChannelBookingCountRules.isPaid(hasPaidBillSession, billTypeAtomic, onlineOrigin, rescheduledAway)) {
                paidPatientCount++;
            }
            if (cancelled) {
                cancelPatientCount++;
            }
            if (refunded) {
                refundedPatientCount++;
            }
            if (com.divudi.bean.channel.ChannelBookingCountRules.isOnCall(hasPaidBillSession, cancelled, billTypeAtomic, onlineOrigin)) {
                onCallPatientCount++;
            }
        }

        // Set calculated counts to selectedSessionInstance
        session.setBookedPatientCount(bookedPatientCount);

        session.setPaidPatientCount(paidPatientCount);

        session.setCompletedPatientCount(completedPatientCount);

        session.setCancelPatientCount(cancelPatientCount);

        session.setRefundedPatientCount(refundedPatientCount);

        session.setOnCallPatientCount(onCallPatientCount);

        session.setReservedBookingCount(reservedBookingCount);

        session.setNextAvailableAppointmentNumber(generateNextAvailableAppointmentNumberBySessionInstance(session, serialnumbersBySelectedSessionInstance));

        // Assuming remainingPatientCount is calculated as booked - completed
        session.setRemainingPatientCount(bookedPatientCount
                - completedPatientCount);
        sessionInstanceFacade.edit(session);
    }

    public long generateNextAvailableAppointmentNumberBySessionInstance(SessionInstance ssi, List<Integer> serialNumberArray) {
        long nextAvailable = 0;

        if (ssi == null || serialNumberArray == null) {
            return nextAvailable;
        }

        List<Integer> reservedNumbersBySessionInstance = CommonFunctions.convertStringToIntegerList(ssi.getReserveNumbers());

        if (reservedNumbersBySessionInstance != null && !reservedNumbersBySessionInstance.isEmpty()) {
            serialNumberArray.removeAll(reservedNumbersBySessionInstance);
        }

        int maxNumber = 0;
        if (!serialNumberArray.isEmpty()) {
            maxNumber = serialNumberArray.stream().max(Integer::compareTo).orElse(0);
        }

        nextAvailable = maxNumber + 1;

        while (reservedNumbersBySessionInstance.contains((int) nextAvailable)) {
            nextAvailable++;
        }

        return nextAvailable;
    }

    private BillSession createBillSession(Bill bill, BillItem billItem, boolean forReservedNumbers, SessionInstance session) {
        BillSession bs = new BillSession();
        bs.setAbsent(false);
        bs.setBill(bill);
        bs.setReservedBooking(forReservedNumbers);
        bs.setBillItem(billItem);
        bs.setCreatedAt(new Date());
        bs.setDepartment(session.getOriginatingSession().getDepartment());
        bs.setInstitution(session.getOriginatingSession().getInstitution());
        bs.setItem(session.getOriginatingSession());
        bs.setServiceSession(session.getOriginatingSession());
        bs.setSessionInstance(session);
        bs.setSessionDate(session.getSessionDate());
        bs.setSessionTime(session.getSessionTime());
        bs.setStaff(session.getStaff());

        List<Integer> reservedNumbers = CommonFunctions.convertStringToIntegerList(session.getReserveNumbers());
        if (reservedNumbers == null) {
            reservedNumbers = Collections.emptyList();
        }
        Integer count = null;

        List<Integer> availableReleasedApoinmentNumbers = getReleasedAppoinmentNumbersForApiBookings(session, reservedNumbers);
        Random rand = new Random();
        if (availableReleasedApoinmentNumbers != null && !availableReleasedApoinmentNumbers.isEmpty()) {
            count = availableReleasedApoinmentNumbers.get(rand.nextInt(availableReleasedApoinmentNumbers.size()));
        }

        if (count == null) {
            count = serviceSessionBean.getNextNonReservedSerialNumber(session, reservedNumbers);
        }

        if (count != null) {
            bs.setSerialNo(count);
        } else {
            bs.setSerialNo(1);
        }
        getBillSessionFacade().create(bs);

        return bs;
    }

    public List<ItemFee> findItemFees(Item i) {
        String sql;
        Map m = new HashMap();
        sql = "Select f from ItemFee f "
                + " where f.retired=false "
                + " and f.item=:i "
                + " order by f.id";
        m.put("i", i);
        return itemFeeFacade.findByJpql(sql, m);
    }

    public OnlineBooking editOnlineBooking(OnlineBooking bookingForEdit, String phoneNo, String title, String patientName, String nic, String email, String address) {
        bookingForEdit.setPhoneNo(phoneNo);
        bookingForEdit.setPatientName(patientName);
        bookingForEdit.setTitle(title);
        bookingForEdit.setNic(nic);
        bookingForEdit.setEmail(email);
        bookingForEdit.setAddress(address);

        getOnlineBookingFacade().edit(bookingForEdit);

        return bookingForEdit;
    }

    public Bill findBillFromOnlineBooking(OnlineBooking booking) {
        String sql = "select bill from Bill bill"
                + " where bill.onlineBooking = :ob"
                + " and bill.retired = false";

        Map params = new HashMap();
        params.put("ob", booking);

        return getBillFacade().findFirstByJpql(sql, params);

    }

    /**
     * Loads the first non-retired bill of each booking in one query. The key
     * is the booking id.
     */
    public Map<Long, Bill> findBillsByOnlineBookingIds(List<Long> bookingIds) {
        Map<Long, Bill> billMap = new HashMap<>();
        if (bookingIds == null || bookingIds.isEmpty()) {
            return billMap;
        }
        String sql = "select b from Bill b"
                + " where b.onlineBooking.id in :obIds"
                + " and b.retired = false"
                + " order by b.id";
        // Large id lists make MySQL skip the index, so query in groups.
        // A booking id is in one group only, so the first bill per booking is unchanged.
        final int chunkSize = 500;
        for (int from = 0; from < bookingIds.size(); from += chunkSize) {
            List<Long> chunk = bookingIds.subList(from, Math.min(from + chunkSize, bookingIds.size()));
            Map params = new HashMap();
            params.put("obIds", chunk);
            // This overload throws on a query error; the caller reports it.
            List<Bill> bills = getBillFacade().findByJpql(sql, params, TemporalType.TIMESTAMP);
            if (bills != null) {
                for (Bill b : bills) {
                    billMap.putIfAbsent(b.getOnlineBooking().getId(), b);
                }
            }
        }
        return billMap;
    }

    public OnlineBooking findOnlineBookingFromRefNo(String refNo, boolean retiredStatus, Institution agency) {

        String sql = "Select ob from OnlineBooking ob "
                + " where ob.referenceNo  = :refNo "
                + " and ob.retired = :retired "
                + " and ob.agency = :agency "
                + " and ob.bill is not null";

        Map params = new HashMap();
        params.put("refNo", refNo);
        params.put("agency", agency);
        params.put("retired", retiredStatus);

        return getOnlineBookingFacade().findFirstByJpql(sql, params);

    }

    public List<Bill> findBillFromRefNo(String refNo, Institution creditCompany, BillClassType b) {
        Map params = new HashMap();
        String jpql = "Select b from Bill b "
                + " where b.agentRefNo = :ref"
                + " and b.retired = false";

        if (creditCompany != null) {
            jpql += " and b.creditCompany = :cc";
            params.put("cc", creditCompany);
        }

        if (b != null) {
            jpql += " and b.billClassType = :bb";
            params.put("bb", b);
        }

        params.put("ref", refNo);

        return billFacade.findByJpql(jpql, params);

    }

    public List<Payment> fetchCardPaymentsFromChannelIncome(Date fromDate, Date toDate, Institution institution, String reportStatus) {
        String jpql = "Select p from Payment p where "
                + " p.bill.billType in :bt and p.bill.billTypeAtomic in :bta "
                + " and p.paymentMethod = :type"
                + " and p.bill.retired = false "
                + " and p.bill.createdAt between :fromDate and :toDate ";

        Map params = new HashMap();
        List<BillType> bts = new ArrayList<>();
        bts.add(BillType.ChannelCash);
        bts.add(BillType.ChannelPaid);
        params.put("bt", bts);

        List<BillTypeAtomic> bta = new ArrayList<>();
        bta.add(BillTypeAtomic.CHANNEL_BOOKING_WITH_PAYMENT);
        bta.add(BillTypeAtomic.CHANNEL_PAYMENT_FOR_BOOKING_BILL);

        if (reportStatus != null && reportStatus.equalsIgnoreCase("Details")) {
            bta.add(BillTypeAtomic.CHANNEL_CANCELLATION_WITH_PAYMENT);
            bta.add(BillTypeAtomic.CHANNEL_REFUND_WITH_PAYMENT);
        }

        params.put("bta", bta);
        params.put("type", PaymentMethod.Card);
        params.put("fromDate", fromDate);
        params.put("toDate", toDate);

        if (institution != null) {
            jpql += "and p.bill.institution = :ins";
            params.put("ins", institution);
        }

        jpql += " order by p.bill.createdAt desc";

        List<Payment> list = paymentFacade.findByJpql(jpql, params, TemporalType.TIMESTAMP);

        return list;

    }

    // Channel Income Card Payments Report: Using ChannelIncomeDetailDto
    public ChannelReportController.WrapperDtoForChannelFutureIncome fetchCardPaymentDetailsForChannelIncome(Date fromDate, Date toDate, Institution institution, String reportStatus) {
        String jpql = "Select new com.divudi.bean.channel.ChannelReportController.ChannelIncomeDetailDto( "
                + " p.bill.id, "
                + " p.bill.createdAt, "
                + " p.bill.deptId, "
                + " p.bill.billTypeAtomic, "
                + " p.bill.billType, "
                + " COALESCE(pe.name, ''), "
                + " COALESCE(cr.name, ''), "
                + " p.bill.cancelled, "
                + " COALESCE(cb.deptId, ''), "
                + " p.bill.refunded,  "
                + " COALESCE(rb.deptId, ''), "
                + " COALESCE(p.bill.hospitalFee, 0), "
                + " COALESCE(p.bill.staffFee, 0), "
                + " COALESCE(p.bill.total, 0),"
                + " p.paidValue, "
                + " p.creditCardRefNo, "
                + " COALESCE(ba.name, '')) "
                + " from Payment p "
                + " left join p.bill.patient pa "
                + " left join pa.person pe "
                + " left join p.bill.creater cr "
                + " left join p.bill.cancelledBill cb "
                + " left join p.bill.refundedBill rb "
                + " left join p.bank ba "
                + " where p.bill.billType in :bt and p.bill.billTypeAtomic in :bta "
                + " and p.paymentMethod = :type"
                + " and p.retired = false "
                + " and p.bill.retired = false "
                + " and p.bill.createdAt between :fromDate and :toDate ";

        Map params = new HashMap();
        List<BillType> bts = new ArrayList<>();
        bts.add(BillType.ChannelCash);
        bts.add(BillType.ChannelPaid);
        params.put("bt", bts);

        List<BillTypeAtomic> bta = new ArrayList<>();
        bta.add(BillTypeAtomic.CHANNEL_BOOKING_WITH_PAYMENT);
        bta.add(BillTypeAtomic.CHANNEL_PAYMENT_FOR_BOOKING_BILL);

        if (reportStatus != null && reportStatus.equalsIgnoreCase("Details")) {
            bta.add(BillTypeAtomic.CHANNEL_CANCELLATION_WITH_PAYMENT);
            bta.add(BillTypeAtomic.CHANNEL_REFUND_WITH_PAYMENT);
        }

        params.put("bta", bta);
        params.put("type", PaymentMethod.Card);
        params.put("fromDate", fromDate);
        params.put("toDate", toDate);

        if (institution != null) {
            jpql += "and p.bill.institution = :ins";
            params.put("ins", institution);
        }

        jpql += " order by p.bill.createdAt desc";

        List<ChannelReportController.ChannelIncomeDetailDto> dtoList = (List<ChannelReportController.ChannelIncomeDetailDto>) billSessionFacade.findLightsByJpql(jpql, params, TemporalType.TIMESTAMP);

        if (dtoList == null || dtoList.isEmpty()) {
            return null;
        }

        ChannelReportController.WrapperDtoForChannelFutureIncome wrapperDto = new ChannelReportController.WrapperDtoForChannelFutureIncome();
        wrapperDto.setIncomeDtos(dtoList);
        wrapperDto.setProcessDate(new Date());

        for (ChannelReportController.ChannelIncomeDetailDto dto : dtoList) {
            wrapperDto.setAllHosFeeTotal(wrapperDto.getAllHosFeeTotal() + dto.getHosFee());
            wrapperDto.setAllDoctorFeeTotal(wrapperDto.getAllDoctorFeeTotal() + dto.getDoctorFee());
            wrapperDto.setAllTotalAmount(wrapperDto.getAllTotalAmount() + dto.getTotalAppoinmentFee());
            wrapperDto.setAllCardTotal(wrapperDto.getAllCardTotal() + dto.getCardFee());
        }

        return wrapperDto;

    }

    public ChannelReportController.WrapperDtoForChannelFutureIncome fetchChannelIncomeByUser(Date fromDate, Date toDate, Institution institution, WebUser user, List<Category> categoryList, String reportStatus, String paidStatus, List<PaymentMethod> paymentMethods) {

        String sql = "select new com.divudi.bean.channel.ChannelReportController.ChannelIncomeDetailDto(bs.id, "
                + "bill.id, "
                + "bill.billTypeAtomic, "
                + "session.sessionDate, "
                + "bill.createdAt, "
                + "creater.name, "
                + "COALESCE(person.name, ob.patientName, cob.patientName), "
                + "COALESCE(person.phone, ob.phoneNo, cob.phoneNo), "
                + "bill.paymentMethod, "
                + "COALESCE(bill.staffFee, 0), "
                + "COALESCE(bill.hospitalFee, 0), "
                + "COALESCE(bill.netTotal, 0), "
                + "bill.comments, "
                + "bill.cancelled, "
                + "bill.refunded, "
                + "cb.id ) "
                + "from BillSession bs "
                + "join bs.bill bill "
                + "join bs.sessionInstance session "
                + "left join bill.creater creater "
                + "left join bill.patient patient "
                + "left join patient.person person "
                + "left join bill.referenceBill rb "
                + "left join rb.onlineBooking ob "
                + "left join bill.billedBill bb "
                + "left join bb.referenceBill brb "
                + "left join brb.onlineBooking cob "
                + "left join bill.cancelledBill cb "
                + "where bs.createdAt between :fromDate and :todate "
                + "and bill.billTypeAtomic in :bta ";

        List<BillTypeAtomic> btaList = new ArrayList<>();

        btaList.add(BillTypeAtomic.CHANNEL_BOOKING_WITH_PAYMENT);
        btaList.add(BillTypeAtomic.CHANNEL_PAYMENT_FOR_BOOKING_BILL);
        btaList.add(BillTypeAtomic.CHANNEL_CANCELLATION_WITH_PAYMENT);
        btaList.add(BillTypeAtomic.CHANNEL_REFUND_WITH_PAYMENT);
        // Online agent bookings have no creater, so they appear only when no user is selected.
        // Their patient is on the online booking of the referenced pending bill;
        // a cancellation reaches it through the cancelled (billed) bill.
        btaList.add(BillTypeAtomic.CHANNEL_BOOKING_FOR_PAYMENT_ONLINE_COMPLETED_PAYMENT);
        btaList.add(BillTypeAtomic.CHANNEL_CANCELLATION_WITH_PAYMENT_ONLINE_BOOKING);

        Map<String, Object> params = new HashMap<>();
        params.put("fromDate", fromDate);
        params.put("todate", toDate);
        params.put("bta", btaList);

        if (user != null) {
            sql += "and bill.creater = :user ";
            params.put("user", user);
        }

        if (institution != null) {
            sql += "and bill.institution = :ins ";
            params.put("ins", institution);
        }

        if (categoryList != null && !categoryList.isEmpty()) {
            sql += "and session.originatingSession.category in :category ";
            params.put("category", categoryList);
        }

        boolean filterActive = paymentMethods != null && !paymentMethods.isEmpty();
        if (filterActive) {
            sql += "and (bill.paymentMethod in :pm or exists (select p.id from Payment p where p.bill = bill and p.retired = false and p.paymentMethod in :pm)) ";
            params.put("pm", paymentMethods);
        }

        sql += "order by bill.createdAt desc";

        List<ChannelReportController.ChannelIncomeDetailDto> dtoList = (List<ChannelReportController.ChannelIncomeDetailDto>) billSessionFacade.findLightsByJpql(sql, params, TemporalType.TIMESTAMP);

        ChannelReportController.WrapperDtoForChannelFutureIncome wrapperDto = new ChannelReportController.WrapperDtoForChannelFutureIncome();
        wrapperDto.setProcessDate(new Date());

        if (dtoList == null || dtoList.isEmpty()) {
            wrapperDto.setIncomeDtos(new ArrayList<>());
            wrapperDto.setSummeryDtos(new ArrayList<>());
            return wrapperDto;
        }

        wrapperDto.setIncomeDtos(dtoList);

        // One batched query for the payments of all bills (no per-row lookups)
        Set<Long> billIds = new LinkedHashSet<>();
        for (ChannelReportController.ChannelIncomeDetailDto dto : dtoList) {
            billIds.add(dto.getBillId());
        }
        Map<Long, List<Object[]>> paymentsByBill = fetchChannelCollectionPaymentRows(billIds);

        List<PaymentMethod> activeFilter = filterActive ? paymentMethods : new ArrayList<PaymentMethod>();
        for (ChannelReportController.ChannelIncomeDetailDto dto : dtoList) {
            if (dto.getBilledBy() == null) {
                dto.setBilledBy("Online");
            }
            enrichChannelCollectionRow(dto, paymentsByBill.get(dto.getBillId()), activeFilter);
        }

        buildChannelCollectionSections(wrapperDto, dtoList, activeFilter);

        List<ChannelReportController.ChannelIncomeSummeryDto> summeryDtoList = buildChannelCollectionSummaryByDate(dtoList, activeFilter);
        wrapperDto.setSummeryDtos(summeryDtoList);

        for (ChannelReportController.ChannelIncomeSummeryDto summery : summeryDtoList) {
            wrapperDto.setAllCancelTotal(wrapperDto.getAllCancelTotal() + summery.getCancelTotal());
            wrapperDto.setAllRefundTotal(wrapperDto.getAllRefundTotal() + summery.getRefundTotal());
            wrapperDto.setAllCancelAppoinments(wrapperDto.getAllCancelAppoinments() + summery.getTotalCancelAppoinments());
            wrapperDto.setAllRefundAppoinments(wrapperDto.getAllRefundAppoinments() + summery.getTotalRefundAppoinments());
            wrapperDto.setTotalValidAppoinments(wrapperDto.getTotalValidAppoinments() + summery.getTotalActiveAppoinments());
        }

        // fee totals are the full sums over all rows
        double hosTotal = 0;
        double docTotal = 0;
        double amountTotal = 0;
        for (ChannelReportController.ChannelIncomeDetailDto dto : dtoList) {
            hosTotal += dto.getHosFee();
            docTotal += dto.getDoctorFee();
            amountTotal += dto.getTotalAppoinmentFee();
        }
        wrapperDto.setAllHosFeeTotal(hosTotal);
        wrapperDto.setAllDoctorFeeTotal(docTotal);
        wrapperDto.setAllTotalAmount(amountTotal);

        for (ChannelReportController.PaymentMethodCollectionDto c : wrapperDto.getCollections()) {
            if (c.getPaymentMethod() == PaymentMethod.Cash) {
                wrapperDto.setAllCashTotal(c.getAmount());
            } else if (c.getPaymentMethod() == PaymentMethod.Card) {
                wrapperDto.setAllCardTotal(c.getAmount());
            } else if (c.getPaymentMethod() == PaymentMethod.Credit) {
                wrapperDto.setAllCreditTotal(c.getAmount());
            }
        }

        return wrapperDto;
    }

    public List<Bill> fetchAgentDirectFundBills(SearchKeyword searchKeyword, Date fromDate, Date toDate, Institution institution) {

        String sql = "select bill from Bill bill where "
                + " bill.billType in :bt "
                + " and bill.retired = false"
                + " and bill.billTypeAtomic in :bta "
                + " and bill.createdAt BETWEEN :fd AND :td";

        Map params = new HashMap();
        params.put("fd", fromDate);
        params.put("td", toDate);
        List<BillType> btList = new ArrayList<>();
        btList.add(BillType.ChannelOnlineBookingAgentPaidToHospital);
        btList.add(BillType.ChannelOnlineBookingAgentPaidToHospitalBillCancellation);
        params.put("bt", btList);

        List<BillTypeAtomic> btaList = new ArrayList<>();
        btaList.add(BillTypeAtomic.CHANNEL_AGENT_PAID_TO_HOSPITAL_DIRECT_FUND_FOR_ONLINE_BOOKINGS_BILL);
        btaList.add(BillTypeAtomic.CHANNEL_AGENT_PAID_TO_HOSPITAL_DIRECT_FUND_FOR_ONLINE_BOOKINGS_BILL_CANCELLATION);
        params.put("bta", btaList);

        if (institution != null) {
            sql += " and bill.toInstitution = :ins ";
            params.put("ins", institution);
        }

        if (searchKeyword != null) {

            if (searchKeyword.getBillNo() != null && !searchKeyword.getBillNo().trim().equals("")) {
                sql += " and  ((bill.insId) like :billNo )";
                params.put("billNo", "%" + searchKeyword.getBillNo().trim().toUpperCase() + "%");
            }

            if (searchKeyword.getNetTotal() != null && !searchKeyword.getNetTotal().trim().equals("")) {
                sql += JsfUtil.exactAmountFilter("bill.netTotal", "netTotal", searchKeyword.getNetTotal(), "Net Total", params);
            }

            if (searchKeyword.getFromInstitution() != null && !searchKeyword.getFromInstitution().trim().equals("")) {
                sql += " and  ((bill.fromInstitution.name) like :frmIns )";
                params.put("frmIns", "%" + searchKeyword.getFromInstitution().trim().toUpperCase() + "%");
            }

            if (searchKeyword.getNumber() != null && !searchKeyword.getNumber().trim().equals("")) {
                sql += " and  ((bill.fromInstitution.institutionCode) like :num )";
                params.put("num", "%" + searchKeyword.getNumber().trim().toUpperCase() + "%");
            }

        }

        sql += " order by bill.createdAt desc";

        List<Bill> list = billFacade.findByJpql(sql, params, TemporalType.TIMESTAMP);

        return list;
    }

    public ReportTemplateRowBundle generateChannelIncomeSummeryForSessions(Date fromDate, Date toDate, Institution institution, Department department, Staff staff, String status, String reportStatus) {
        Map<String, Object> parameters = new HashMap<>();
        String jpql = "SELECT new com.divudi.core.data.ReportTemplateRow("
                + "bill, "
                + "SUM(CASE WHEN p.paymentMethod = com.divudi.core.data.PaymentMethod.Cash THEN p.paidValue ELSE 0 END), "
                + "SUM(CASE WHEN p.paymentMethod = com.divudi.core.data.PaymentMethod.Card THEN p.paidValue ELSE 0 END), "
                + "SUM(CASE WHEN p.paymentMethod = com.divudi.core.data.PaymentMethod.MultiplePaymentMethods THEN p.paidValue ELSE 0 END), "
                + "SUM(CASE WHEN p.paymentMethod = com.divudi.core.data.PaymentMethod.Staff THEN p.paidValue ELSE 0 END), "
                + "SUM(CASE WHEN p.paymentMethod = com.divudi.core.data.PaymentMethod.Credit THEN p.paidValue ELSE 0 END), "
                + "SUM(CASE WHEN p.paymentMethod = com.divudi.core.data.PaymentMethod.Staff_Welfare THEN p.paidValue ELSE 0 END), "
                + "SUM(CASE WHEN p.paymentMethod = com.divudi.core.data.PaymentMethod.Voucher THEN p.paidValue ELSE 0 END), "
                + "SUM(CASE WHEN p.paymentMethod = com.divudi.core.data.PaymentMethod.IOU THEN p.paidValue ELSE 0 END), "
                + "SUM(CASE WHEN p.paymentMethod = com.divudi.core.data.PaymentMethod.Agent THEN p.paidValue ELSE 0 END), "
                + "SUM(CASE WHEN p.paymentMethod = com.divudi.core.data.PaymentMethod.Cheque THEN p.paidValue ELSE 0 END), "
                + "SUM(CASE WHEN p.paymentMethod = com.divudi.core.data.PaymentMethod.Slip THEN p.paidValue ELSE 0 END), "
                + "SUM(CASE WHEN p.paymentMethod = com.divudi.core.data.PaymentMethod.ewallet THEN p.paidValue ELSE 0 END), "
                + "SUM(CASE WHEN p.paymentMethod = com.divudi.core.data.PaymentMethod.PatientDeposit THEN p.paidValue ELSE 0 END), "
                + "SUM(CASE WHEN p.paymentMethod = com.divudi.core.data.PaymentMethod.PatientPoints THEN p.paidValue ELSE 0 END), "
                + "SUM(CASE WHEN p.paymentMethod = com.divudi.core.data.PaymentMethod.OnlineSettlement THEN p.paidValue ELSE 0 END)) "
                + "FROM Payment p "
                + "JOIN p.bill bill "
                + "WHERE p.retired <> :bfr AND bill.retired <> :br ";

        List<BillTypeAtomic> bts = new ArrayList<>();

        if (status != null && status.equalsIgnoreCase("Scanning")) {
            jpql += "and bill.singleBillSession.sessionInstance.originatingSession.category.name = :catogery ";
            parameters.put("catogery", "Scanning");

            bts = BillTypeAtomic.findByServiceType(ServiceType.CHANNELLING);
            bts.remove(BillTypeAtomic.CHANNEL_BOOKING_WITH_PAYMENT_PENDING_ONLINE);

        } else if (status != null && status.equalsIgnoreCase("Agent")) {
            jpql += " and bill.billType = :type ";
            parameters.put("type", BillType.ChannelAgent);

            bts.add(BillTypeAtomic.CHANNEL_BOOKING_WITH_PAYMENT);
            bts.add(BillTypeAtomic.CHANNEL_REFUND_WITH_PAYMENT);
            bts.add(BillTypeAtomic.CHANNEL_CANCELLATION_WITH_PAYMENT);
        }

        parameters.put("bfr", true);
        parameters.put("br", true);

        //List<BillTypeAtomic> bts = BillTypeAtomic.findByServiceType(ServiceType.CHANNELLING);
        jpql += "AND bill.billTypeAtomic IN :bts ";
        parameters.put("bts", bts);

        if (institution != null) {
            jpql += "AND bill.department.institution = :ins ";
            parameters.put("ins", institution);
        }
        if (department != null) {
            jpql += "AND bill.department = :dep ";
            parameters.put("dep", department);
        }
        if (staff != null) {
            jpql += "AND bill.staff = :stf ";
            parameters.put("stf", staff);
        }

        jpql += "AND p.createdAt BETWEEN :fd AND :td ";
        parameters.put("fd", fromDate);
        parameters.put("td", toDate);

        // Ensure proper grouping
        jpql += "GROUP BY bill";

        List<ReportTemplateRow> rs = (List<ReportTemplateRow>) paymentFacade.findLightsByJpql(jpql, parameters, TemporalType.TIMESTAMP);

        ReportTemplateRowBundle bundle = new ReportTemplateRowBundle();
        bundle = new ReportTemplateRowBundle();
        bundle.setReportTemplateRows(rs);
        bundle.createRowValuesFromBill();
        bundle.calculateTotals();

        for (ReportTemplateRow row : bundle.getReportTemplateRows()) {
            if (bundle.getLong1() != null) { //long1 for billTotals
                bundle.setLong1(bundle.getLong1() + (long) row.getBill().getTotal());
            } else {
                bundle.setLong1((long) row.getBill().getTotal());
            }

            if (bundle.getLong2() != null) { //long2 for hospitalfee totals
                bundle.setLong2(bundle.getLong2() + (long) row.getBill().getHospitalFee());
            } else {
                bundle.setLong2((long) row.getBill().getHospitalFee());
            }

            if (bundle.getLong3() != null) { //long3 for stafffee totals
                bundle.setLong3(bundle.getLong3() + (long) row.getBill().getStaffFee());
            } else {
                bundle.setLong3((long) row.getBill().getStaffFee());
            }
        }

        if (reportStatus != null && reportStatus.equalsIgnoreCase("Summery")) {
            List<ReportTemplateRow> newList = removeCancelAndREfundBillsFromDTO(bundle.getReportTemplateRows());
            bundle.setReportTemplateRows(newList);
            return bundle;
        } else {
            return bundle;
        }

    }

    public OnlineBookingAgentController.ChannelAnalyticDto generateChannelAnaliticsData(Date fromDate, Date toDate, Institution institution, Institution agency, OnlineBookingAgentController.ChannelAnalyticDto dto) {
        StringBuilder sql = new StringBuilder("select ob from OnlineBooking ob where "
                + " ob.onlineBookingStatus in :status "
                + " and ob.retired = :ret"
                + " and ob.agency = :agent"
                + " and ob.createdAt between :fromDate and :toDate ");

        Map<String, Object> params = new HashMap();
        List<OnlineBookingStatus> status = Arrays.stream(OnlineBookingStatus.values())
                .filter(stat -> stat != OnlineBookingStatus.PENDING)
                .collect(Collectors.toList());

        params.put("status", status);
        params.put("ret", false);
        params.put("agent", agency);
        params.put("fromDate", fromDate);
        params.put("toDate", toDate);

        if (institution != null) {
            sql.append(" and ob.hospital = :hos");
            params.put("hos", institution);
        }

        sql.append(" order by ob.createdAt desc");

        List<OnlineBooking> bookingList = onlineBookingFacade.findByJpql(sql.toString(), params, TemporalType.TIMESTAMP);

        if (bookingList == null || bookingList.isEmpty()) {
            return null;
        }

        double totalBookings;

        totalBookings = bookingList.size();

        double hospitalCancelBookings = 0;
        double agentCancelBookings = 0;
        double absentPatientBookings = 0;
        double activeBookings = 0;
        double completedBookings = 0;
        double totalEarningForOnlineBooking = 0;
        double totalAgencyDeposits = 0;
        double bookingsCancelByagentThroughHospital = 0;
        double remainAmountNeedForHospitalCancelAndRepaidBills = 0;
        double activeBookingEarning = 0;
        double absentBookingPaymentTotal = 0;

        for (OnlineBooking ob : bookingList) {
            if (ob.getOnlineBookingStatus() == OnlineBookingStatus.COMPLETED) {
                totalEarningForOnlineBooking += ob.getAppoinmentTotalAmount();
                completedBookings++;
            } else if (ob.getOnlineBookingStatus() == OnlineBookingStatus.ACTIVE) {
                activeBookingEarning += ob.getAppoinmentTotalAmount();
                activeBookings++;
            } else if (ob.getOnlineBookingStatus() == OnlineBookingStatus.DOCTOR_CANCELED) {
                if (ob.getBill().isCancelled()) {
                    if (ob.getBill().getCancelledBill().getPaymentMethod() == PaymentMethod.OnlineBookingAgent) {
                        bookingsCancelByagentThroughHospital++;
                    } else {
                        hospitalCancelBookings++;
                        remainAmountNeedForHospitalCancelAndRepaidBills += ob.getAppoinmentTotalAmount();
                    }
                }

            } else if (ob.getOnlineBookingStatus() == OnlineBookingStatus.PATIENT_CANCELED) {
                agentCancelBookings++;
            } else if (ob.getOnlineBookingStatus() == OnlineBookingStatus.ABSENT) {
                absentPatientBookings++;
                absentBookingPaymentTotal += ob.getAppoinmentTotalAmount();
            }
        }

        SearchKeyword searchKeyword = new SearchKeyword();
        searchKeyword.setFromInstitution(agency.getName());

        List<Bill> billList = fetchAgentDirectFundBills(searchKeyword, fromDate, toDate, institution);

        for (Bill b : billList) {
            if (b.getBillType() == BillType.ChannelOnlineBookingAgentPaidToHospital) {
                totalAgencyDeposits += b.getNetTotal();
            } else if (b.getBillType() == BillType.ChannelOnlineBookingAgentPaidToHospitalBillCancellation) {
                totalAgencyDeposits -= b.getNetTotal();
            }
        }

        dto.setActiveBookings(activeBookings);
        dto.setAgentCancelBookings(agentCancelBookings);
        dto.setCompletedBookings(completedBookings);
        dto.setHospitalCancelBookings(hospitalCancelBookings);
        dto.setTotalAgencyDeposits(totalAgencyDeposits);
        dto.setTotalBookings(totalBookings);
        dto.setTotalEarningForOnlineBooking(totalEarningForOnlineBooking);
        dto.setAbsentPatientBookings(absentPatientBookings);
        dto.setBookingsCancelByagentThroughHospital(bookingsCancelByagentThroughHospital);
        dto.setRemainAmountNeedForHospitalCancelAndRepaidBills(remainAmountNeedForHospitalCancelAndRepaidBills);
        dto.setAbsentBookingPaymentTotal(absentBookingPaymentTotal);
        dto.setActiveBookingEarning(activeBookingEarning);

        String sql2 = "select bill from Bill bill where"
                + " bill.billType = :type "
                + " and bill.retired = :retire"
                + " order by bill.createdAt desc ";

        Map<String, Object> parameters = new HashMap<>();
        parameters.put("type", BillType.ChannelOnlineBookingAgentPaidToHospital);
        parameters.put("retire", false);

        Bill bill = billFacade.findFirstByJpql(sql2, parameters, TemporalType.DATE);

        if (bill != null) {

            dto.setLastPaidToHospitalDate(bill.getCreatedAt());
        }

        return dto;

    }

    public List<ReportTemplateRow> removeCancelAndREfundBillsFromDTO(List<ReportTemplateRow> dto) {
        List<ReportTemplateRow> newList = new ArrayList<>();

        if (dto != null && !dto.isEmpty()) {
            for (ReportTemplateRow row : dto) {
                if ((row.getBill() instanceof CancelledBill) || (row.getBill() instanceof RefundBill)) {
                    continue;
                } else {
                    newList.add(row);
                }
            }
        }

        return newList;
    }

    public List<BillSession> fetchScanningSessionBillSessions(Date fromDate, Date toDate, Institution institution) {

        StringBuilder sql = new StringBuilder("Select bs from BillSession bs where "
                + " bs.bill.billType <> :type "
                + " and bs.sessionInstance.originatingSession.category.name = :category "
                + " and bs.bill.retired = :state "
                + " and bs.createdAt between :fromDate and :toDate");

        Map params = new HashMap();
        params.put("type", BillType.ChannelOnCall);
        params.put("category", "Scanning");
        params.put("state", false);
        params.put("fromDate", fromDate);
        params.put("toDate", toDate);

        if (institution != null) {
            sql.append(" and bs.institution = :ins");
            params.put("ins", institution);
        }

        sql.append(" order by bs.createdAt desc");

        List<BillSession> list = billSessionFacade.findByJpql(sql.toString(), params, TemporalType.TIMESTAMP);
        return list;
    }

    public List<SessionInstance> findSessionInstanceFromId(String id) {
        String jpql = "Select ss from SessionInstance ss "
                + " Where ss.completed = false "
                + " and ss.id = :id";

        Long idLong = Long.parseLong(id);
        Map parms = new HashMap();
        parms.put("id", idLong);

        return sessionInstanceFacade.findByJpql(jpql, parms);

    }

    private BillSession cancelBillSession(BillSession selectedBillSession, CancelledBill can, BillItem canBillItem) {
        BillSession bs = new BillSession();
        bs.copy(selectedBillSession);
        bs.setBill(can);
        bs.setBillItem(canBillItem);
        bs.setCreatedAt(new Date());
        //  bs.setCreater(getSessionController().getLoggedUser());
        getBillSessionFacade().create(bs);
        can.setSingleBillSession(bs);
        getBillFacade().edit(can);

        return bs;
    }

    public List<OnlineBooking> fetchOnlineBookingWithingDateRange(Date fromDate, Date toDate, Institution agency) {
        Map params = new HashMap();

        List<OnlineBookingStatus> requiredStatus = Arrays.asList(
                OnlineBookingStatus.COMPLETED,
                OnlineBookingStatus.DOCTOR_CANCELED,
                OnlineBookingStatus.PATIENT_CANCELED,
                OnlineBookingStatus.ACTIVE
        );

        String sql = "Select ob from OnlineBooking ob "
                + " where ob.createdAt between :fromDate and :toDate"
                + " and ob.retired = :ret"
                + " and ob.onlineBookingStatus in :requiredStatus";

        params.put("fromDate", fromDate);
        params.put("toDate", toDate);
        params.put("ret", false);
        params.put("requiredStatus", requiredStatus);

        if (agency != null) {
            sql += " and ob.agency = :agency";
            params.put("agency", agency);
        }

        return getOnlineBookingFacade().findByJpql(sql, params, TemporalType.TIMESTAMP);

    }

    public List<Bill> viewBookingHistorybyDate(String fromDate, String toDate, Institution cc, BillClassType b) {
        try {
            SimpleDateFormat formatter = new SimpleDateFormat("dd-MM-yyyy");
            Date startDate = formatter.parse(fromDate);
            Date endDate = formatter.parse(toDate);

            Map params = new HashMap();

            BillTypeAtomic billType = BillTypeAtomic.CHANNEL_BOOKING_FOR_PAYMENT_ONLINE_COMPLETED_PAYMENT;
            String jpql = "Select b from Bill b "
                    + " where b.billDate between :fd And :td "
                    + " and b.creditCompany = :cc "
                    + " and b.billTypeAtomic = :bt";

            if (b != null) {
                jpql += " and b.billClassType = :bc";
                params.put("bc", b);
            }

            params.put("fd", startDate);
            params.put("td", endDate);
            params.put("cc", cc);
            params.put("bt", billType);

            return billFacade.findByJpqlWithoutCache(jpql, params, TemporalType.TIMESTAMP);
        } catch (ParseException ex) {
            Logger.getLogger(ChannelService.class.getName()).log(Level.SEVERE, null, ex);
        }
        return null;
    }

    public void cancelOnlineBooking(OnlineBooking booking) {
        booking.setOnlineBookingStatus(OnlineBookingStatus.PATIENT_CANCELED);
        booking.setCanceled(true);
        booking.setCancelledBy("From API :" + booking.getAgency().getName());
        getOnlineBookingFacade().edit(booking);

    }

    @EJB
    private ServiceSessionFacade serviceSessionFacade;

    /**
     * Bulk-flips {@code acceptOnlineBookings} on every {@link SessionInstance}
     * and every {@link ServiceSession}.
     *
     * <p>
     * JPQL bulk updates rather than native SQL: {@code acceptOnlineBookings} is
     * a plain mapped field on both entities, so there is nothing here that
     * needs to bypass JPA. The previous native SQL hardcoded the table names as
     * {@code SessionInstance}/{@code Item} (mixed case), which only matches on
     * a case-insensitive MySQL - it fails with "Table doesn't exist" on a
     * case-sensitive deployment (Linux with the default
     * {@code lower_case_table_names=0}), where the real tables are
     * {@code SESSIONINSTANCE}/{@code ITEM}. JPQL has no such problem: EclipseLink
     * resolves the table name from its own metadata, the same as every other
     * query in the app. Closes #23406.
     * </p>
     */
    public void makeAllSessionsAvailableForOnlineBookings(boolean accept) throws Exception {
        Map<String, Object> params = new HashMap<>();
        params.put("accept", accept);

        getSessionInstanceFacade().updateByJpql(
                "UPDATE SessionInstance s SET s.acceptOnlineBookings = :accept", params);
        serviceSessionFacade.updateByJpql(
                "UPDATE ServiceSession s SET s.acceptOnlineBookings = :accept", params);
    }

    public SessionInstance findActiveChannelSession(Long id) {

        String sql = " select session from SessionInstance session"
                + " where session.id = :id "
                + " and session.cancelled = :cancel "
                + " and session.completed = :complete"
                + " and session.retired = :retire "
                + " and session.originatingSession.total <> :total";

        Map params = new HashMap();
        params.put("id", id);
        params.put("cancel", false);
        params.put("complete", false);
        params.put("retire", false);
        params.put("total", 0);

        if (!configOptionApplicationController.getBooleanValueByKey("Enable add online bookings(API) for past sessions that are still not completed", false)) {
            sql += " and session.sessionDate >= :date";
            params.put("date", new Date());
        }

        List<SessionInstance> sessions = getSessionInstanceFacade().findByJpqlWithoutCache(sql, params);

        if (sessions == null || sessions.isEmpty()) {
            return null;
        }

        return (SessionInstance) sessions.get(0);

    }

    /**
     * True when any fee of the booking was paid out (Channelling > Payment >
     * Pay Doctor). Reads the fees fresh from the database for the booking bill
     * and its paid and reference bills. A query error propagates, so a cancel
     * is never allowed on an unknown state.
     */
    public boolean isStaffFeePaid(Bill bookingBill) {
        Set<Long> billIds = collectBookingBillIds(bookingBill);
        if (billIds.isEmpty()) {
            return false;
        }
        return countPaidFees(billIds) > 0;
    }

    /**
     * Same check, for the booking as it stands now: after a staff reschedule it also
     * covers the bills of the current (rescheduled-to) bill session.
     */
    public boolean isStaffFeePaidForCurrentBooking(Bill bookingBill) {
        Set<Long> billIds = collectBookingBillIds(bookingBill);
        if (bookingBill != null) {
            BillSession current = BillSession.followReschedule(bookingBill.getSingleBillSession());
            if (current != null && current.getBill() != null && current.getBill() != bookingBill) {
                billIds.addAll(collectBookingBillIds(current.getBill()));
            }
        }
        if (billIds.isEmpty()) {
            return false;
        }
        return countPaidFees(billIds) > 0;
    }

    /**
     * Same check, for a cancel on the channel pages: the booking bill, its paid bill and
     * every bill of the reschedule chain. Reads only ids from the database; the page only
     * says which booking it is, and no bill is loaded or refreshed in the shared cache.
     */
    public boolean isDoctorPaidForCancel(BillSession selected) {
        if (selected == null || selected.getBill() == null || selected.getBill().getId() == null) {
            return false;
        }
        Set<Long> billIds = new LinkedHashSet<>();
        addSavedBillIds(billIds, selected.getBill().getId());

        Object[] session = savedSessionLinks(selected.getId());
        // forward to the session that holds the booking now, then back over the whole chain
        for (int guard = 0; session != null && session[2] != null && guard < 10; guard++) {
            session = savedSessionLinks((Long) session[2]);
        }
        for (int guard = 0; session != null && guard < 20; guard++) {
            addSavedBillIds(billIds, (Long) session[0]);
            if (session[1] != null) {
                billIds.add((Long) session[1]);
            }
            session = savedSessionLinks((Long) session[3]);
        }
        return countPaidFees(billIds) > 0;
    }

    /** Adds the bill, its paid bill and its reference bill, as saved now. */
    private void addSavedBillIds(Set<Long> ids, Long billId) {
        if (billId == null) {
            return;
        }
        ids.add(billId);
        for (Object[] row : savedIds("select pb.id, rb.id from Bill b left join b.paidBill pb"
                + " left join b.referenceBill rb where b.id = :id", billId)) {
            for (Object id : row) {
                if (id != null) {
                    ids.add((Long) id);
                }
            }
        }
    }

    /** Bill id, bill id of the paid session, session moved to, session moved from; null when not found. */
    private Object[] savedSessionLinks(Long sessionId) {
        if (sessionId == null) {
            return null;
        }
        List<Object[]> rows = savedIds("select b.id, pb.id, nextBs.id, prevBs.id from BillSession s"
                + " left join s.bill b left join s.paidBillSession ps left join ps.bill pb"
                + " left join s.rescheduledToBillSession nextBs left join s.rescheduledFromBillSession prevBs"
                + " where s.id = :id", sessionId);
        return rows.isEmpty() ? null : rows.get(0);
    }

    private List<Object[]> savedIds(String jpql, Long id) {
        Map<String, Object> params = new HashMap<>();
        params.put("id", id);
        List<Object[]> rows = new ArrayList<>();
        for (Object row : getBillFacade().findLightsByJpqlStrict(jpql, params)) {
            rows.add((Object[]) row);
        }
        return rows;
    }

    static Set<Long> collectBookingBillIds(Bill bookingBill) {
        Set<Long> ids = new LinkedHashSet<>();
        if (bookingBill == null) {
            return ids;
        }
        addBillId(ids, bookingBill);
        addBillId(ids, bookingBill.getPaidBill());
        addBillId(ids, bookingBill.getReferenceBill());
        return ids;
    }

    private static void addBillId(Set<Long> ids, Bill b) {
        if (b != null && b.getId() != null) {
            ids.add(b.getId());
        }
    }

    long countPaidFees(Set<Long> billIds) {
        String jpql = "select count(bf) from BillFee bf"
                + " where bf.retired = false"
                + " and bf.bill.id in :billIds"
                + " and bf.paidValue <> 0";
        Map<String, Object> params = new HashMap<>();
        params.put("billIds", new ArrayList<>(billIds));
        return getBillFeeFacade().findLongByJpqlStrict(jpql, params);
    }

    /**
     * True when both are the same bill session (by id; by reference when not saved).
     */
    static boolean sameBillSession(BillSession a, BillSession b) {
        if (a == b) {
            return true;
        }
        if (a == null || b == null || a.getId() == null || b.getId() == null) {
            return false;
        }
        return a.getId().equals(b.getId());
    }

    public BillSession cancelBookingBill(Bill bill, OnlineBooking bookingDetails) {
        // After a staff reschedule the booking lives in the new bill session; cancel that one, refund once.
        return cancelBookingBill(bill, bookingDetails, BillSession.followReschedule(bill.getSingleBillSession()));
    }

    /**
     * Cancels the booking on the bill session that the caller already validated, so the
     * checked session and the cancelled session are the same one.
     */
    public BillSession cancelBookingBill(Bill bill, OnlineBooking bookingDetails, BillSession currentBs) {

        BillSession bs = bill.getSingleBillSession();
        if (currentBs == null) {
            currentBs = bs;
        }
        // Write-time check: lock the paid bill row, then re-read the booking. If staff
        // rescheduled or cancelled it after the caller's checks, refuse and write nothing.
        Bill lockedPaidBill = getBillFacade().findWithLock(bill.getId());
        BillSession freshOrigin = bs == null ? null : billSessionFacade.findWithoutCache(bs.getId());
        BillSession freshCurrent = BillSession.followReschedule(freshOrigin);
        if (lockedPaidBill == null || lockedPaidBill.isCancelled()) {
            throw new ChannelBookingChangedException("This booking is already cancelled.");
        }
        if (!sameBillSession(freshCurrent, currentBs)) {
            throw new ChannelBookingChangedException("The hospital changed this booking. Get the booking details and try again.");
        }
        if (freshCurrent != null && freshCurrent.getBill() != null && freshCurrent.getBill().getId() != null) {
            Bill freshCurrentBill = getBillFacade().findWithoutCache(freshCurrent.getBill().getId());
            if (freshCurrentBill != null && freshCurrentBill.isCancelled()) {
                throw new ChannelBookingChangedException("This booking is already cancelled.");
            }
        }
        CancelledBill cb = createCancelBill1(bill);

        BillItem cItem = cancelBillItems(bs.getBillItem(), cb);
        BillSession cbs = cancelBillSession(currentBs, cb, cItem);
        bill.setCancelled(true);
        bill.getReferenceBill().setCancelled(true);

        if (bill.getPaidBill() != null) {
            bill.getPaidBill().setCancelled(true);
        }

        List<Payment> payments = createPayment(cb, PaymentMethod.Agent);
        bs.getBill().setCancelledBill(cb);
        getBillFacade().edit(bill);
        getBillFacade().edit(bill.getReferenceBill());
        bs.setReferenceBillSession(cbs);
        billSessionFacade.edit(bs);
        if (currentBs != bs) {
            currentBs.setReferenceBillSession(cbs);
            billSessionFacade.edit(currentBs);
            if (currentBs.getBill() != null) {
                if (currentBs.getBill().getCancelledBill() == null) {
                    currentBs.getBill().setCancelledBill(cb);
                }
                currentBs.getBill().setCancelled(true);
                getBillFacade().edit(currentBs.getBill());
            }
        }

        cancelOnlineBooking(bill.getReferenceBill().getOnlineBooking());

        fillBillSessionsAndUpdateBookingsCountInSessionInstance(bs.getSessionInstance());
        if (currentBs != bs) {
            fillBillSessionsAndUpdateBookingsCountInSessionInstance(currentBs.getSessionInstance());
        }

        return cbs;

        //  sendSmsOnChannelCancellationBookings();
    }

    private BillItem cancelBillItems(BillItem bi, CancelledBill can) {

        BillItem b = new BillItem();
        b.setBill(can);
        b.copy(bi);
        b.invertValue(bi);
        b.setCreatedAt(new Date());

        getBillItemFacade().create(b);

        String sql = "Select bf From BillFee bf where bf.retired=false and bf.billItem.id=" + bi.getId();
        List<BillFee> tmp = getBillFeeFacade().findByJpql(sql);
        cancelBillFee(can, b, tmp);

        return b;
    }

    private void cancelBillFee(Bill can, BillItem bt, List<BillFee> tmp) {
        for (BillFee nB : tmp) {
            BillFee bf = new BillFee();
            bf.copy(nB);
            bf.invertValue(nB);
            bf.setBill(can);
            bf.setBillItem(bt);
            bf.setCreatedAt(new Date());

            getBillFeeFacade().create(bf);
        }
    }

    private CancelledBill createCancelBill1(Bill bill) {
        CancelledBill cb = new CancelledBill();

        cb.copy(bill);
        cb.invertAndAssignValuesFromOtherBill(bill);
        cb.setAgentRefNo(bill.getAgentRefNo());
        cb.setCreditCompany(bill.getCreditCompany());
        cb.setBilledBill(bill);
        cb.setBillDate(new Date());
        cb.setBillTime(new Date());
        cb.setCreatedAt(new Date());
        cb.setBillTypeAtomic(BillTypeAtomic.CHANNEL_CANCELLATION_WITH_PAYMENT_ONLINE_BOOKING);
        cb.setInstitution(bill.getToInstitution());
        cb.setDepartment(bill.getToDepartment());

        String insId = billNumberBean.institutionChannelBillNumberGenerator(bill.getSingleBillSession().getSessionInstance().getOriginatingSession().getInstitution(), cb);

        if (insId.equals("")) {
            return null;
        }
        cb.setInsId(insId);

        String deptId = billNumberBean.departmentBillNumberGeneratorYearly(bill.getSingleBillSession().getSessionInstance().getOriginatingSession().getDepartment(), BillTypeAtomic.CHANNEL_BOOKING_FOR_PAYMENT_ONLINE_PENDING_PAYMENT);

        if (deptId.equals("")) {
            return null;
        }
        cb.setDeptId(deptId);
        getBillFacade().create(cb);
        cb.setPaymentMethod(bill.getPaymentMethod());

        getBillFacade().edit(cb);
        return cb;
    }

    public List<Payment> createPaymentForChannelAppoinmentCancellation(Bill cancellationBill, PaymentMethod cancelPaymentMethod, PaymentMethodData paymentMethodData, SessionController loggedSession) {
        List<Payment> ps = new ArrayList<>();
        if (cancelPaymentMethod == null) {
            List<Payment> originalBillPayments = billService.fetchBillPayments(cancellationBill.getBilledBill());
            if (originalBillPayments != null) {
                for (Payment originalBillPayment : originalBillPayments) {
                    Payment p = originalBillPayment.clonePaymentForNewBill();
                    p.invertValues();
                    p.setReferancePayment(originalBillPayment);
                    p.setBill(cancellationBill);
                    p.setInstitution(loggedSession.getInstitution());
                    p.setDepartment(loggedSession.getDepartment());
                    p.setCreatedAt(new Date());
                    p.setCreater(loggedSession.getLoggedUser());
                    paymentFacade.create(p);
                    ps.add(p);
                }
            }
        } else if (cancelPaymentMethod == PaymentMethod.MultiplePaymentMethods) {
            for (ComponentDetail cd : paymentMethodData.getPaymentMethodMultiple().getMultiplePaymentMethodComponentDetails()) {
                Payment p = new Payment();
                p.setBill(cancellationBill);
                p.setInstitution(loggedSession.getInstitution());
                p.setDepartment(loggedSession.getDepartment());
                p.setCreatedAt(new Date());
                p.setCreater(loggedSession.getLoggedUser());
                p.setPaymentMethod(cd.getPaymentMethod());
                // The line amount of every method; the cases below add the details of the method
                p.setPaidValue(MultiplePaymentSplitService.lineAmount(cd));

                switch (cd.getPaymentMethod()) {
                    case Card:
                        p.setBank(cd.getPaymentMethodData().getCreditCard().getInstitution());
                        p.setCreditCardRefNo(cd.getPaymentMethodData().getCreditCard().getNo());
                        p.setPaidValue(cd.getPaymentMethodData().getCreditCard().getTotalValue());
                        p.setComments(cd.getPaymentMethodData().getCreditCard().getComment());
                        break;
                    case Cheque:
                        p.setChequeDate(cd.getPaymentMethodData().getCheque().getDate());
                        p.setChequeRefNo(cd.getPaymentMethodData().getCheque().getNo());
                        p.setPaidValue(cd.getPaymentMethodData().getCheque().getTotalValue());
                        p.setComments(cd.getPaymentMethodData().getCheque().getComment());
                        break;
                    case Cash:
                        p.setPaidValue(cd.getPaymentMethodData().getCash().getTotalValue());
                        p.setComments(cd.getPaymentMethodData().getCash().getComment());
                        break;
                    case ewallet:
                        p.setPaidValue(cd.getPaymentMethodData().getEwallet().getTotalValue());
                        p.setComments(cd.getPaymentMethodData().getEwallet().getComment());
                        break;
                    case Slip:
                        p.setBank(cd.getPaymentMethodData().getSlip().getInstitution());
                        p.setRealizedAt(cd.getPaymentMethodData().getSlip().getDate());
                        p.setReferenceNo(cd.getPaymentMethodData().getSlip().getReferenceNo());
                        p.setComments(cd.getPaymentMethodData().getSlip().getComment());
                        break;
                    case Agent:
                    case Credit:
                    case PatientDeposit:
                    case OnCall:
                    case OnlineSettlement:
                    case Staff:
                    case YouOweMe:
                    case MultiplePaymentMethods:
                }
                p.setPaidValue(0 - Math.abs(p.getPaidValue()));
                paymentFacade.create(p);
                ps.add(p);
            }
        } else {
            Payment p = new Payment();
            p.setBill(cancellationBill);
            p.setInstitution(loggedSession.getInstitution());
            p.setDepartment(loggedSession.getDepartment());
            p.setCreatedAt(new Date());
            p.setCreater(loggedSession.getLoggedUser());
            p.setPaymentMethod(cancelPaymentMethod);
            p.setPaidValue(cancellationBill.getNetTotal());

            switch (cancelPaymentMethod) {
                case Card:
                    p.setBank(paymentMethodData.getCreditCard().getInstitution());
                    p.setCreditCardRefNo(paymentMethodData.getCreditCard().getNo());
                    p.setComments(paymentMethodData.getCreditCard().getComment());
                    break;
                case Cheque:
                    p.setChequeDate(paymentMethodData.getCheque().getDate());
                    p.setChequeRefNo(paymentMethodData.getCheque().getNo());
                    p.setComments(paymentMethodData.getCheque().getComment());
                    break;
                case Cash:
                    p.setComments(paymentMethodData.getCash().getComment());
                    break;
                case ewallet:
                    p.setComments(paymentMethodData.getEwallet().getComment());
                    break;

                case Agent:
                case Credit:
                case PatientDeposit:
                case Slip:
                case OnCall:
                case OnlineSettlement:
                case Staff:
                case YouOweMe:
                case MultiplePaymentMethods:
            }

            p.setPaidValue(0 - Math.abs(p.getBill().getNetTotal()));
            paymentFacade.create(p);
            ps.add(p);
        }
        return ps;
    }

    public List<Institution> findHospitals() {
        Map params = new HashMap();
        String jpql = "select c from Institution c "
                + " where c.retired=false "
                + " and c.institutionType =:type";

        params.put("type", InstitutionType.Company);

        return institutionFacade.findByJpql(jpql, params);
    }

    public List<SessionInstance> findSessionInstancesForDoctor(Institution institution, Long id) {
        String jpql = "Select i from SessionInstance i where i.retired = false"
                + " and i.originatingSession.institution=:ins "
                + " and i.cancelled = false and i.completed = false "
                + " and i.originatingSession.staff.id = :id";

        Map params = new HashMap();
        params.put("ins", institution);
        params.put("id", id);
        return sessionInstanceFacade.findByJpql(jpql, params);

    }

    public List<Institution> findInstitutionFromId(Long id) {
        String jpql = "Select i from Institution i where i.retired = false ";
        Map params = new HashMap();

        if (id != null && !id.toString().isEmpty()) {
            jpql += "and i.id = :id";
            params.put("id", id);

        }

        return institutionFacade.findByJpql(jpql, params);
    }

    public boolean checkHospitalId(Long id) {
        List<Institution> allHospitals = findInstitutionFromId(null);
        boolean availableHospitalWithId = false;
        for (Institution i : allHospitals) {
            if (i.getId() == id) {
                availableHospitalWithId = true;
            }
        }
        return availableHospitalWithId;
    }

    public Long checkSafeParseLong(String value) {
        try {
            Long data = Long.valueOf(value);
            return data;
        } catch (Exception e) {
            return null;
        }

    }

    public List<Speciality> findSpecilityFromId(Long id) {
        String jpql = "select s from Speciality s where s.retired=:ret ";
        Map<String, Object> params = new HashMap<>();
        params.put("ret", false);

        if (id != null && !id.toString().isEmpty()) {
            jpql += " and s.id=:id";
            params.put("id", id);
        }

        return specialityFacade.findByJpql(jpql, params);
    }

    public boolean checkSpecialityId(Long id) {
        List<Speciality> specialities = findSpecilityFromId(null);
        boolean availableSpecialityWithId = false;
        for (Speciality s : specialities) {
            if (s.getId() == id) {
                availableSpecialityWithId = true;
            }
        }
        return availableSpecialityWithId;
    }

    public List<Consultant> findConsultantFromName(String name, Long id) {
        StringBuffer jpql = new StringBuffer("select c from Consultant c where c.retired=:ret");
        Map m = new HashMap();
        m.put("ret", false);

        if (name != null && !name.isEmpty()) {
            jpql.append(" and c.person.name like :name");
            m.put("name", "%" + name + "%");
        }
        if (id != null && !id.toString().isEmpty()) {
            jpql.append(" and c.id =:id");
            m.put("id", id);
        }

        return consultantFacade.findByJpql(jpql.toString(), m);
    }

    public List<Speciality> findAllSpecilities() {
        String jpql;
        Map params = new HashMap();
        jpql = " select c  "
                + " from DoctorSpeciality c "
                + " where c.retired=:ret "
                + " order by c.name";
        params.put("ret", false);
        return staffFacade.findByJpql(jpql, params);
    }

    public List<Doctor> findDoctorsFromName(String name, Long id) {
        StringBuffer jpql = new StringBuffer("select c from Doctor c where c.retired=:ret");
        Map m = new HashMap();
        m.put("ret", false);

        if (name != null && !name.isEmpty()) {
            jpql.append(" and c.person.name like :name");
            m.put("name", "%" + name + "%");
        }
        if (id != null && !id.toString().isEmpty()) {
            jpql.append(" and c.id =:id");
            m.put("id", id);
        }

        return consultantFacade.findByJpql(jpql.toString(), m);
    }

    public boolean isFullyBookedSession(SessionInstance ss) {
        return isFullyBookedSession(ss, 0L);
    }

    /**
     * As {@link #isFullyBookedSession(SessionInstance)}, with {@code openHolds} extra places taken
     * by agent holds that are not yet completed (#25053).
     */
    public boolean isFullyBookedSession(SessionInstance ss, long openHolds) {
        return isFullyBookedSession(ss, openHolds, false);
    }

    /**
     * As {@link #isFullyBookedSession(SessionInstance, long)}; when {@code reservedBooking} is true
     * the booking takes one of the session's reserved numbers, so the reserved numbers are not
     * counted as already taken.
     */
    public boolean isFullyBookedSession(SessionInstance ss, long openHolds, boolean reservedBooking) {
        if (ss.getMaxNo() != 0&& configOptionApplicationController.getBooleanValueByKey("Limited appoinments session can't get appoinement more than max amount.")) {
            if (ss.getBookedPatientCount() != null) {
                int maxNo = ss.getMaxNo();
                long bookedPatientCount = ss.getBookedPatientCount();
                long reservedBookingCount = ss.getReservedBookingCount() != null ? ss.getReservedBookingCount() : 0L;
                long totalPatientCount;

                List<Integer> reservedNumbers = CommonFunctions.convertStringToIntegerList(ss.getReserveNumbers());
                if (!reservedBooking) {
                    bookedPatientCount = bookedPatientCount + reservedNumbers.size() - reservedBookingCount;
                }

                if (ss.getCancelPatientCount() != null) {
                    long canceledPatientCount = ss.getCancelPatientCount();
                    totalPatientCount = bookedPatientCount - canceledPatientCount;
                } else {
                    totalPatientCount = bookedPatientCount;
                }
                if (maxNo <= totalPatientCount + openHolds) {
                    return true;
                }
            }
            return false;
        }
        return false;

    }

    public List<SessionInstance> findSessionInstanceForDoctorSessions(List<Institution> institution, List<Speciality> specialities, List<Doctor> doctorList, Date sessionDate) {
        List<SessionInstance> sessionInstances;
        Map<String, Object> m = new HashMap<>();
        StringBuilder jpql = new StringBuilder("select i from SessionInstance i where i.retired=:ret and i.originatingSession.retired=:ret "
                + " and i.cancelled = false"
                + " and i.completed = false");

        // Handle sessionDate equality check
        if (sessionDate != null) {
            jpql.append(" and i.sessionDate >= :sd ");
            m.put("sd", sessionDate);
        } else if (sessionDate == null) {
            Date today = new Date();
            Calendar cal = Calendar.getInstance();
            cal.setTime(today);
            cal.add(Calendar.DAY_OF_YEAR, (configOptionApplicationController.getLongValueByKey("How Many days sessions need to share with online booking agent through API", 14L)).intValue());
            Date toDate = cal.getTime();

            jpql.append(" and i.sessionDate between :sd and :td ");
            m.put("sd", new Date());
            m.put("td", toDate);

        }

        // Additional conditions for consultant, institution, and specialities
        if (doctorList != null && !doctorList.isEmpty()) {
            jpql.append(" and i.originatingSession.staff in :os");
            m.put("os", doctorList);
        }
        if (institution != null && !institution.isEmpty()) {
            jpql.append(" and i.originatingSession.institution in :ins");
            m.put("ins", institution);
        }
        if (specialities != null && !specialities.isEmpty()) {
            jpql.append(" and i.originatingSession.staff.speciality in :spe ");
            m.put("spe", specialities);
        }

        jpql.append(" order by i.sessionDate, i.sessionTime asc");

        m.put("ret", false);

        sessionInstances = sessionInstanceFacade.findByJpqlWithoutCache(jpql.toString(), m, TemporalType.TIMESTAMP);
        return sessionInstances;
    }

    public List<SessionInstance> findSessionInstance(List<Institution> institution, List<Speciality> specialities, List<Doctor> doctorList, Date sessionDate) {
        List<SessionInstance> sessionInstances;
        Map<String, Object> m = new HashMap<>();
        StringBuilder jpql = new StringBuilder("select i from SessionInstance i where i.retired=:ret and i.originatingSession.retired=:ret "
                + " and i.cancelled = false"
                + " and i.completed = false");

        // Handle sessionDate equality check
        if (sessionDate != null) {
            jpql.append(" and i.sessionDate >= :sd ");
            m.put("sd", sessionDate);
        } else if (sessionDate == null) {
            Date today = new Date();
            Calendar cal = Calendar.getInstance();
            cal.setTime(today);
            cal.add(Calendar.DAY_OF_YEAR, configOptionApplicationController.getIntegerValueByKey("How Many days sessions need to share with online booking agent", 14));
            Date toDate = cal.getTime();

            jpql.append(" and i.sessionDate between :sd and :td ");
            m.put("sd", new Date());
            m.put("td", toDate);

        }

        // Additional conditions for consultant, institution, and specialities
        if (doctorList != null && !doctorList.isEmpty()) {
            jpql.append(" and i.originatingSession.staff in :os");
            m.put("os", doctorList);
        }
        if (institution != null && !institution.isEmpty()) {
            jpql.append(" and i.originatingSession.institution in :ins");
            m.put("ins", institution);
        }
        if (specialities != null && !specialities.isEmpty()) {
            jpql.append(" and i.originatingSession.staff.speciality in :spe ");
            m.put("spe", specialities);
        }

        m.put("ret", false);

        sessionInstances = sessionInstanceFacade.findByJpqlWithoutCache(jpql.toString(), m, TemporalType.TIMESTAMP);
        return filterAndfindUniqueNextImmidiateSessions(sessionInstances);
    }

    public List<SessionInstance> filterAndfindUniqueNextImmidiateSessions(List<SessionInstance> sessions) {
        if (sessions == null || sessions.isEmpty()) {
            return sessions;
        }

        Map<String, SessionInstance> uniqueSessions = new HashMap<>();

        for (SessionInstance session : sessions) {
            String insId = String.valueOf(session.getOriginatingSession().getInstitution().getId());
            String staffId = String.valueOf(session.getOriginatingSession().getStaff().getId());
            String key = insId + staffId;

            SessionInstance existingSession = uniqueSessions.get(key);

            if (existingSession == null) {
                uniqueSessions.put(key, session);
            } else if (existingSession.getSessionDate().after(session.getSessionDate())) {
                uniqueSessions.put(key, session);
            } else if (existingSession.getSessionDate().equals(session.getSessionDate()) && existingSession.getSessionTime().after(session.getSessionTime())) {
                uniqueSessions.put(key, session);
            }

        }

        return new ArrayList<>(uniqueSessions.values());
    }

    public WebUser checkUserCredentialForApi(String temUserName, String temPassword, String clientIp) {
        return apiUserAuthenticationService.authenticate(temUserName, temPassword, clientIp);
    }

    @EJB
    ApiKeyFacade apiKeyFacade;

    // Hardening. All non-retired Token keys of the user, expired ones included.
    // The facade gives an empty list on a query error, so no key is created then.
    public List<ApiKey> listTokenApiKeysForUser(WebUser user) {
        String j;
        j = "select a "
                + " from ApiKey a "
                + " where a.retired=false "
                + " and a.webUser=:wu "
                + " and a.keyType=:kt ";
        Map<String, Object> m = new HashMap<>();
        m.put("wu", user);
        m.put("kt", ApiKeyType.Token);
        return apiKeyFacade.findByJpql(j, m);
    }

    // Hardening. The valid Token key with the latest expiry, or null.
    // "Expired" is the same test as the normal key check: expiry before now.
    public static ApiKey findUsableTokenKey(List<ApiKey> keys, Date now) {
        return latestTokenKey(keys).filter(k -> k.getDateOfExpiary() != null
                && !k.getDateOfExpiary().before(now)).orElse(null);
    }

    // Hardening. The non-retired Token key with the latest expiry, expired or not, or null.
    public static ApiKey findPreviousTokenKey(List<ApiKey> keys) {
        return latestTokenKey(keys).orElse(null);
    }

    private static Optional<ApiKey> latestTokenKey(List<ApiKey> keys) {
        if (keys == null) {
            return Optional.empty();
        }
        return keys.stream()
                .filter(k -> k != null && !k.isRetired() && k.getKeyType() == ApiKeyType.Token)
                .max(Comparator.comparing(ApiKey::getDateOfExpiary, Comparator.nullsFirst(Comparator.naturalOrder()))
                        .thenComparing(ApiKey::getId, Comparator.nullsFirst(Comparator.naturalOrder())));
    }

    public ApiKey createNewApiKeyForApiResponse(WebUser user, Institution institution) {
        UUID uuid = UUID.randomUUID();
        ApiKey newOne = new ApiKey();
        newOne.setWebUser(user);
        newOne.setKeyType(ApiKeyType.Token);
        newOne.setKeyValue(uuid.toString());
        Calendar c = Calendar.getInstance();
        c.add(Calendar.MONTH, 12);
        newOne.setDateOfExpiary(c.getTime());
        newOne.setInstitution(institution);
        newOne.setCreater(user);
        newOne.setCreatedAt(new Date());
        apiKeyFacade.create(newOne);
        return newOne;
    }

    public SessionInstance findNextSessionInstance(List<Institution> institution, List<Speciality> specialities, List<Doctor> doctorList, Date sessionDate) {
        Map<String, Object> m = new HashMap<>();
        StringBuilder jpql = new StringBuilder("select i from SessionInstance i where i.retired=:ret and i.originatingSession.retired=:ret "
                + " and i.cancelled = false"
                + " and i.completed = false");

        // Handle sessionDate equality check
        if (sessionDate != null) {
            jpql.append(" and i.sessionDate > :sd ");
            m.put("sd", sessionDate);
            // System.out.println(sessionDate);
        }
//
//        if(fromDate != null){
//            jpql.append(" and i.sessionDate >= :fd");
//            m.put("fd", fromDate);
//        }

        // Additional conditions for consultant, institution, and specialities
        if (doctorList != null && !doctorList.isEmpty()) {
            jpql.append(" and i.originatingSession.staff in :os");
            m.put("os", doctorList);
        }
        if (institution != null && !institution.isEmpty()) {
            jpql.append(" and i.originatingSession.institution in :ins");
            m.put("ins", institution);
        }
        if (specialities != null && !specialities.isEmpty()) {
            jpql.append(" and i.originatingSession.staff.speciality in :spe ");
            m.put("spe", specialities);
        }
        jpql.append(" order by i.sessionDate asc");

        m.put("ret", false);
        return sessionInstanceFacade.findFirstByJpql(jpql.toString(), m, TemporalType.DATE);
        // System.out.println(jpql.toString()+"\n"+sessionInstances.size()+"\n"+m.values());

    }

    public Bill settleOnlineAgentInitialBooking(BillSession preBillSession, String refNo, double agencyCharge) {
        Bill paidBill = saveAgentOnlinePaymentCompletionBill(preBillSession, refNo);
        BillItem paidBillItem = savePaidBillItem(paidBill, preBillSession);
        savePaidBillFee(paidBill, paidBillItem, preBillSession);
        BillSession paidBillSession = savePaidBillSession(paidBill, paidBillItem, preBillSession);
        paidBillItem.setBillSession(paidBillSession);

        preBillSession.setPaidBillSession(paidBillSession);
        preBillSession.getBill().setPaidAmount(paidBill.getPaidAmount());
        preBillSession.getBill().setBalance(0.0);
        preBillSession.getBill().setPaidBill(paidBill);
        preBillSession.getBill().setPaid(true);

        List<BillItem> savingBillItems = new ArrayList<>();
        savingBillItems.add(paidBillItem);
        paidBill.setBillItems(savingBillItems);

        getBillFacade().edit(preBillSession.getBill());
        getBillSessionFacade().edit(paidBillSession);
        getBillSessionFacade().edit(preBillSession);

        paidBill.setSingleBillItem(paidBillItem);
        paidBill.setSingleBillSession(paidBillSession);
        getBillFacade().editAndCommit(paidBill);
        getBillItemFacade().edit(paidBillItem);

        List<Payment> p = createPayment(paidBill, paidBill.getPaymentMethod());

        OnlineBooking bookingDetails = preBillSession.getBill().getOnlineBooking();
        bookingDetails.setOnlineBookingPayment(agencyCharge);
        bookingDetails.setHospitalFee(paidBill.getHospitalFee());
        bookingDetails.setDoctorFee(paidBill.getStaffFee());
        bookingDetails.setNetTotalForOnlineBooking(CommonFunctions.roundToTwoDecimals(paidBill.getNetTotal() + agencyCharge));
        bookingDetails.setOnlineBookingStatus(OnlineBookingStatus.ACTIVE);
        bookingDetails.setAppoinmentTotalAmount(paidBill.getNetTotal());

        getOnlineBookingFacade().edit(bookingDetails);

        fillBillSessionsAndUpdateBookingsCountInSessionInstance(preBillSession.getSessionInstance());

        return paidBill;
    }

    public Payment createPaymentForCancellations(Bill bill, PaymentMethod pm) {
        Payment p = new Payment();
        p.setBill(bill);
        double valueToSet = 0 - Math.abs(bill.getNetTotal());
        p.setPaidValue(valueToSet);
        p.setCreatedAt(new Date());
        p.setPaymentMethod(pm);
        if (pm == null) {
            pm = bill.getPaymentMethod();
        }
        if (p.getId() == null) {
            paymentFacade.create(p);
        }
        return p;
    }

    public List<Payment> createPayment(Bill bill, PaymentMethod pm) {
        List<Payment> ps = new ArrayList<>();
        Payment p = new Payment();
        p.setBill(bill);
        p.setInstitution(bill.getInstitution());
        p.setDepartment(bill.getDepartment());
        p.setCreatedAt(new Date());
        p.setPaymentMethod(pm);
        p.setPaidValue(bill.getNetTotal());
        paymentFacade.create(p);

        ps.add(p);
        return ps;

    }

    private BillItem savePaidBillItem(Bill b, BillSession bs) {
        BillItem bi = new BillItem();
        bi.copy(bs.getBillItem());
        bi.setCreatedAt(new Date());
        bi.setBill(b);
        getBillItemFacade().createAndFlush(bi);
        return bi;
    }

    private void savePaidBillFee(Bill b, BillItem bi, BillSession bs) {

        for (BillFee f : bs.getBill().getBillFees()) {

            BillFee bf = new BillFee();
            bf.copy(f);
            bf.setCreatedAt(Calendar.getInstance().getTime());
            bf.setBill(b);
            bf.setBillItem(bi);
            getBillFeeFacade().create(bf);
        }
    }

    private BillSession savePaidBillSession(Bill paidBill, BillItem paidBillItem, BillSession preBillSession) {
        BillSession paidBillSession = new BillSession();
        paidBillSession.copy(preBillSession);
        paidBillSession.setBill(paidBill);
        paidBillSession.setBillItem(paidBillItem);
        paidBillSession.setCreatedAt(new Date());

        getBillSessionFacade().create(paidBillSession);
        return paidBillSession;

    }

    private Bill saveAgentOnlinePaymentCompletionBill(BillSession bs, String refNo) {
        Bill completedOnlineBookingBill = new BilledBill();
        completedOnlineBookingBill.setAgentRefNo(refNo);
        completedOnlineBookingBill.copy(bs.getBill());
        completedOnlineBookingBill.setDepartment(bs.getBill().getDepartment());
        completedOnlineBookingBill.setInstitution(bs.getBill().getInstitution());
        completedOnlineBookingBill.copyValue(bs.getBill());
        completedOnlineBookingBill.setPaidAmount(bs.getBill().getNetTotal());
        completedOnlineBookingBill.setBalance(0.0);
        completedOnlineBookingBill.setPaymentMethod(PaymentMethod.Agent);
        completedOnlineBookingBill.setReferenceBill(bs.getBill());
        completedOnlineBookingBill.setBillType(BillType.ChannelAgent);
        completedOnlineBookingBill.setBillTypeAtomic(BillTypeAtomic.CHANNEL_BOOKING_FOR_PAYMENT_ONLINE_COMPLETED_PAYMENT);

        String deptId = billNumberBean.departmentBillNumberGeneratorYearlyInNewTransaction(bs.getDepartment(), BillTypeAtomic.CHANNEL_BOOKING_FOR_PAYMENT_ONLINE_COMPLETED_PAYMENT);

        completedOnlineBookingBill.setInsId(deptId);
        completedOnlineBookingBill.setDeptId(deptId);
        completedOnlineBookingBill.setBookingId(deptId);
        completedOnlineBookingBill.setDepartment(bs.getDepartment());
        completedOnlineBookingBill.setInstitution(bs.getInstitution());
        completedOnlineBookingBill.setBillDate(new Date());
        completedOnlineBookingBill.setBillTime(new Date());
        completedOnlineBookingBill.setCreatedAt(new Date());

        getBillFacade().create(completedOnlineBookingBill);

        return completedOnlineBookingBill;
    }

    private List<BillFee> createBillFeeForSessions(Bill bill, BillItem billItem, boolean thisIsAnAdditionalFee, PriceMatrix priceMatrix) {
        List<BillFee> billFeeList = new ArrayList<>();
        double tmpTotal = 0;
        double tmpDiscount = 0;
        double tmpGrossTotal = 0.0;

        List<ItemFee> sessionsFees = null;

        if (thisIsAnAdditionalFee) {
            sessionsFees = findItemFees(billItem.getItem());
        } else {
            if (billItem.getItem() instanceof ServiceSession) {
                sessionsFees = findServiceSessionFees((ServiceSession) billItem.getItem());
            }
        }

        if (sessionsFees == null) {
            return billFeeList;
        }
        for (ItemFee f : sessionsFees) {
            if (bill.getPaymentMethod() != PaymentMethod.Agent) {
                if (f.getFeeType() == FeeType.OtherInstitution) {
                    continue;
                }
            }
            if (bill.getPaymentMethod() != PaymentMethod.OnCall) {
                if (f.getFeeType() == FeeType.OwnInstitution && f.getName().equalsIgnoreCase("On-Call Fee")) {
                    continue;
                }
            }
            BillFee bf = new BillFee();
            bf.setBill(bill);
            bf.setBillItem(billItem);
            bf.setCreatedAt(new Date());
            // bf.setCreater(getSessionController().getLoggedUser());
            if (f.getFeeType() == FeeType.OwnInstitution) {
                bf.setInstitution(f.getInstitution());
                bf.setDepartment(f.getDepartment());
            } else if (f.getFeeType() == FeeType.OtherInstitution) {
                bf.setInstitution(bill.getInstitution());
            } else if (f.getFeeType() == FeeType.Staff) {
                bf.setSpeciality(f.getSpeciality());
                bf.setStaff(f.getStaff());
            }

            bf.setFee(f);
            bf.setFeeAt(new Date());
            bf.setOrderNo(0);
            bf.setPatient(bill.getPatient());

            if (bf.getPatienEncounter() != null) {
                bf.setPatienEncounter(bill.getPatientEncounter());
            }

            bf.setPatient(bill.getPatient());

            if (f.getFeeType() == FeeType.Staff) {
                bf.setStaff(f.getStaff());
            }

            if (f.getFeeType() == FeeType.OwnInstitution) {
                bf.setInstitution(bill.getInstitution());
            }

            double d = 0;
            if (bill.getOnlineBooking().isForeignStatus()) {
                bf.setFeeValue(f.getFfee());
                bf.setFeeGrossValue(f.getFfee());
            } else {
                bf.setFeeValue(f.getFee());
                bf.setFeeGrossValue(f.getFee());
            }

//            priceMatrix = priceMatrixController.fetchChannellingMemberShipDiscount(paymentMethod, paymentScheme, selectedSessionInstance.getOriginatingSession().getCategory());
            if (priceMatrix != null) {
                if (f.getFeeType() == FeeType.OwnInstitution) {
                    d = bf.getFeeValue() * (priceMatrix.getDiscountPercent() / 100);
                    bf.setFeeDiscount(d);
                } else if (f.getFeeType() == FeeType.Staff) {
                    bf.setFeeDiscount(0.0);
                } else {
                    bf.setFeeDiscount(0.0);
                }

                bf.setFeeGrossValue(bf.getFeeGrossValue());
                bf.setFeeValue(bf.getFeeGrossValue() - bf.getFeeDiscount());
                tmpDiscount += d;
            }

            tmpGrossTotal += bf.getFeeGrossValue();
            tmpTotal += bf.getFeeValue();
            billFeeFacade.create(bf);
            billFeeList.add(bf);
        }

        billItem.setDiscount(tmpDiscount);
        billItem.setNetValue(tmpTotal);
        getBillItemFacade().edit(billItem);

        return billFeeList;

    }

    public List<ChannelUserSummeryDTO> fetchChannelUserSummeryDTOs(Date apptDate, Institution institution, Department department, PaymentMethod paymentMethod) {
        Map m = new HashMap();
        List<ChannelUserSummeryDTO> userSummaryDtos = new ArrayList<>();

        String sql = "Select new com.divudi.core.data.dto.channel.ChannelIncomeDTO( "
                    + " b.id, b.billDate, b.billTypeAtomic, c.id, c.name, b.paymentMethod, "
                    + " b.hospitalFee, b.staffFee, b.netTotal "
                    + " ) "
                    + " from Bill b "
                    + " join b.creater c "
                    + " join b.singleBillSession bs "
                    + " where bs.sessionInstance.sessionDate = :apptDate "
                    + " and b.billTypeAtomic in :bta "
                    + " and b.billType <> :bt "
                    + " and b.retired=false and bs.retired=false and bs.sessionInstance.retired=false ";

        List<BillTypeAtomic> btaList = new ArrayList<>();

        btaList.add(BillTypeAtomic.CHANNEL_BOOKING_WITH_PAYMENT);
        btaList.add(BillTypeAtomic.CHANNEL_PAYMENT_FOR_BOOKING_BILL);
        btaList.add(BillTypeAtomic.CHANNEL_CANCELLATION_WITH_PAYMENT);
        btaList.add(BillTypeAtomic.CHANNEL_REFUND_WITH_PAYMENT);

        m.put("bta", btaList);
        m.put("bt", BillType.ChannelAgent);
        m.put("apptDate", apptDate);

        if (institution != null) {
            sql += " and b.institution = :ins ";
            m.put("ins", institution);
        }

        if (department != null) {
            sql += " and b.department = :dept ";
            m.put("dept", department);
        }

        if (paymentMethod != null) {
            sql += " and (b.paymentMethod = :pm or exists(select p.id from Payment p where p.bill = b and p.paymentMethod = :pm)) "; 
            m.put("pm", paymentMethod); 
        } 

        List<ChannelIncomeDTO> dtoList = (List<ChannelIncomeDTO>) billFacade.findLightsByJpqlWithoutCache(sql, m, TemporalType.TIMESTAMP);

        if (dtoList == null || dtoList.isEmpty()) {
            return null;
        }
        System.out.println("size of dto list : " + dtoList.size() );

        Map<String, ChannelUserSummeryByDateDTO> summeryByDateMap = new HashMap<>();

        for (ChannelIncomeDTO dto : dtoList) {
            if (dto.getCashierId() == null) {
                continue;
            }
            System.out.println("bill: " + dto.getBillId() + ", payment method: " + dto.getPaymentMethod() + "bta:" + dto.getBillTypeAtomic());

            if (dto.getPaymentMethod() == null || dto.getPaymentMethod() == PaymentMethod.MultiplePaymentMethods) {
                List<Payment> payments = billService.fetchBillPaymentsFromBillId(dto.getBillId());
                boolean counted = false;

                if (payments != null) {
                    System.out.println("size of payments : " + payments.size() );
                    for (Payment p : payments) {
                        if (p.getPaymentMethod() == null) {
                            continue;
                        }
                        if (paymentMethod != null && paymentMethod != PaymentMethod.MultiplePaymentMethods && p.getPaymentMethod() != paymentMethod) {
                            continue;
                        }

                        ChannelUserSummeryByDateDTO summeryByDate = summeryByDateMap.computeIfAbsent(
                                generateKey(dto.getBilledDate(), dto.getCashierId()),
                                k -> {
                                    ChannelUserSummeryByDateDTO s = new ChannelUserSummeryByDateDTO();
                                    s.setBilledDate(dto.getBilledDate());
                                    s.setUser(dto.getBilledBy());
                                    return s;
                                }
                        );

                        summeryByDate.setDoctorFee(summeryByDate.getDoctorFee() + (dto.getDoctorFee() * (p.getPaidValue() / dto.getPaymentFee())));
                        summeryByDate.setHosFee(summeryByDate.getHosFee() + (dto.getHosFee() * (p.getPaidValue() / dto.getPaymentFee())));
                        summeryByDate.setTotal(summeryByDate.getTotal() + p.getPaidValue());

                        System.out.println("count" + counted);
                        if (!counted) {
                            switch (dto.getBillTypeAtomic()) {
                                case CHANNEL_BOOKING_WITH_PAYMENT:
                                case CHANNEL_PAYMENT_FOR_BOOKING_BILL:
                                    summeryByDate.setBilledCount((summeryByDate.getBilledCount() + 1));
                                    summeryByDate.setTotalCount((summeryByDate.getTotalCount() + 1));
                                    break;
                                case CHANNEL_CANCELLATION_WITH_PAYMENT:
                                    summeryByDate.setCancelledCount((summeryByDate.getCancelledCount() + 1));
                                    summeryByDate.setTotalCount((summeryByDate.getTotalCount() - 1));
                                    break;
                                case CHANNEL_REFUND_WITH_PAYMENT:
                                    summeryByDate.setRefundCount((summeryByDate.getRefundCount() + 1));
                                    summeryByDate.setTotalCount((summeryByDate.getTotalCount() - 1));
                                    break;
                                default:
                                    break;
                            }
                            counted = true;
                        }

                    }
                }
            } else {
                ChannelUserSummeryByDateDTO summeryByDate = summeryByDateMap.computeIfAbsent(
                        generateKey(dto.getBilledDate(), dto.getCashierId()),
                        k -> {
                            ChannelUserSummeryByDateDTO s = new ChannelUserSummeryByDateDTO();
                            s.setBilledDate(dto.getBilledDate());
                            s.setUser(dto.getBilledBy());
                            return s;
                        }
                );

                summeryByDate.setDoctorFee(summeryByDate.getDoctorFee() + dto.getDoctorFee());
                summeryByDate.setHosFee(summeryByDate.getHosFee() + dto.getHosFee());
                summeryByDate.setTotal(summeryByDate.getTotal() + dto.getPaymentFee());

                switch (dto.getBillTypeAtomic()) {
                    case CHANNEL_BOOKING_WITH_PAYMENT:
                    case CHANNEL_PAYMENT_FOR_BOOKING_BILL:
                        summeryByDate.setBilledCount((summeryByDate.getBilledCount() + 1));
                        summeryByDate.setTotalCount((summeryByDate.getTotalCount() + 1));
                        break;
                    case CHANNEL_CANCELLATION_WITH_PAYMENT:
                        summeryByDate.setCancelledCount((summeryByDate.getCancelledCount() + 1));
                        summeryByDate.setTotalCount((summeryByDate.getTotalCount() - 1));
                        break;
                    case CHANNEL_REFUND_WITH_PAYMENT:
                        summeryByDate.setRefundCount((summeryByDate.getRefundCount() + 1));
                        summeryByDate.setTotalCount((summeryByDate.getTotalCount() - 1));
                        break;
                    default:
                        break;
                }
            }
        }

        Map<String, ChannelUserSummeryDTO> userSummeryMap = new HashMap<>();

        for (ChannelUserSummeryByDateDTO summeryByDate : summeryByDateMap.values()) {
            ChannelUserSummeryDTO userSummery = userSummeryMap.computeIfAbsent(
                    summeryByDate.getUser(),
                    k -> {
                        ChannelUserSummeryDTO s = new ChannelUserSummeryDTO();
                        return s;
                    }
            );

            userSummery.getEntriesByDate().add(summeryByDate);
            userSummery.setDoctorFee(userSummery.getDoctorFee() + summeryByDate.getDoctorFee());
            userSummery.setHosFee(userSummery.getHosFee() + summeryByDate.getHosFee());
            userSummery.setTotal(userSummery.getTotal() + summeryByDate.getTotal());
            userSummery.setBilledCount(userSummery.getBilledCount() + summeryByDate.getBilledCount());
            userSummery.setCancelledCount(userSummery.getCancelledCount() + summeryByDate.getCancelledCount());
            userSummery.setRefundCount(userSummery.getRefundCount() + summeryByDate.getRefundCount());
            userSummery.setTotalCount(userSummery.getTotalCount() + summeryByDate.getTotalCount());
        }

        userSummaryDtos = new ArrayList<>(userSummeryMap.values());

        return userSummaryDtos;
    }

    // Helper method: bill date and cashier id key
    private String generateKey(Date billDate, Long cashierId) {
        if (billDate == null || cashierId == null) {
            return "";
        }
        return billDate.toString() + "_" + cashierId;
    }

}
