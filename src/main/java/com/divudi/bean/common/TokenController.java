package com.divudi.bean.common;

import com.divudi.bean.pharmacy.PharmacyBillSearch;
import com.divudi.bean.pharmacy.PharmacyPreSettleController;
import com.divudi.bean.pharmacy.PharmacySaleController;
import com.divudi.bean.pharmacy.PharmacySaleForCashierController;
import com.divudi.core.data.BillType;
import com.divudi.core.data.BillTypeAtomic;
import com.divudi.core.data.TokenType;
import com.divudi.ejb.BillNumberGenerator;
import com.divudi.core.entity.Bill;
import com.divudi.core.entity.BillItem;
import com.divudi.core.entity.Department;
import com.divudi.core.entity.Institution;
import com.divudi.core.entity.Patient;
import com.divudi.core.entity.Person;
import com.divudi.core.entity.PreBill;
import com.divudi.core.entity.Token;
import com.divudi.core.facade.BillFacade;
import com.divudi.core.facade.BillItemFacade;
import com.divudi.core.facade.DepartmentFacade;
import com.divudi.core.facade.TokenFacade;
import com.divudi.core.util.JsfUtil;
import com.divudi.core.data.PaymentMethod;
import javax.inject.Named;
import javax.enterprise.context.SessionScoped;
import javax.faces.context.FacesContext;
import java.io.Serializable;
import java.util.ArrayList;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import javax.ejb.EJB;
import javax.inject.Inject;
import javax.persistence.TemporalType;

/**
 *
 * @author acer
 */
@Named
@SessionScoped
public class TokenController implements Serializable, ControllerWithPatient {

    // <editor-fold defaultstate="collapsed" desc="EJBs">
    @EJB
    BillNumberGenerator billNumberGenerator;
    @EJB
    TokenFacade tokenFacade;
    @EJB
    BillFacade billFacade;
    @EJB
    BillItemFacade billItemFacade;
    @EJB
    DepartmentFacade departmentFacade;
    // </editor-fold>

    // <editor-fold defaultstate="collapsed" desc="Controllers">
    @Inject
    SessionController sessionController;
    @Inject
    PharmacySaleController pharmacySaleController;
    @Inject
    PharmacySaleForCashierController pharmacySaleForCashierController;
    @Inject
    PharmacyPreSettleController pharmacyPreSettleController;
    @Inject
    PatientController patientController;
    @Inject
    PharmacyBillSearch pharmacyBillSearch;
    @Inject
    ConfigOptionApplicationController configOptionApplicationController;

    // </editor-fold>
    // <editor-fold defaultstate="collapsed" desc="Class variables">
    private Token currentToken;

    private PaymentMethod paymentMethod;

    private Token removeingToken;
    private List<Token> inprogressTokensSaleForCashier;
     private List<Token> currentTokensSaleForCashier;
    private List<Token> currentTokens;
    private List<Token> currentTokensCounterWise;
    private Department department;
    private Institution institution;
    private Department counter;
    private Patient patient;
    private Department selectedCounter;

    private boolean patientDetailsEditable;

    // </editor-fold>
    public TokenController() {

    }

    private void resetClassVariables() {
        currentToken = null;
        removeingToken = null;
        currentTokens = null;
        patient = null;
    }

    public String navigateToTokenIndex() {
        resetClassVariables();
        return "/token/index?faces-redirect=true";
    }

    public String navigateToCreateNewPharmacyToken() {
        resetClassVariables();
        currentToken = new Token();
        currentToken.setTokenType(TokenType.PHARMACY_TOKEN);
        currentToken.setDepartment(sessionController.getDepartment());
        currentToken.setFromDepartment(sessionController.getDepartment());
        currentToken.setPatient(getPatient());
        currentToken.setInstitution(sessionController.getInstitution());
        currentToken.setFromInstitution(sessionController.getInstitution());
        if (getCounter() == null) {
            if (sessionController.getLoggableSubDepartments() != null
                    && !sessionController.getLoggableSubDepartments().isEmpty()) {
                counter = sessionController.getLoggableSubDepartments().get(0);
            }
        }
        currentToken.setCounter(getCounter());
        if (counter != null) {
            currentToken.setToDepartment(counter.getSuperDepartment());
            if (counter.getSuperDepartment() != null) {
                currentToken.setToInstitution(counter.getSuperDepartment().getInstitution());
            }
        }
        return "/token/pharmacy_token";
    }

