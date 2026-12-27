package com.finova.transaction.repository;

import com.finova.transaction.entity.LedgerEntry;
import java.math.BigDecimal;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface LedgerEntryRepository extends JpaRepository<LedgerEntry, Long> {

    /** SUM(credits) - SUM(debits). For every wallet this must equal wallet.balance (used by integrity checks). */
    @Query("select coalesce(sum(case when e.entryType = com.finova.transaction.entity.EntryType.CREDIT "
            + "then e.amount else -e.amount end), 0) from LedgerEntry e where e.walletId = :walletId")
    BigDecimal ledgerBalance(@Param("walletId") Long walletId);
}
