/*
 * Author
 * Dr. M H B Ariyaratne, MO(Health Information), email : buddhika.ari@gmail.com
 */
package com.divudi.core.facade;

import com.divudi.core.entity.Person;
import com.divudi.service.PatientMobileChangeGuard;
import javax.ejb.EJB;
import javax.ejb.Stateless;
import javax.persistence.EntityManager;
import javax.persistence.PersistenceContext;

/**
 *
 * @author Dr. M H B Ariyaratne <buddhika.ari at gmail.com>
 */
@Stateless
public class PersonFacade extends AbstractFacade<Person> {
    @PersistenceContext(unitName = "hmisPU")
    private EntityManager em;

    @Override
    protected EntityManager getEntityManager() {
        if(em == null){}return em;
    }

    public PersonFacade() {
        super(Person.class);
    }

    // Mobile number guard for patients with loyalty points (#25848). Every save path of the entity passes here.
    @EJB
    private PatientMobileChangeGuard mobileChangeGuard;

    @Override
    public void edit(Person entity) {
        PatientMobileChangeGuard.Pending pending = mobileChangeGuard.beforeSave(entity);
        super.edit(entity);
        mobileChangeGuard.afterSave(pending);
    }

    @Override
    public void editAndFlush(Person entity) {
        PatientMobileChangeGuard.Pending pending = mobileChangeGuard.beforeSave(entity);
        super.editAndFlush(entity);
        mobileChangeGuard.afterSave(pending);
    }

    @Override
    public void editAndCommit(Person entity) {
        PatientMobileChangeGuard.Pending pending = mobileChangeGuard.beforeSave(entity);
        super.editAndCommit(entity);
        mobileChangeGuard.afterSave(pending);
    }

}
