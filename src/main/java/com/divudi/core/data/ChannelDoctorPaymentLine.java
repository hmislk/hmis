package com.divudi.core.data;

import java.io.Serializable;
import java.util.Date;

/**
 * One line of a channel doctor payment bill, for the Cashier Detail report:
 * the booking that the payment covered and the amount paid for it. A line
 * of a cancellation bill has a minus amount.
 */
public class ChannelDoctorPaymentLine implements Serializable {

    private static final long serialVersionUID = 1L;

    private String bookingBillNo;
    private String sessionName;
    private Date sessionDate;
    private Integer appointmentNo;
    private String patientName;
    private String feeName;
    private double paidValue;

    public ChannelDoctorPaymentLine() {
    }

    public String getBookingBillNo() {
        return bookingBillNo;
    }

    public void setBookingBillNo(String bookingBillNo) {
        this.bookingBillNo = bookingBillNo;
    }

    public String getSessionName() {
        return sessionName;
    }

    public void setSessionName(String sessionName) {
        this.sessionName = sessionName;
    }

    public Date getSessionDate() {
        return sessionDate;
    }

    public void setSessionDate(Date sessionDate) {
        this.sessionDate = sessionDate;
    }

    public Integer getAppointmentNo() {
        return appointmentNo;
    }

    public void setAppointmentNo(Integer appointmentNo) {
        this.appointmentNo = appointmentNo;
    }

    public String getPatientName() {
        return patientName;
    }

    public void setPatientName(String patientName) {
        this.patientName = patientName;
    }

    public String getFeeName() {
        return feeName;
    }

    public void setFeeName(String feeName) {
        this.feeName = feeName;
    }

    public double getPaidValue() {
        return paidValue;
    }

    public void setPaidValue(double paidValue) {
        this.paidValue = paidValue;
    }
}
