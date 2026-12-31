package com.divudi.core.facade;

import com.divudi.core.entity.web.DesignComponentDepartment;
import javax.ejb.Stateless;
import javax.persistence.EntityManager;
import javax.persistence.PersistenceContext;

@Stateless
public class DesignComponentDepartmentFacade extends AbstractFacade<DesignComponentDepartment> {

    @PersistenceContext(unitName = "hmisPU")
    private EntityManager em;

    @Override
    protected EntityManager getEntityManager() {
        return em;
    }

    public DesignComponentDepartmentFacade() {
        super(DesignComponentDepartment.class);
    }
}
