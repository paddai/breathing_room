package com.breathingroom.backend.logic;

import java.util.List;

/** The kinds of lines written to the security log. */
public final class EventTypes {

    public static final String REGISTERED = "REGISTERED";
    public static final String LOGIN_SUCCESS = "LOGIN_SUCCESS";
    public static final String LOGIN_FAILED = "LOGIN_FAILED";
    public static final String LOGIN_LOCKED = "LOGIN_LOCKED";
    public static final String LOGIN_BLOCKED = "LOGIN_BLOCKED";
    public static final String MFA_SUCCESS = "MFA_SUCCESS";
    public static final String MFA_FAILED = "MFA_FAILED";
    public static final String MFA_LOCKED = "MFA_LOCKED";
    public static final String MFA_ENROLLED = "MFA_ENROLLED";
    public static final String MFA_DISABLED = "MFA_DISABLED";
    public static final String MFA_RESET = "MFA_RESET";
    public static final String RECOVERY_USED = "RECOVERY_USED";
    public static final String RATE_LIMITED = "RATE_LIMITED";
    public static final String ACCESS_DENIED = "ACCESS_DENIED";
    public static final String ADMIN_ACTION = "ADMIN_ACTION";
    public static final String ACCOUNT_DELETED = "ACCOUNT_DELETED";
    public static final String ADMIN_BOOTSTRAPPED = "ADMIN_BOOTSTRAPPED";
    public static final String LAB_MODE_CHANGED = "LAB_MODE_CHANGED";

    /** Shown on the "Login activity" page. */
    public static final List<String> LOGIN_ACTIVITY = List.of(REGISTERED, LOGIN_SUCCESS, LOGIN_FAILED, LOGIN_LOCKED, LOGIN_BLOCKED, MFA_SUCCESS, MFA_FAILED);

    /** Shown on the "Security events" page. */
    public static final List<String> SECURITY = List.of(MFA_LOCKED, MFA_ENROLLED, MFA_DISABLED, MFA_RESET, RECOVERY_USED, RATE_LIMITED, ACCESS_DENIED,
            ADMIN_ACTION, ACCOUNT_DELETED, ADMIN_BOOTSTRAPPED, LAB_MODE_CHANGED);

    private EventTypes() {}

    /** "jane.doe@example.com" -> "j***@example.com". Used when the address does not belong to a real account. */
    public static String maskEmail(String email) {
        if (email == null || email.isBlank()) return "";
        String e = email.length() > 120 ? email.substring(0, 120) : email;
        int at = e.indexOf('@');
        if (at < 1) return e.charAt(0) + "***";
        return e.charAt(0) + "***" + e.substring(at);
    }
}