    public String navigateToManagePharmacyTokens() {
        fillPharmacyTokens();
        return "/token/pharmacy_tokens";
    }

    public void logoutFromTvScreen() {
        selectedCounter = null;
    }

    public void fillPharmacyTokens() {
        String j = "Select t "
                + " from Token t"
                + " where t.department=:dep"
                + " and t.tokenDate=:date "
                + " and t.tokenType=:ty"
                + " and t.completed=:com";
        Map m = new HashMap();
        m.put("dep", sessionController.getDepartment());
        m.put("date", new Date());
        m.put("ty", TokenType.PHARMACY_TOKEN);
        m.put("com", false);
        if (counter != null) {
            j += " and t.counter =:ct";
            m.put("ct", counter);
        }
        j += " order by t.id DESC";
        currentTokens = tokenFacade.findByJpql(j, m, TemporalType.DATE);
    }

    public String navigateToManagePharmacyTokensCompleted() {
        fillPharmacyTokensCompleted();
        return "/token/pharmacy_tokens_completed";
    }

    public void fillPharmacyTokensCompleted() {
        String j = "Select t "
                + " from Token t"
                + " where t.department=:dep"
                + " and t.tokenDate=:date "
                + " and t.tokenType=:ty"
                + " and t.completed=:com";
        Map m = new HashMap();

        m.put("dep", sessionController.getDepartment());
        m.put("date", new Date());
        m.put("ty", TokenType.PHARMACY_TOKEN);
        m.put("com", true);
        if (counter != null) {
            j += " and t.counter =:ct";
            m.put("ct", counter);
        }
        j += " order by t.id";
        currentTokens = tokenFacade.findByJpql(j, m, TemporalType.DATE);
    }

    public String navigateToManagePharmacyTokensCalled() {
        fillPharmacyTokensCalled();
        return "/token/pharmacy_tokens_called"; // Adjust the navigation string as per your page structure
    }

    public String navigateToManagePharmacyTokensCalledByCounter() {
        return "/token/pharmacy_tokens_called_counter_wise"; // Adjust the navigation string as per your page structure
    }

    private Date startOfToday() {
        java.util.Calendar c = java.util.Calendar.getInstance();
        c.set(java.util.Calendar.HOUR_OF_DAY, 0);
        c.set(java.util.Calendar.MINUTE, 0);
        c.set(java.util.Calendar.SECOND, 0);
        c.set(java.util.Calendar.MILLISECOND, 0);
        return c.getTime();
    }

    // Exclusive upper bound, so a bill dated tomorrow (server clock corrected
    // after it was saved) does not show on today's TV.
    private Date startOfTomorrow() {
        java.util.Calendar c = java.util.Calendar.getInstance();
        c.setTime(startOfToday());
        c.add(java.util.Calendar.DATE, 1);
        return c.getTime();
    }

    public static final String BOARD_NO_LOGIN_KEY
            = "Pharmacy Sale for Cashier Token Display - Open Without Login";
    public static final String BOARD_NO_LOGIN_DEPARTMENT_KEY
            = "Pharmacy Sale for Cashier Token Display - Department Id Shown Without Login";
    public static final String BOARD_NO_LOGIN_ADDITIONAL_DEPARTMENTS_KEY
            = "Pharmacy Sale for Cashier Token Display - Additional Department Ids Allowed Without Login";
    private static final String BOARD_DEPARTMENT_PARAM = "dep";

    // True only for an anonymous request on a hospital that turned the option on.
    // Read-only option read: an anonymous request must never create a config row.
    public boolean isNoLoginBoard() {
        return !sessionController.isLogged()
                && configOptionApplicationController.getBooleanValueByKeyReadOnly(BOARD_NO_LOGIN_KEY, false);
    }

    // Keeps the "dep" URL parameter in the view map when the board page is first
    // opened. This bean is session scoped, so a field would be shared by all tabs
    // of one browser; the view map is per tab and lasts through the polls. A
    // postback cannot change it.
    public void captureBoardDepartmentRequest() {
        FacesContext context = FacesContext.getCurrentInstance();
        if (context.isPostback()) {
            return;
        }
        String requested = context.getExternalContext().getRequestParameterMap().get(BOARD_DEPARTMENT_PARAM);
        if (requested != null) {
            context.getViewRoot().getViewMap().put(BOARD_DEPARTMENT_PARAM, requested);
        }
    }

