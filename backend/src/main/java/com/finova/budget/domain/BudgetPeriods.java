package com.finova.budget.domain;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.temporal.TemporalAdjusters;

public final class BudgetPeriods {
    private BudgetPeriods() {}

    public static LocalDate start(String period, LocalDate today) {
        return switch (period) {
            case "WEEKLY" -> today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY));
            case "MONTHLY" -> today.withDayOfMonth(1);
            case "YEARLY" -> today.withDayOfYear(1);
            default -> throw new IllegalArgumentException("Unknown period: " + period);
        };
    }

    public static LocalDate end(String period, LocalDate start) {
        return switch (period) {
            case "WEEKLY" -> start.plusWeeks(1);
            case "MONTHLY" -> start.plusMonths(1);
            default -> start.plusYears(1);
        };
    }
}
