package com.finova.wallet.repository;

import com.finova.wallet.entity.Wallet;
import jakarta.persistence.LockModeType;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface WalletRepository extends JpaRepository<Wallet, Long> {

    List<Wallet> findByUserIdOrderByArchivedAscNameAsc(Long userId);

    List<Wallet> findByUserIdAndArchivedFalseOrderByNameAsc(Long userId);

    Optional<Wallet> findByIdAndUserId(Long id, Long userId);

    boolean existsByUserIdAndNameIgnoreCase(Long userId, String name);

    /**
     * Locks the wallets (SELECT ... FOR UPDATE) so nobody else can change their balances until our database
     * transaction ends. Always ordered by id: two transfers between the same wallets lock them in the same
     * order, so they wait for each other instead of deadlocking. Only wallets of this user are returned.
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select w from Wallet w where w.userId = :userId and w.id in :ids order by w.id")
    List<Wallet> lockAllByUser(@Param("userId") Long userId, @Param("ids") Collection<Long> ids);
}
