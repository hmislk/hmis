package com.divudi.bean.lab;

import java.io.Serializable;
import java.util.Map;
import java.util.UUID;
import java.util.function.Supplier;
import javax.faces.context.FacesContext;

/**
 * What one request does with one window of the control pages.
 *
 * The record of an open window is in the session, so the tabs of one session
 * share it. Each window posts the key of its record before its other values.
 * From then on the request keeps its own window: the record with that key, or an
 * empty one when a newer tab opened a different record. So a different tab
 * cannot change what this request saves, also when both run at the same time,
 * and a refused request does not touch the record of the newer tab.
 *
 * @author Dr M H B Ariyaratne, buddhika.ari@gmail.com
 */
final class WindowRequest<W extends WindowRequest.Window> {

    private static final String NO_KEY = "none";

    /**
     * A record that a window has open. It is one object in the session, so a
     * request gets the record, its state and its key together. Each opening has
     * its own key, so two tabs never put their values into one record.
     */
    abstract static class Window implements Serializable {

        private static final long serialVersionUID = 1L;

        final String key = UUID.randomUUID().toString();
    }

    // The end of the client ID of the hidden field that holds the key of the window
    private String keyField;
    // Makes the window that a request gets when its record is not the open one
    private Supplier<W> empty;
    // The window does not change after the first read, unless this request changes it.
    private boolean read;
    private boolean ownWindow;
    private boolean refused;
    private W window;
    private String error;
    private String text;

    private WindowRequest() {
    }

    /**
     * @param name the name of the window
     * @param keyField the ID of the hidden field of the page that holds the key
     * of the window. The page posts it with the other values of the window.
     * @param empty makes the window that takes the values of a request whose
     * record is not the open one. It has nothing from the open record.
     */
    @SuppressWarnings("unchecked")
    static <W extends Window> WindowRequest<W> of(String name, String keyField, Supplier<W> empty) {
        Map<String, Object> request = FacesContext.getCurrentInstance().getExternalContext().getRequestMap();
        String key = WindowRequest.class.getName() + "." + name;
        WindowRequest<W> w = (WindowRequest<W>) request.get(key);
        if (w == null) {
            w = new WindowRequest<>();
            w.keyField = keyField;
            w.empty = empty;
            request.put(key, w);
        }
        return w;
    }

    /**
     * The window posts its key.
     *
     * @param inSession the open window in the session, or null
     */
    void post(String postedKey, W inSession) {
        read = true;
        ownWindow = true;
        refused = inSession == null || !inSession.key.equals(postedKey);
        window = inSession == null ? null : refused ? empty.get() : inSession;
    }

    /**
     * The key that the request posts, or null. The request has it before the
     * window gets its values, also when a validation error stops them.
     */
    private String requestKey() {
        for (Map.Entry<String, String> p : FacesContext.getCurrentInstance().getExternalContext()
                .getRequestParameterMap().entrySet()) {
            if (p.getKey().equals(keyField) || p.getKey().endsWith(":" + keyField)) {
                return p.getValue();
            }
        }
        return null;
    }

    /**
     * The window that posted this request, or null when its record is not the
     * open one any more.
     */
    W posted() {
        return ownWindow && !refused ? window : null;
    }

    /**
     * The window to read and to show in this request. JSF reads the record many
     * times before the window posts its key, and a different tab can close it
     * between two reads. So the first read decides. When the request posts a key,
     * the first read uses it: a read in the render phase, after a validation
     * error, must also not follow the record of a newer tab.
     */
    W current(W inSession) {
        if (!read) {
            String posted = requestKey();
            if (posted == null) {
                open(inSession);
            } else {
                post(posted, inSession);
            }
        }
        return window;
    }

    /**
     * This request opens the window.
     */
    W open(W opened) {
        read = true;
        window = opened;
        return opened;
    }

    String keyOf(W inSession) {
        W w = current(inSession);
        return w == null ? NO_KEY : w.key;
    }

    /**
     * Shows no record in this request. The session does not change.
     */
    void close() {
        read = true;
        ownWindow = true;
        refused = true;
        window = null;
    }

    String getError() {
        return error;
    }

    void setError(String error) {
        this.error = error;
    }

    /**
     * The reason of a retire window.
     */
    String getText() {
        return text;
    }

    void setText(String text) {
        this.text = text;
    }
}
