package com.divudi.core.data.dto;

import java.io.Serializable;
import java.util.Date;

/**
 * One row of the agency user list (issue #26714). It holds only the fields
 * the page shows. It never holds a password, a hash, an API key or OTP data.
 */
public class AgencyUserDto implements Serializable {

    private static final long serialVersionUID = 1L;

    private Long id;
    private String userName;
    private String displayName;
    private boolean active;
    private Date lastLoginAt;

    public AgencyUserDto() {
    }

    /**
     * Constructor for the JPQL query. A user is active when activated and not
     * retired.
     */
    public AgencyUserDto(Long id, String userName, String displayName, Boolean activated, Boolean retired) {
        this.id = id;
        this.userName = userName;
        this.displayName = displayName;
        boolean isActivated = activated != null && activated;
        boolean isRetired = retired != null && retired;
        this.active = isActivated && !isRetired;
    }

    public Long getId() {
        return id;
    }

    public String getUserName() {
        return userName;
    }

    public String getDisplayName() {
        return displayName;
    }

    public boolean isActive() {
        return active;
    }

    public String getStateLabel() {
        return active ? "Active" : "Inactive";
    }

    public Date getLastLoginAt() {
        return lastLoginAt;
    }

    public void setLastLoginAt(Date lastLoginAt) {
        this.lastLoginAt = lastLoginAt;
    }
}