    private String requestedBoardDepartment() {
        Map<String, Object> viewMap = FacesContext.getCurrentInstance().getViewRoot().getViewMap(false);
        return viewMap == null ? null : (String) viewMap.get(BOARD_DEPARTMENT_PARAM);
    }

    // The department the Sale for Cashier board shows. A logged-in user: the
    // session department (as before); the URL parameter is ignored. Without
    // login, and only with the option on: the default department set in the
    // option, or the one named by the URL parameter if an admin allowed it. Any
    // other value gives no department, so the board stays empty.
    public Department getBoardDepartment() {
        if (!isNoLoginBoard()) {
            return sessionController.getDepartment();
        }
        Long defaultId = configOptionApplicationController.getLongValueByKeyReadOnly(BOARD_NO_LOGIN_DEPARTMENT_KEY);
        String requested = requestedBoardDepartment();
        Long id = defaultId;
        if (requested != null) {
            id = parseId(requested);
            if (id == null || !(id.equals(defaultId) || isAdditionalBoardDepartment(id))) {
                return null;
            }
        }
        if (id == null || id <= 0) {
            return null;
        }
        Department d = departmentFacade.find(id);
        if (d == null || d.isRetired()) {
            return null;
        }
        return d;
    }

    private boolean isAdditionalBoardDepartment(Long id) {
        String allowed = configOptionApplicationController.getShortTextValueByKeyReadOnly(BOARD_NO_LOGIN_ADDITIONAL_DEPARTMENTS_KEY, "");
        if (allowed == null) {
            return false;
        }
        for (String entry : allowed.split(",")) {
            if (id.equals(parseId(entry))) {
                return true;
            }
        }
        return false;
    }

    // A positive id, or null for anything else.
    private static Long parseId(String text) {
        if (text == null) {
            return null;
        }
        try {
            long id = Long.parseLong(text.trim());
            return id > 0 ? id : null;
        } catch (NumberFormatException e) {
            return null;
        }
    }

    // The lists the board page renders. A logged-in user: the lists the polls
    // fill (as before). Without login, two tabs of one browser can show
    // different departments, so the lists are not kept in this session bean:
    // they are read once for each request.
    public List<Token> getBoardCalledTokens() {
        if (!isNoLoginBoard()) {
            return currentTokensSaleForCashier;
        }
        Map<String, Object> requestMap = FacesContext.getCurrentInstance().getExternalContext().getRequestMap();
        List<Token> tokens = (List<Token>) requestMap.get("boardCalledTokens");
        if (tokens == null) {
            tokens = findSaleForCashierCalledTokens(getBoardDepartment());
            requestMap.put("boardCalledTokens", tokens);
        }
        return tokens;
    }

    public List<Token> getBoardInprogressTokens() {
        if (!isNoLoginBoard()) {
            return inprogressTokensSaleForCashier;
        }
        Map<String, Object> requestMap = FacesContext.getCurrentInstance().getExternalContext().getRequestMap();
        List<Token> tokens = (List<Token>) requestMap.get("boardInprogressTokens");
        if (tokens == null) {
            tokens = findSaleForCashierInprogressTokens(getBoardDepartment());
            requestMap.put("boardInprogressTokens", tokens);
        }
        return tokens;
    }

    public Institution getBoardInstitution() {
        if (!isNoLoginBoard()) {
            return sessionController.getInstitution();
        }
        Department d = getBoardDepartment();
        return d == null ? null : d.getInstitution();
    }

    // Patient name, bill number and bill value are never shown without login.
    public boolean isBoardOptionOn(String key, boolean defaultValue) {
        if (!sessionController.isLogged()) {
            return false;
        }
        return configOptionApplicationController.getBooleanValueByKey(key, defaultValue);
    }

    public void fillSaleForCashierCalledBillsTokens(){
        // The no-login board reads its lists in getBoardCalledTokens().
        if (!isNoLoginBoard()) {
            currentTokensSaleForCashier = findSaleForCashierCalledTokens(getBoardDepartment());
        }
    }

