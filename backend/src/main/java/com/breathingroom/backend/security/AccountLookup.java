package com.breathingroom.backend.security;

import java.util.Optional;

/** Lets the token filter ask "is this account still allowed, and what is its role?" without knowing about the database. */
public interface AccountLookup {

    record Account(String role, boolean enabled) {}

    Optional<Account> find(long userId);
}
