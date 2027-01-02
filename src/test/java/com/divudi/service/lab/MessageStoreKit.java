package com.divudi.service.lab;

import com.divudi.core.data.lab.AnalyzerMessageStatus;
import com.divudi.core.entity.lab.AnalyzerMessage;
import com.divudi.core.entity.lab.DepartmentMachine;
import com.divudi.core.entity.lab.Machine;
import com.divudi.core.facade.AnalyzerMessageFacade;
import com.divudi.core.facade.DepartmentMachineFacade;
import com.divudi.core.facade.MachineFacade;
import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Map;
import javax.persistence.TemporalType;

/**
 * The real message service and recorder over an in-memory facade, for tests.
 * The facade can be told to fail, to test that a failing message save never
 * changes a result or an answer.
 */
public final class MessageStoreKit {

    public final List<AnalyzerMessage> rows = new ArrayList<>();
    public boolean failCreate;
    public boolean failEdit;
    public boolean failCreateWithBody;
    public boolean failSearch;
    public boolean failEarlierRead;
    public int createCalls;
    /** Thrown by create when set (instead of the default fault). */
    public RuntimeException createFault;
    public int clearCalls;
    public final DepartmentMachine departmentMachine = new DepartmentMachine();
    public final Machine machine = new Machine();
    public long resendWindow = 10L;
    private long nextId = 1;

    public final AnalyzerMessageFacade facade = new AnalyzerMessageFacade() {
        @Override
        public void create(AnalyzerMessage entity) {
            createCalls++;
            if (createFault != null) {
                throw createFault;
            }
            if (failCreateWithBody && entity.getMessage() != null) {
                // a data error: SQL state 22001, error 1406
                throw new RuntimeException(new java.sql.SQLException("Data too long", "22001", 1406));
            }
            if (failCreate) {
                throw new IllegalStateException("table is not there");
            }
            entity.setId(nextId++);
            rows.add(entity);
        }

        @Override
        public void flush() {
        }

        @Override
        public AnalyzerMessage find(Object id) {
            for (AnalyzerMessage m : rows) {
                if (m.getId().equals(id)) {
                    return m;
                }
            }
            return null;
        }

        @Override
        public void edit(AnalyzerMessage entity) {
            if (failEdit) {
                throw new IllegalStateException("cannot write");
            }
        }

        @Override
        public AnalyzerMessage findInNewTransaction(Long id) {
            if (failEarlierRead) {
                throw new IllegalStateException("read failed");
            }
            return find(id);
        }

        @Override
        public Long findEarlierId(String jpql, Map<String, Object> p) {
            if (failSearch) {
                throw new IllegalStateException("search failed");
            }
            AnalyzerMessage e = search(p);
            if (e == null) {
                return null;
            }
            return e.getStatus() == AnalyzerMessageStatus.DUPLICATE && e.getDuplicateOf() != null
                    ? e.getDuplicateOf().getId() : e.getId();
        }

        private AnalyzerMessage search(Map<String, Object> p) {
            for (AnalyzerMessage m : rows) {
                if (!p.get("h").equals(m.getContentHash()) || !p.get("e").equals(m.getEndpoint())
                        || !p.get("u").equals(m.getWebUser())
                        || !((List<?>) p.get("st")).contains(m.getStatus())) {
                    continue;
                }
                if (p.containsKey("a") ? !p.get("a").equals(m.getAnalyzerText()) : m.getAnalyzerText() != null) {
                    continue;
                }
                if (p.containsKey("since") && (m.getReceivedAt() == null || m.getReceivedAt().before((Date) p.get("since")))) {
                    continue;
                }
                return m;
            }
            return null;
        }

        @Override
        public int clearBodiesBefore(Date cutoff, int limit) {
            clearCalls++;
            int n = 0;
            for (AnalyzerMessage m : rows) {
                if (n < limit && m.getReceivedAt() != null && m.getReceivedAt().before(cutoff) && m.getBodyClearedAt() == null) {
                    m.setMessage(null);
                    m.setBodyClearedAt(new Date());
                    n++;
                }
            }
            return n;
        }
    };

    public final AnalyzerMessageService service = new AnalyzerMessageService() {
        @Override
        protected long resendWindowMinutes() {
            return resendWindow;
        }
    };
    public final AnalyzerMessageRecorder recorder = new AnalyzerMessageRecorder();

    public MessageStoreKit() {
        departmentMachine.setId(9L);
        machine.setId(7L);
        machine.setName("Sysmex XN");
        set(service, "analyzerMessageFacade", facade);
        set(service, "departmentMachineFacade", new DepartmentMachineFacade() {
            @Override
            public DepartmentMachine find(Object id) {
                return Long.valueOf(9L).equals(id) || Long.valueOf(10L).equals(id) ? departmentMachine : null;
            }
        });
        set(service, "machineFacade", new MachineFacade() {
            @Override
            public Machine find(Object id) {
                return Long.valueOf(7L).equals(id) ? machine : null;
            }
        });
        set(recorder, "analyzerMessageService", service);
    }

    public AnalyzerMessage only() {
        if (rows.size() != 1) {
            throw new AssertionError("expected one row, found " + rows.size());
        }
        return rows.get(0);
    }

    public AnalyzerMessageStatus statusOf(int index) {
        return rows.get(index).getStatus();
    }

    public static void set(Object target, String name, Object value) {
        Class<?> c = target.getClass();
        while (c != null) {
            try {
                Field f = c.getDeclaredField(name);
                f.setAccessible(true);
                f.set(target, value);
                return;
            } catch (NoSuchFieldException e) {
                c = c.getSuperclass();
            } catch (IllegalAccessException e) {
                throw new IllegalStateException(e);
            }
        }
        throw new IllegalArgumentException("No field " + name);
    }
}