    private List<Token> findSaleForCashierCalledTokens(Department department) {
        if (department == null) {
            return new ArrayList<>();
        }
        Map m = new HashMap();
        String j = "Select t "
                + " from Token t"
                + " where t.department=:dep"
                + " and t.bill.cancelled = false"
                + " and t.bill.retired = false"
                + " and t.bill.billTypeAtomic = :bta"
                + " and t.called=:cal "
                + " and t.tokenType=:ty"
                + " and t.completed=:com"
                + " and t.displayToken = true"
                + " and t.bill.createdAt >= :fd"
                + " and t.bill.createdAt < :td"
                + " and t.retired = false";
        
        Bill b = new Bill();
        b.getBillTypeAtomic();
        m.put("dep", department);
        m.put("bta", BillTypeAtomic.PHARMACY_RETAIL_SALE_PRE_TO_SETTLE_AT_CASHIER);
        m.put("cal", true); // Tokens that are called
        m.put("com", false); // Tokens that are not completed
        m.put("ty", TokenType.PHARMACY_TOKEN_SALE_FOR_CASHIER);
        // Only today's tokens: token numbers restart daily, and called but
        // never completed tokens from earlier days cluttered the TV.
        m.put("fd", startOfToday());
        m.put("td", startOfTomorrow());
        return findTokensForDisplay(j, m,
                "Pharmacy Sale for Cashier Token Display - Maximum Number of Called Tokens to Show (0 for All)", true);
    }
    
    public void fillInprogressSaleForCashierBillsTokens(){
        // The no-login board reads its lists in getBoardInprogressTokens().
        if (!isNoLoginBoard()) {
            inprogressTokensSaleForCashier = findSaleForCashierInprogressTokens(getBoardDepartment());
        }
    }

    private List<Token> findSaleForCashierInprogressTokens(Department department) {
        if (department == null) {
            return new ArrayList<>();
        }
        Map m = new HashMap();
        String j = "Select t "
                + " from Token t"
                + " where t.department=:dep"
                + " and t.bill.cancelled = false"
                + " and t.bill.retired = false"
                + " and t.bill.billTypeAtomic = :bta"
                + " and t.called=:cal "
                + " and t.tokenType=:ty"
                + " and t.inProgress=:prog "
                + " and t.completed=:com "
                + " and t.displayToken = true"
                + " and t.bill.createdAt >= :fd"
                + " and t.bill.createdAt < :td"
                + " and t.retired = false";
        
        Bill b = new Bill();
        b.getBillTypeAtomic();
        m.put("dep", department);
        m.put("bta", BillTypeAtomic.PHARMACY_RETAIL_SALE_PRE_TO_SETTLE_AT_CASHIER);
        m.put("cal", false); // Tokens that are called
        m.put("prog", true); // Tokens that are not in progress
        m.put("com", false); // Tokens that are not completed
        m.put("ty", TokenType.PHARMACY_TOKEN_SALE_FOR_CASHIER);
        // Only today's tokens: token numbers restart daily, and called but
        // never completed tokens from earlier days cluttered the TV.
        m.put("fd", startOfToday());
        m.put("td", startOfTomorrow());
        return findTokensForDisplay(j, m,
                "Pharmacy Sale for Cashier Token Display - Maximum Number of In-Progress Tokens to Show (0 for All)", false);
    }

    // Limit for the Sale for Cashier TV board. Today's tokens are read in id
    // order (exactly as before). With no limit (unset, 0 or negative) that list
    // is returned unchanged. With a limit:
    // - called list (byCalledAt = true): the tokens called MOST RECENTLY are kept
    //   (calledAt desc; a token with no calledAt counts as oldest, except one in
    //   payment (in progress), which counts as newest; id desc breaks ties), so
    //   a low-numbered token called late still reaches the TV and the token
    //   called longest ago drops off. The kept tokens are shown oldest call
    //   first, so the latest call is the last row.
    // - in-progress list (byCalledAt = false): marking a token in progress does
    //   not store a timestamp (calledAt is cleared, startedAt is not set), so the
    //   highest token ids (the newest bills) are kept, shown in id order.
    private List<Token> findTokensForDisplay(String jpql, Map m, String maxCountKey, boolean byCalledAt) {
        List<Token> all = tokenFacade.findByJpql(jpql + " order by t.id", m, TemporalType.DATE);
        Integer max = configOptionApplicationController.getIntegerValueByKey(maxCountKey, 0);
        if (all == null || max == null || max <= 0 || all.size() <= max) {
            return all;
        }
        if (!byCalledAt) {
            return new java.util.ArrayList<>(all.subList(all.size() - max, all.size()));
        }
        List<Token> kept = new java.util.ArrayList<>(all);
        // Oldest call first; the last 'max' are the most recent calls. A token whose
        // payment is being taken (in progress) has its calledAt cleared but is the
        // most current on the board, so it ranks newest and is never dropped before
        // an older call. Other tokens without calledAt rank oldest.
        kept.sort(java.util.Comparator
                .comparingInt((Token t) -> t.isInProgress() ? 2 : (t.getCalledAt() == null ? 0 : 1))
                .thenComparing(Token::getCalledAt, java.util.Comparator.nullsFirst(java.util.Comparator.<Date>naturalOrder()))
                .thenComparing(Token::getId, java.util.Comparator.nullsFirst(java.util.Comparator.<Long>naturalOrder())));
        return new java.util.ArrayList<>(kept.subList(kept.size() - max, kept.size()));
    }

