package com.divudi.service.channel;

import com.divudi.core.entity.channel.SessionInstance;
import com.divudi.core.facade.BillSessionFacade;
import com.divudi.core.facade.SessionInstanceFacade;
import java.util.Date;
import javax.ejb.EJB;
import javax.ejb.Stateless;

/**
 * Saves a session instance and the time copied into its active bookings in one transaction (#27051).
 */
@Stateless
public class SessionInstanceTimeService {

    @EJB
    private SessionInstanceFacade sessionInstanceFacade;
    @EJB
    private BillSessionFacade billSessionFacade;

    /**
     * Sets the session time from the starting time (the template start when the starting time is
     * cleared), saves the session instance, and sets the time of its active bookings. Both writes
     * commit together; on failure both roll back.
     *
     * @throws SessionInstanceTimeException when a write fails
     */
    public void saveSessionAndSyncBookingTimes(SessionInstance si) {
        if (si == null) {
            return;
        }
        try {
            if (si.getStartingTime() != null) {
                si.setSessionTime(si.getStartingTime());
            } else {
                Date templateStart = si.getOriginatingSession() == null ? null : si.getOriginatingSession().getStartingTime();
                si.setSessionTime(templateStart);
            }
            boolean isNew = si.getId() == null;
            if (isNew) {
                sessionInstanceFacade.create(si);
            } else {
                sessionInstanceFacade.edit(si);
                billSessionFacade.updateSessionTimeOfActiveBookings(si);
            }
        } catch (RuntimeException e) {
            throw new SessionInstanceTimeException("The session time could not be saved.", e);
        }
    }

    /**
     * Sets the time of the active bookings only, for a retry when nothing else changed.
     */
    public void syncBookingTimes(SessionInstance si) {
        if (si == null) {
            return;
        }
        try {
            billSessionFacade.updateSessionTimeOfActiveBookings(si);
        } catch (RuntimeException e) {
            throw new SessionInstanceTimeException("The session time could not be saved.", e);
        }
    }
}
