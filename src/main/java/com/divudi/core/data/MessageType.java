/*
 * Open Hospital Management Information System
 * Dr M H B Ariyaratne
 * buddhika.ari@gmail.com
 */
package com.divudi.core.data;

/**
 * @author ruhunu
 */
public enum MessageType {

    LabReport,
    OpdBillSettle,
    Marketing,
    BillCancellationInformationMail,
    BillReturnInfromationMail,
    ChannelBooking,
    ChannelDoctorArrival,
    ChannelCancellation,
    ChannelCompletion,
    ChannelNoShow,
    ChannelDoctorPayment,
    ChannelCustom,
    ChannelPatientFeedback,
    ChannelPatientReschedule,
    ChannelReminder,
    ChannelBookingCancellation,
    ChannelTimeDateChange,
    ChannelDoctorReminder,
    ChannelStatusUpdate,
    DoctorPayment,
    BulkPatientSms,
    BulkNumberSms,
    ConfirmationEmail,
    CustomSMS,
    @Deprecated
    OTP,
    PatientPortalOTP,
    PatientPortal_Link,
    InpatientDocumentUpload,
    InpatientFilledForm,
    InpatientClinicalDocument,
    ClientPortalRegistrationOTP,
    ClientPortalPasswordResetOTP,
    ClientPortalEmailRegistrationOTP,
    InwardFinalBillEmail,
    InpatientComposedEmail,
    UserNotification,
    PurchaseOrderSms,
    StaffTwoFactorOTP,
    LoyaltyRedeemCode
}
