package com.divudi.core.util;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.function.Function;

/**
 * Child collections for a merge that must not delete rows (#23810). A merge of a
 * parent with orphan removal deletes each saved child that the page's copy does
 * not hold.
 */
public final class ChildRows {

    private ChildRows() {
    }

    /**
     * @return the page's children, then each saved child that the page does not
     * hold
     */
    public static <T> List<T> keepSaved(List<T> page, List<T> saved, Function<T, Long> id) {
        List<T> all = new ArrayList<>();
        Set<Long> ids = new HashSet<>();
        if (page != null) {
            for (T child : page) {
                all.add(child);
                if (id.apply(child) != null) {
                    ids.add(id.apply(child));
                }
            }
        }
        if (saved != null) {
            for (T child : saved) {
                Long childId = id.apply(child);
                if (childId == null ? all.stream().noneMatch(c -> c == child) : ids.add(childId)) {
                    all.add(child);
                }
            }
        }
        return all;
    }
}
