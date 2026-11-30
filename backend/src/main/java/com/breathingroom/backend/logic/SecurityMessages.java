package com.breathingroom.backend.logic;

/** Plain-language text for security problems, in one place so the wording stays consistent and never leaks internals. */
public final class SecurityMessages {

    public static final String FORBIDDEN = "You do not have permission to open this page.";
    public static final String SIGN_IN_AGAIN = "Please sign in again.";
    public static final String ACCOUNT_DISABLED = "This account has been turned off. Please contact the administrator.";
    public static final String BAD_CODE = "That code is not correct, or it has already been used. Wait for a new code and try again.";
    public static final String CODE_LOCKED = "Too many wrong codes. Please wait about 10 minutes and sign in again.";
    public static final String CHALLENGE_EXPIRED = "Your sign-in step expired. Please enter your email and password again.";
    public static final String TWOFA_NEEDS_KEY = "Two-factor sign-in is not set up on this server yet. The administrator needs to set TWOFA_ENCRYPTION_KEY.";
    public static final String ADMIN_MUST_KEEP_2FA = "Administrator accounts must keep two-factor sign-in turned on.";

    private SecurityMessages() {}

    public static String tooFast(long seconds) {
        return "You are sending requests too quickly. Please wait " + Math.max(1, seconds) + " second" + (seconds == 1 ? "" : "s") + " and try again.";
    }
}