    // Size/width options for the Sale for Cashier TV board: a blank, non-numeric
    // or non-positive stored value falls back to the default instead of
    // rendering "width: px" or invisible numbers.
    public int saleForCashierDisplaySize(String key, int defaultValue) {
        Integer v = configOptionApplicationController.getIntegerValueByKey(key, defaultValue);
        return (v == null || v <= 0) ? defaultValue : v;
    }

    public void fillPharmacyTokensCalled() {
        Map<String, Object> m = new HashMap<>();
        String j = "Select t "
                + " from Token t"
                + " where t.department=:dep"
                + " and t.tokenDate=:date "
                + " and t.called=:cal "
                + " and t.tokenType=:ty"
                + " and t.inProgress=:prog "
                + " and t.completed=:com"; // Add conditions to filter out tokens that are in progress or completed
        m.put("dep", sessionController.getDepartment());
        m.put("date", new Date());
        m.put("cal", true); // Tokens that are called
        m.put("prog", false); // Tokens that are not in progress
        m.put("com", false); // Tokens that are not completed
        m.put("ty", TokenType.PHARMACY_TOKEN);
        j += " order by t.id";
        currentTokens = tokenFacade.findByJpql(j, m, TemporalType.DATE);
    }

    public void fillPharmacyTokensCalledCounterWise() {
        Map<String, Object> m = new HashMap<>();
        String j = "Select t "
                + " from Token t"
                + " where t.department=:dep"
                + " and t.tokenDate=:date "
                + " and t.tokenType=:ty"
                + " and t.called=:cal "
                + " and t.inProgress=:prog "
                + " and t.completed=:com"; // Add conditions to filter out tokens that are in progress or completed
        if (selectedCounter != null) {
            j += " and t.counter =:ct";
            m.put("ct", selectedCounter);
        }
        m.put("dep", sessionController.getDepartment());
        m.put("date", new Date());
        m.put("cal", true); // Tokens that are called
        m.put("prog", false); // Tokens that are not in progress
        m.put("ty", TokenType.PHARMACY_TOKEN);
        m.put("com", false); // Tokens that are not completed
        j += " order by t.id";
        currentTokensCounterWise = tokenFacade.findByJpql(j, m, TemporalType.DATE);
    }
    
    public Token findPharmacyTokenSaleForCashier(Bill bill, TokenType tokenType) {
        if (bill == null) {
            return new Token();
        }
        String j = "Select t "
                + " from Token t"
                + " where t.bill=:bill"
                + " and t.tokenType=:ty"; // Add conditions to filter out tokens that are in progress or completed
        Map<String, Object> m = new HashMap<>();
        m.put("bill", bill);
        m.put("ty", tokenType);
        return tokenFacade.findFirstByJpql(j, m);
    }

    public Token findPharmacyTokens(Bill bill) {
        if (bill == null) {
            return new Token();
        }
        String j = "Select t "
                + " from Token t"
                + " where t.bill=:bill"
                + " and t.tokenType=:ty"; // Add conditions to filter out tokens that are in progress or completed
        Map<String, Object> m = new HashMap<>();
        m.put("bill", bill);
        m.put("ty", TokenType.PHARMACY_TOKEN);
        return tokenFacade.findFirstByJpql(j, m);
    }

