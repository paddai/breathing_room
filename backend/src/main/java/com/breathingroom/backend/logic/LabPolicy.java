package com.breathingroom.backend.logic;

import java.util.Locale;
import java.util.Optional;
import java.util.Set;

/** The safety rules for the security lab. Pure functions so they are easy to test. */
public final class LabPolicy {

    private static final Set<String> LOOPBACK = Set.of("127.0.0.1", "::1", "0:0:0:0:0:0:0:1");
    private static final Set<String> PRODUCTION_NAMES = Set.of("prod", "production", "live", "staging");

    private LabPolicy() {}

    /** @return a reason the lab must NOT start (so the backend refuses to boot), or empty if it is allowed. */
    public static Optional<String> startupProblem(LabMode mode, String[] activeProfiles, String appEnvironment, String serverAddress) {
        if (mode == LabMode.OFF) return Optional.empty();
        if (activeProfiles != null) {
            for (String p : activeProfiles) {
                if (p != null && PRODUCTION_NAMES.contains(p.trim().toLowerCase(Locale.ROOT))) {
                    return Optional.of("Security lab mode cannot run with the '" + p + "' profile. Set LAB_MODE=off.");
                }
            }
        }
        if (appEnvironment != null && PRODUCTION_NAMES.contains(appEnvironment.trim().toLowerCase(Locale.ROOT))) {
            return Optional.of("Security lab mode cannot run when APP_ENV is '" + appEnvironment + "'. Set LAB_MODE=off.");
        }
        if (serverAddress != null && !serverAddress.isBlank() && !LOOPBACK.contains(serverAddress.trim()) && !"localhost".equalsIgnoreCase(serverAddress.trim())) {
            return Optional.of("Security lab mode needs the backend bound to localhost only (server.address). Set LAB_MODE=off or SERVER_ADDRESS=127.0.0.1.");
        }
        return Optional.empty();
    }

    /** Lab pages answer only requests that come straight from this computer. A forwarding header means a proxy is in front, so refuse. */
    public static boolean isLocalRequest(String remoteAddress, String forwardedForHeader) {
        if (forwardedForHeader != null && !forwardedForHeader.isBlank()) return false;
        return remoteAddress != null && LOOPBACK.contains(remoteAddress.trim());
    }
}
