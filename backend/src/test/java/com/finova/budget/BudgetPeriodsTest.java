package com.finova.budget;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.finova.budget.domain.BudgetPeriods;
import java.time.LocalDate;
import org.junit.jupiter.api.Test;

class BudgetPeriodsTest {
    private final LocalDate sunday = LocalDate.of(2026, 12, 27);

    @Test
    void weekStartsOnMonday() {
        assertEquals(LocalDate.of(2026, 12, 21), BudgetPeriods.start("WEEKLY", sunday));
    }

    @Test
    void monthAndYearStartOnFirstDay() {
        assertEquals(LocalDate.of(2026, 12, 1), BudgetPeriods.start("MONTHLY", sunday));
        assertEquals(LocalDate.of(2026, 1, 1), BudgetPeriods.start("YEARLY", sunday));
    }

    @Test
    void decemberEndsInNextYear() {
        assertEquals(LocalDate.of(2027, 1, 1), BudgetPeriods.end("MONTHLY", LocalDate.of(2026, 12, 1)));
    }

    @Test
    void unknownPeriodIsRefused() {
        assertThrows(IllegalArgumentException.class, () -> BudgetPeriods.start("DAILY", sunday));
    }
}
