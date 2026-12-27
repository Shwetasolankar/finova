package com.finova.wallet.dto;

import com.finova.wallet.entity.Wallet;
import java.math.BigDecimal;
import java.math.RoundingMode;

public record WalletResponse(Long id, String name, String type, String currency, BigDecimal balance,
                             BigDecimal creditLimit, boolean archived) {

    public static WalletResponse from(Wallet w) {
        return new WalletResponse(w.getId(), w.getName(), w.getType().name(), w.getCurrency(),
                w.getBalance().setScale(2, RoundingMode.HALF_EVEN),
                w.getCreditLimit() == null ? null : w.getCreditLimit().setScale(2, RoundingMode.HALF_EVEN),
                w.isArchived());
    }
}
