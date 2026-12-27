package com.divudi.core.data;

/**
 * What a one-time code was issued for. A code issued for one purpose never
 * validates for another.
 *
 * @author H.K. Damith Deshan | hkddrajapaksha@gmail.com
 */
public enum OtpPurpose {
    /** Second step of a staff login (alternative to the authenticator app) */
    STAFF_LOGIN_2FA,
    /** Confirms that a staff user owns the mobile number used for SMS login codes */
    STAFF_MOBILE_VERIFICATION,
    /** Proves a staff user holds the staff-record mobile before an authenticator app is linked */
    STAFF_AUTHENTICATOR_SETUP,
    /** Sent to a patient; the patient gives it to the cashier before Patient Points are spent (#25848) */
    LOYALTY_REDEEM
}
