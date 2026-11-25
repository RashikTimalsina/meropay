package com.rashiktimalsina.meropay.transaction.repository;

import com.rashiktimalsina.meropay.transaction.entity.Transaction;
import com.rashiktimalsina.meropay.transaction.entity.TransactionStatus;
import com.rashiktimalsina.meropay.transaction.entity.TransactionType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.stereotype.Repository;

import java.util.Optional;

@Repository
public interface TransactionRepository extends JpaRepository<Transaction, Long> {

    @Query("""
            SELECT t FROM Transaction t
            WHERE t.senderWallet.id = :walletId
            OR t.receiverWallet.id = :walletId
            ORDER BY t.createdAt DESC
            """)
    Page<Transaction> findAllByWalletId(Long walletId, Pageable pageable);

    @Query("""
            SELECT t FROM Transaction t
            WHERE (t.senderWallet.id = :walletId
            OR t.receiverWallet.id = :walletId)
            AND t.type = :type
            ORDER BY t.createdAt DESC
            """)
    Page<Transaction> findAllByWalletIdAndType(
            Long walletId, TransactionType type, Pageable pageable);

    @Query("""
            SELECT t FROM Transaction t
            WHERE (t.senderWallet.id = :walletId
            OR t.receiverWallet.id = :walletId)
            AND t.status = :status
            ORDER BY t.createdAt DESC
            """)
    Page<Transaction> findAllByWalletIdAndStatus(
            Long walletId, TransactionStatus status, Pageable pageable);

    // Lock so callbacks for one payment run one at a time.
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT t FROM Transaction t WHERE t.pidx = :pidx")
    Optional<Transaction> findByPidxForUpdate(String pidx);

    Optional<Transaction> findByPidx(String pidx);
}
