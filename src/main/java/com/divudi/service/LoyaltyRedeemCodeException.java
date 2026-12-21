package com.divudi.service;

import javax.ejb.ApplicationException;

/**
 * Business error from the Patient Points SMS code service, thrown only when the
 * request is refused before anything is saved (no mobile number, patient locked,
 * feature off). It rolls back the transaction and keeps its own message for the
 * cashier. A wrong code is not thrown: it is saved as an attempt and returned in
 * the result, so the count of wrong entries is never rolled back.
 */
@ApplicationException(rollback = true)
public class LoyaltyRedeemCodeException extends RuntimeException {

    private static final long serialVersionUID = 1L;

    public LoyaltyRedeemCodeException(String message) {
        super(message);
    }
}
