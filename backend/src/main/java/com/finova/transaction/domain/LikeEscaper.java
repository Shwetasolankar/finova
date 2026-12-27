package com.finova.transaction.domain;

/** Makes user text safe for SQL LIKE: a typed % or _ is searched literally instead of acting as a wildcard. */
public final class LikeEscaper {

    private LikeEscaper() {}

    public static String escape(String text) {
        return text.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_");
    }
}
