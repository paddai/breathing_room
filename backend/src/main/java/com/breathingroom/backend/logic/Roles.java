package com.breathingroom.backend.logic;

/** The two kinds of account. The role is stored on the server and checked on every request; the browser can never choose it. */
public final class Roles {

    public static final String CUSTOMER = "CUSTOMER";
    public static final String ADMIN = "ADMIN";

    private Roles() {}

    public static boolean isAdmin(String role) {
        return ADMIN.equals(role);
    }
}
