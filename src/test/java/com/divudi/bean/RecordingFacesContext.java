package com.divudi.bean;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import javax.faces.application.Application;
import javax.faces.application.FacesMessage;
import javax.faces.component.UIViewRoot;
import javax.faces.context.ExternalContext;
import javax.faces.context.ExternalContextWrapper;
import javax.faces.context.FacesContext;
import javax.faces.context.Flash;
import javax.faces.context.FlashWrapper;
import javax.faces.context.PartialViewContext;
import javax.faces.context.ResponseStream;
import javax.faces.context.ResponseWriter;
import javax.faces.render.RenderKit;

/**
 * A faces context for controller tests: it keeps the messages and holds the
 * request parameters of the click under test.
 */
public class RecordingFacesContext extends FacesContext {

    public final List<String> messages = new ArrayList<>();
    public final Map<String, String> requestParameters = new HashMap<>();
    public final Map<String, Object> requestMap = new HashMap<>();
    public final Map<String, Object> applicationMap = new HashMap<>();
    public final List<String> redirects = new ArrayList<>();
    public final Map<String, Object> flashMap = new HashMap<>();
    public boolean responseCompleteCalled;

    private final Flash flash = new FlashWrapper() {
        @Override
        public Flash getWrapped() {
            return null;
        }

        @Override
        public Object put(String key, Object value) {
            return flashMap.put(key, value);
        }
    };

    private final ExternalContext externalContext = new ExternalContextWrapper() {
        @Override
        public ExternalContext getWrapped() {
            return null;
        }

        @Override
        public Map<String, String> getRequestParameterMap() {
            return requestParameters;
        }

        @Override
        public Map<String, Object> getApplicationMap() {
            return applicationMap;
        }

        @Override
        public Map<String, Object> getRequestMap() {
            return requestMap;
        }

        @Override
        public Flash getFlash() {
            return flash;
        }

        @Override
        public void redirect(String url) {
            redirects.add(url);
        }

        @Override
        public String getRequestContextPath() {
            return "/app";
        }
    };

    public boolean validationFailed;
    public boolean postback;
    public PartialViewContext partialViewContext;
    /** The page of the click under test. */
    public UIViewRoot viewRoot;

    @Override
    public boolean isPostback() {
        return postback;
    }

    @Override
    public PartialViewContext getPartialViewContext() {
        return partialViewContext;
    }

    @Override
    public void validationFailed() {
        validationFailed = true;
    }

    @Override
    public boolean isValidationFailed() {
        return validationFailed;
    }

    public void install() {
        setCurrentInstance(this);
    }

    public void uninstall() {
        setCurrentInstance(null);
    }

    @Override
    public void addMessage(String clientId, FacesMessage message) {
        messages.add(message.getSummary());
    }

    @Override
    public ExternalContext getExternalContext() {
        return externalContext;
    }

    @Override
    public Application getApplication() {
        return null;
    }

    @Override
    public Iterator<String> getClientIdsWithMessages() {
        return null;
    }

    @Override
    public FacesMessage.Severity getMaximumSeverity() {
        return null;
    }

    @Override
    public Iterator<FacesMessage> getMessages() {
        return null;
    }

    @Override
    public Iterator<FacesMessage> getMessages(String clientId) {
        return null;
    }

    @Override
    public RenderKit getRenderKit() {
        return null;
    }

    @Override
    public boolean getRenderResponse() {
        return renderResponseCalled;
    }

    @Override
    public boolean getResponseComplete() {
        return false;
    }

    @Override
    public ResponseStream getResponseStream() {
        return null;
    }

    @Override
    public void setResponseStream(ResponseStream responseStream) {
    }

    @Override
    public ResponseWriter getResponseWriter() {
        return null;
    }

    @Override
    public void setResponseWriter(ResponseWriter responseWriter) {
    }

    @Override
    public UIViewRoot getViewRoot() {
        return viewRoot;
    }

    @Override
    public void setViewRoot(UIViewRoot root) {
    }

    @Override
    public void release() {
    }

    public boolean renderResponseCalled;

    @Override
    public void renderResponse() {
        renderResponseCalled = true;
    }

    @Override
    public void responseComplete() {
        responseCompleteCalled = true;
    }
}
