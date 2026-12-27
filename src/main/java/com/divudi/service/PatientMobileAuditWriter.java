package com.divudi.service;

import com.divudi.core.entity.AuditEvent;
import com.divudi.core.facade.AuditEventFacade;
import javax.ejb.EJB;
import javax.ejb.Stateless;
import javax.ejb.TransactionAttribute;
import javax.ejb.TransactionAttributeType;

/**
 * Writes one audit event in its own transaction, so the row stays when the
 * calling transaction rolls back, and a failed write never aborts the caller's save.
 */
@Stateless
public class PatientMobileAuditWriter {

    @EJB
    private AuditEventFacade auditEventFacade;

    @TransactionAttribute(TransactionAttributeType.REQUIRES_NEW)
    public void write(AuditEvent audit) {
        auditEventFacade.create(audit);
    }
}