    public Token findToken(Long id) {
        if (id == null) {
            return null;
        }
        String j = "Select t "
                + " from Token t "
                + " where t.id=:id"
                + " and t.tokenType=:ty";
        Map<String, Object> m = new HashMap<>();
        m.put("id", id);
        m.put("ty", TokenType.PHARMACY_TOKEN);
        Token st = tokenFacade.findFirstByJpql(j, m);
        return st;
    }

    public String navigateToNewPharmacyBillForCashier() {
        if (currentToken == null) {
            JsfUtil.addErrorMessage("No Token");
            return "";
        }
        // pharmacy_bill_retail_sale_for_cashier.xhtml is backed by PharmacySaleForCashierController.
        // Navigate first (it resets the bill), then hand over the token and its patient.
        String outcome = pharmacySaleForCashierController.navigateToPharmacyBillForCashier();
        pharmacySaleForCashierController.setPatient(currentToken.getPatient());
        pharmacySaleForCashierController.setPatientDetailsEditable(false);
        pharmacySaleForCashierController.setToken(currentToken);
        return outcome;
    }

    public String navigateToNewPharmacyRetailSale() {
        if (currentToken == null) {
            JsfUtil.addErrorMessage("No Token");
            return "";
        }
        // Navigate first (it resets the bill), then hand over the token and its patient.
        String outcome = pharmacySaleController.navigateToPharmacyRetailSale();
        if (outcome == null || !outcome.startsWith("/pharmacy/pharmacy_bill_retail_sale")) {
            return outcome;
        }
        pharmacySaleController.setPatient(currentToken.getPatient());
        pharmacySaleController.setPatientDetailsEditable(false);
        pharmacySaleController.setToken(currentToken);
        return outcome;
    }

    public String navigateToNewPharmacyBillForCashierWholeSale() {
        if (currentToken == null) {
            JsfUtil.addErrorMessage("No Token");
            return "";
        }

        pharmacySaleController.resetAll();
        pharmacySaleController.setPatient(currentToken.getPatient());
        pharmacySaleController.setToken(currentToken);
        return pharmacySaleController.navigateToPharmacyBillForCashierWholeSale();
    }
    
    public String navigateToSaleForCashier() {
        if (currentToken == null) {
            JsfUtil.addErrorMessage("No Token");
            return "";
        }
        if (currentToken.getBill() == null) {
            JsfUtil.addErrorMessage("No Bill");
            return "";
        }
        if (currentToken.getBill().getBillType() == null) {
            JsfUtil.addErrorMessage("No Bill Type");
            return "";
        }

        if (!currentToken.getBill().getBillType().equals(BillType.PharmacyPre)) {
            JsfUtil.addErrorMessage("Wrong Bill Type");
            return "";
        }
        Bill tmp = billFacade.find(currentToken.getBill().getId());
        if (tmp.getBillItems() == null) {
            tmp.setBillItems(loadPharmacyBillItems(tmp));
        }

        pharmacyPreSettleController.setPreBill(tmp);
        pharmacyPreSettleController.setBillPreview(false);
        pharmacyPreSettleController.setToken(currentToken);
        pharmacySaleController.setBillSettlingStarted(false);
        tmp.setComments("Editing pharmacy token bill");
        if (!pharmacyBillSearch.pharmacyRetailCancelBillWithStock(tmp)) {
            return "";
        }
        pharmacySaleController.resetAll();
        pharmacySaleController.setPatient(currentToken.getPatient());
        pharmacySaleController.setPreBill((PreBill) tmp);
        currentToken.getBill().setCancelled(true);
        return "/pharmacy/pharmacy_bill_retail_sale_for_cashier";

    }

