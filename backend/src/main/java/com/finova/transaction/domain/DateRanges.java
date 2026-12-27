package com.finova.transaction.domain;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;

/** Turns dates typed by the user (in THEIR timezone) into exact UTC instants for database queries. */
public final class DateRanges {

    private DateRanges() {}

    /** First instant of the day. */
    public static Instant startOfDay(LocalDate date, ZoneId zone) {
        return date.atStartOfDay(zone).toInstant();
    }

    /** First instant AFTER the given day, so "to = 31 Dec" includes everything on 31 Dec. */
    public static Instant endExclusive(LocalDate date, ZoneId zone) {
        return date.plusDays(1).atStartOfDay(zone).toInstant();
    }
}
