/*
* Dr M H B Ariyaratne
* buddhika.ari@gmail.com
*/
package com.divudi.core.facade;


import com.divudi.core.entity.Department;
import com.divudi.core.entity.WebUser;
import com.divudi.core.entity.lab.DepartmentMachine;
import com.divudi.core.entity.lab.Machine;
import java.util.Date;
import java.util.List;
import javax.ejb.Stateless;
import javax.persistence.LockModeType;
import javax.persistence.EntityManager;
import javax.persistence.PersistenceContext;

/**
 *
 * @author Buddhika
 */
@Stateless
public class DepartmentMachineFacade extends AbstractFacade<DepartmentMachine> {
    @PersistenceContext(unitName = "hmisPU")
    private EntityManager em;

    @Override
    protected EntityManager getEntityManager() {
        if(em == null){}return em;
    }

    public DepartmentMachineFacade() {
        super(DepartmentMachine.class);
    }

    /**
     * Finds the oldest active department analyzer of a department and a
     * machine, and the parameters are "dep" and "ma".
     */
    public static final String FIND_BY_DEPARTMENT_AND_MACHINE_JPQL
            = "select dm from DepartmentMachine dm "
            + " where dm.retired=false "
            + " and dm.department=:dep "
            + " and dm.machine=:ma "
            + " order by dm.id";

    /**
     * Finds the department analyzer of a department and a machine. When there
     * is none and create is true, it makes one. The machine row is locked
     * before the search and until the end of this transaction, so two calls at
     * the same moment for one machine make one row only. When the machine has
     * no id, nothing can be locked and nothing is created.
     */
    public DepartmentMachine findOrCreate(Department department, Machine machine, WebUser creater, boolean create) {
        if (department == null || machine == null) {
            return null;
        }
        if (create && machine.getId() != null) {
            getEntityManager().find(Machine.class, machine.getId(), LockModeType.PESSIMISTIC_WRITE);
        }
        List<DepartmentMachine> found = getEntityManager()
                .createQuery(FIND_BY_DEPARTMENT_AND_MACHINE_JPQL, DepartmentMachine.class)
                .setParameter("dep", department)
                .setParameter("ma", machine)
                .setMaxResults(1)
                .getResultList();
        if (!found.isEmpty()) {
            return found.get(0);
        }
        if (!create || machine.getId() == null) {
            return null;
        }
        DepartmentMachine dm = new DepartmentMachine(department, machine);
        dm.setName(machine.getName());
        dm.setCreatedAt(new Date());
        dm.setCreater(creater);
        create(dm);
        return dm;
    }

}