    public String navigateToSaleForCashierToEditBillWithToken(Token token) {
        if (token == null) {
            JsfUtil.addErrorMessage("No Token");
            return "";
        }
        if (token.getBill() == null) {
            JsfUtil.addErrorMessage("No Bill");
            return "";
        }
        if (token.getBill().getBillType() == null) {
            JsfUtil.addErrorMessage("No Bill Type");
            return "";
        }

        if (!token.getBill().getBillType().equals(BillType.PharmacyPre)) {
            JsfUtil.addErrorMessage("Wrong Bill Type");
            return "";
        }
        Bill tmp = billFacade.find(token.getBill().getId());
        if (tmp.getBillItems() == null) {
            tmp.setBillItems(loadPharmacyBillItems(tmp));
        }

        pharmacyPreSettleController.setPreBill(tmp);
        pharmacyPreSettleController.setBillPreview(false);
        pharmacyPreSettleController.setToken(token);
        pharmacySaleController.setBillSettlingStarted(false);
        tmp.setComments("Editing pharmacy token bill");
        if (!pharmacyBillSearch.pharmacyRetailCancelBillWithStock(tmp)) {
            return "";
        }
        pharmacySaleController.resetAll();
        pharmacySaleController.setPatient(token.getPatient());
        pharmacySaleController.setPreBill((PreBill) tmp);
        token.getBill().setCancelled(true);
        return "/pharmacy/pharmacy_bill_retail_sale_for_cashier?faces-redirect=true";

    }

    public String navigateToSettlePharmacyPreBill() {
        if (currentToken == null) {
            JsfUtil.addErrorMessage("No Token");
            return "";
        }
        if (currentToken.getBill() == null) {
            JsfUtil.addErrorMessage("No Bill");
            return "";
        }
        if (currentToken.getBill().getBillType() == null) {
            JsfUtil.addErrorMessage("No Bill Type");
            return "";
        }
        if (!currentToken.getBill().getBillType().equals(BillType.PharmacyPre)) {
            JsfUtil.addErrorMessage("Wrong Bill Type");
            return "";
        }
        pharmacyPreSettleController.setPreBill(currentToken.getBill());
        pharmacyPreSettleController.setBillPreview(false);
        pharmacyPreSettleController.setToken(currentToken);
        pharmacyPreSettleController.setBillSettlingStarted(false);
        return "/pharmacy/pharmacy_bill_pre_settle";
    }

    public List<BillItem> loadPharmacyBillItems(Bill bill) {
        Map m = new HashMap();
        String jpql = "select bi from BillItem bi"
                + " where bi.retired=:ret "
                + " and bi.bill=:b";
        m.put("b", bill);
        m.put("ret", false);
        return billItemFacade.findByJpql(jpql, m);

    }

    public String settlePharmacyToken() {
        if (currentToken == null) {
            JsfUtil.addErrorMessage("No token");
            return "";
        }
        if (currentToken.getTokenType() == null) {
            JsfUtil.addErrorMessage("Wrong Token");
            return "";
        }
//        if (getPatient().getId() == null) {
//            JsfUtil.addErrorMessage("Please select a patient");
//            return "";
        if (getPatient().getPerson().getName() == null) {
            JsfUtil.addErrorMessage("Please select a patient");
            return "";
        } else if (getPatient().getPerson().getName().trim().equals("")) {
            JsfUtil.addErrorMessage("Please select a patient");
            return "";
        } else {
            if (!patientController.save(patient)) {
                return "";
            }
            currentToken.setPatient(getPatient());
        }
        if (currentToken.getToDepartment() == null) {
            currentToken.setToDepartment(sessionController.getDepartment());
        }
        if (currentToken.getToInstitution() == null) {
            currentToken.setToInstitution(sessionController.getInstitution());
        }
        tokenFacade.create(currentToken);
        currentToken.setTokenNumber(billNumberGenerator.generateDailyTokenNumber(currentToken.getFromDepartment(), null, null, TokenType.PHARMACY_TOKEN));
        currentToken.setCounter(counter);
        currentToken.setTokenDate(new Date());
        currentToken.setTokenAt(new Date());
        tokenFacade.edit(currentToken);
        return "/token/pharmacy_token_print";
    }

    public void listTokens() {

    }

    public void save(Token st) {
        if (st == null) {
            return;
        }
        if (st.getId() == null) {
            st.setCreatedAt(new Date());
            st.setCreatedBy(sessionController.getLoggedUser());
            tokenFacade.create(st);
        } else {
            tokenFacade.edit(st);
        }
    }

    public void callToken() {
        if (currentToken == null) {
            JsfUtil.addErrorMessage("No token selected");
            return;
        }
        currentToken.setCalled(true);
        currentToken.setCalledAt(new Date());
        tokenFacade.edit(currentToken);
    }

    public String getTokenStatus(Token token) {
        if (token.isRetired()) {
            return "Retired";
        } else if (token.isCompleted()) {
            return "Completed";
        } else if (token.isInProgress()) {
            return "In Progress";
        } else if (token.isCalled()) {
            return "Called";
        } else {
            return "Pending";
        }
    }

