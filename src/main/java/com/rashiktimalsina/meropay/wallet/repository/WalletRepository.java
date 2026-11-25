package com.rashiktimalsina.meropay.wallet.repository;

import com.rashiktimalsina.meropay.wallet.entity.Wallet;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.stereotype.Repository;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

@Repository
public interface WalletRepository extends JpaRepository<Wallet, Long> {
    Optional<Wallet> findByUserId(Long userId);
    Optional<Wallet> findByWalletNumber(String walletNumber);
    boolean existsByUserId(Long userId);

    @Query("SELECT w FROM Wallet w WHERE w.user.email = :email")
    Optional<Wallet> findByUserEmail(String email);


    @Query("SELECT w.id FROM Wallet w WHERE w.user.email = :email")
    Optional<Long> findIdByUserEmail(String email);

    @Query("SELECT w.id FROM Wallet w WHERE w.walletNumber = :walletNumber")
    Optional<Long> findIdByWalletNumber(String walletNumber);


    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT w FROM Wallet w WHERE w.id = :id")
    Optional<Wallet> findByIdForUpdate(Long id);

    // Fraud: the database counts sends per wallet (GROUP BY + HAVING).
    @Query("""
            SELECT w FROM Wallet w JOIN FETCH w.user
            WHERE w.id IN (
                SELECT t.senderWallet.id FROM Transaction t
                WHERE t.createdAt >= :since
                GROUP BY t.senderWallet.id
                HAVING COUNT(t) >= :minCount)
            """)
    List<Wallet> findBusySendersSince(LocalDateTime since, long minCount);
}
