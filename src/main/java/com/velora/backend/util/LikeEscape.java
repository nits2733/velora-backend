package com.velora.backend.util;

/**
 * Builds LIKE patterns from user text so that {@code %}, {@code _} and {@code \} match themselves
 * instead of acting as wildcards. Pass {@link #ESCAPE} as the escape character to {@code cb.like}.
 */
public final class LikeEscape {

    public static final char ESCAPE = '\\';

    private LikeEscape() {
    }

    /** {@code %text%} with the wildcard characters in {@code text} escaped. */
    public static String contains(String text) {
        return "%" + text.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_") + "%";
    }
}