    public void toggleCalledStatus() {
        if (currentToken == null) {
            JsfUtil.addErrorMessage("No token selected");
            return;
        }
        currentToken.setCalled(!currentToken.isCalled());
        currentToken.setCalledAt(currentToken.isCalled() ? new Date() : null);
        tokenFacade.edit(currentToken);
    }

    public void toggleCompletedStatus() {
        if (currentToken == null) {
            JsfUtil.addErrorMessage("No token selected");
            return;
        }
        currentToken.setCompleted(!currentToken.isCompleted());
        Date now = new Date();
        currentToken.setCompletedAt(currentToken.isCompleted() ? now : null);
        currentToken.setStartedAt(currentToken.isCompleted() ? (currentToken.getStartedAt() == null ? now : currentToken.getStartedAt()) : null);
        tokenFacade.edit(currentToken);
    }

    public void toggleCompletedStatusAndRefreshPharmacyTokens() {
        toggleCompletedStatus();
        fillPharmacyTokens();
    }

    public void fetchNextToken() {

    }

    public void fetchPreviousToken() {

    }

    public void searchToken() {

    }

    // <editor-fold defaultstate="collapsed" desc="Getters and Setters">
    // </editor-fold>
    public Token getCurrentToken() {
        return currentToken;
    }

    public void setCurrentToken(Token currentToken) {
        this.currentToken = currentToken;
    }

    public Token getRemoveingToken() {
        return removeingToken;
    }

    public void setRemoveingToken(Token removeingToken) {
        this.removeingToken = removeingToken;
    }

    public List<Token> getCurrentTokens() {
        return currentTokens;
    }

    public void setCurrentTokens(List<Token> currentTokens) {
        this.currentTokens = currentTokens;
    }

    public Department getDepartment() {
        return department;
    }

    public void setDepartment(Department department) {
        this.department = department;
    }

    public Institution getInstitution() {
        return institution;
    }

    public void setInstitution(Institution institution) {
        this.institution = institution;
    }

    public Department getCounter() {
        return counter;
    }

    public void setCounter(Department counter) {
        this.counter = counter;
    }

    @Override
    public Patient getPatient() {
        if (patient == null) {
            patient = new Patient();
            Person p = new Person();
            patientDetailsEditable = true;

            patient.setPerson(p);
        }
        return patient;
    }

    @Override
    public void setPatient(Patient patient) {
        this.patient = patient;
    }

    @Override
    public boolean isPatientDetailsEditable() {
        return patientDetailsEditable;
    }

    @Override
    public void setPatientDetailsEditable(boolean patientDetailsEditable) {
        this.patientDetailsEditable = patientDetailsEditable;
    }

    @Override
    public void toggalePatientEditable() {
        patientDetailsEditable = !patientDetailsEditable;
    }

    public Department getSelectedCounter() {
        return selectedCounter;
    }

    public void setSelectedCounter(Department selectedCounter) {
        this.selectedCounter = selectedCounter;
    }

    public List<Token> getCurrentTokensCounterWise() {
        return currentTokensCounterWise;
    }

    public void setCurrentTokensCounterWise(List<Token> currentTokensCounterWise) {
        this.currentTokensCounterWise = currentTokensCounterWise;
    }

    @Override
    public PaymentMethod getPaymentMethod() {
        return paymentMethod;
    }

    @Override
    public void setPaymentMethod(PaymentMethod paymentMethod) {
        this.paymentMethod = paymentMethod;
    }

    @Override
    public void listnerForPaymentMethodChange() {
        // ToDo: Add Logic
    }

    public List<Token> getInprogressTokensSaleForCashier() {
        return inprogressTokensSaleForCashier;
    }

    public void setInprogressTokensSaleForCashier(List<Token> inprogressTokensSaleForCashier) {
        this.inprogressTokensSaleForCashier = inprogressTokensSaleForCashier;
    }

    public List<Token> getCurrentTokensSaleForCashier() {
        return currentTokensSaleForCashier;
    }

    public void setCurrentTokensSaleForCashier(List<Token> currentTokensSaleForCashier) {
        this.currentTokensSaleForCashier = currentTokensSaleForCashier;
    }

}
