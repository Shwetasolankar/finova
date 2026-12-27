package com.finova.shared.controller;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;
import java.util.List;
import org.junit.jupiter.api.Test;

class SettlementSuggestionTest {
    private static GroupController.Member member(long id, String balance) {
        return new GroupController.Member(id, "M" + id, new BigDecimal(balance));
    }

    @Test
    void oneDebtorPaysOneCreditor() {
        var payments = GroupController.suggest(List.of(member(1, "500"), member(2, "-500")));
        assertEquals(1, payments.size());
        assertEquals(2L, payments.get(0).fromId());
        assertEquals(1L, payments.get(0).toId());
        assertEquals(0, new BigDecimal("500").compareTo(payments.get(0).amount()));
    }

    @Test
    void twoDebtorsPayTheSameCreditor() {
        var payments = GroupController.suggest(List.of(member(1, "600"), member(2, "-400"), member(3, "-200")));
        assertEquals(2, payments.size());
        assertTrue(payments.stream().allMatch(p -> p.toId() == 1L));
    }

    @Test
    void settledGroupNeedsNoPayment() {
        assertTrue(GroupController.suggest(List.of(member(1, "0"), member(2, "0"))).isEmpty());
    }
}
