package com.alumni.governance;

/** Network account status for Members and Moderators. Only {@link #ACTIVE} is verified. */
public enum AccountStatus {
    PENDING_EMAIL,
    PENDING_MODERATOR_REVIEW,
    ACTIVE,
    INACTIVE,
    REMOVED
}
