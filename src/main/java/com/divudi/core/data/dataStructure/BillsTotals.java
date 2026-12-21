/*
 * Dr M H B Ariyaratne
 * buddhika.ari@gmail.com
 */
package com.divudi.core.data.dataStructure;

import com.divudi.core.data.PaymentMethod;
import com.divudi.core.entity.Bill;
import com.divudi.core.entity.BillItem;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 *
 * @author safrin
 */
public class BillsTotals {
    private String name;
    private List<Bill> bills;
    private List<BillItem> billItems;
    private double cash;
    private double credit;
    private double card;
    private double cheque;
    private double expense;
    private double grnNetTotalWithExpenses;
    private double slip;
    private double agent;
    double saleCash;
    double saleCredit;
    private boolean bold;
    // Amount per method column of a bill that has no single method, by bill id (#26378)
    private final Map<Long, Map<String, Double>> splitByBill = new HashMap<>();
    //private BillType billType;

    public List<Bill> getBills() {
        return bills;
    }

    public void setBills(List<Bill> bills) {
        this.bills = bills;
       // calTot();
    }

    private void calTot() {
        cash = credit = card = cheque = slip = agent = 0.0;
        for (Bill b : bills) {
            if (null != b.getPaymentMethod()) switch (b.getPaymentMethod()) {
                case Cash:
                    setCash(getCash() + b.getNetTotal());
                    break;
                case Credit:
                    setCredit(getCredit() + b.getNetTotal());
                    break;
                case Card:
                    setCard(getCard() + b.getNetTotal());
                    break;
                case Cheque:
                    setCheque(getCheque() + b.getNetTotal());
                    break;
                case Slip:
                    setSlip(getSlip() + b.getNetTotal());
                    break;
                case Agent:
                    setSlip(getAgent() + b.getNetTotal());
                    break;
                default:
                    break;
            }

        }

    }

//    private double getTotal(BillType billType){
//        String sql="";
//        HashMap hm=new HashMap();
//        hm.put("btp", billType);
//
//    }

    public double getCash() {
        return cash;
    }

    public void setCash(double cash) {
        this.cash = cash;
    }

    public double getCredit() {
        return credit;
    }

    public void setCredit(double credit) {
        this.credit = credit;
    }

    public double getCard() {
        return card;
    }

    public void setCard(double card) {
        this.card = card;
    }

    public double getCheque() {
        return cheque;
    }

    public void setCheque(double cheque) {
        this.cheque = cheque;
    }

    public double getSlip() {
        return slip;
    }

    public void setSlip(double slip) {
        this.slip = slip;
    }



    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public boolean isBold() {
        return bold;
    }

    public boolean getBold(){
        return bold;
    }

    public void setBold(boolean bold) {
        this.bold = bold;
    }

    public double getExpense() {
        return expense;
    }

    public void setExpense(double expense) {
        this.expense = expense;
    }

    public double getGrnNetTotalWithExpenses() {
        return grnNetTotalWithExpenses;
    }

    public void setGrnNetTotalWithExpenses(double grnNetTotalWithExpenses) {
        this.grnNetTotalWithExpenses = grnNetTotalWithExpenses;
    }

    public double getAgent() {
        return agent;
    }

    public void setAgent(double agent) {
        this.agent = agent;
    }

    public double getSaleCash() {
        return saleCash;
    }

    public void setSaleCash(double saleCash) {
        this.saleCash = saleCash;
    }

    public double getSaleCredit() {
        return saleCredit;
    }

    public void setSaleCredit(double saleCredit) {
        this.saleCredit = saleCredit;
    }

    /**
     * The report column a payment method adds to, or null for a method with no column.
     */
    public static String columnOf(PaymentMethod pm) {
        if (pm == null) {
            return null;
        }
        switch (pm) {
            case Cash:
                return "Cash";
            case Card:
                return "Card";
            case Cheque:
                return "Cheque";
            case Slip:
                return "Slip";
            case Credit:
            case Agent:
                return "Credit";
            default:
                return null;
        }
    }

    /**
     * Adds a Payment row of a bill that has no single method (Multiple Payment
     * Methods) to its method column and to the column total.
     */
    public void addSplit(Long billId, PaymentMethod pm, double value) {
        String column = columnOf(pm);
        if (billId == null || column == null) {
            return;
        }
        splitByBill.computeIfAbsent(billId, k -> new HashMap<>()).merge(column, value, Double::sum);
        switch (column) {
            case "Cash":
                cash += value;
                break;
            case "Card":
                card += value;
                break;
            case "Cheque":
                cheque += value;
                break;
            case "Slip":
                slip += value;
                break;
            default:
                credit += value;
                break;
        }
    }

    /**
     * The amount of the bill in the method column ("Cash", "Credit", "Card",
     * "Cheque", "Slip"); 0 for a bill with a single method.
     */
    public double splitValue(Bill bill, String column) {
        if (bill == null || bill.getId() == null) {
            return 0.0;
        }
        Map<String, Double> columns = splitByBill.get(bill.getId());
        if (columns == null) {
            return 0.0;
        }
        Double v = columns.get(column);
        return v == null ? 0.0 : v;
    }

    public List<BillItem> getBillItems() {
        return billItems;
    }

    public void setBillItems(List<BillItem> billItems) {
        this.billItems = billItems;
    }

}
