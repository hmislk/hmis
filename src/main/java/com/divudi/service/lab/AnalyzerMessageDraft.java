package com.divudi.service.lab;

import com.divudi.core.data.lab.AnalyzerMessageStatus;
import com.divudi.core.entity.WebUser;

/**
 * What the receiving code knows about one raw message, before it is saved.
 * The body has no login data and no image data (see AnalyzerMessageBody).
 */
public class AnalyzerMessageDraft {

    public String endpoint;
    public String messageType;
    public String messageId;
    /** Null for a message that cannot be read: only the header is saved. */
    public String body;
    public String contentHash;
    public String analyzerText;
    public String ipAddress;
    public WebUser user;
    /** The ids exactly as the message gave them (text); the service finds the rows. */
    public String departmentMachineId;
    public String machineId;
    /** True when every result of the message has a result time. */
    public boolean trustedTime;
    public Integer resultCount;
    /** Null means RECEIVED. */
    public AnalyzerMessageStatus status;
    public String errorText;
}
