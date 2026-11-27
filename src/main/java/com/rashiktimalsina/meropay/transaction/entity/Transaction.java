package com.rashiktimalsina.meropay.transaction.entity;

import com.rashiktimalsina.meropay.wallet.entity.Wallet;
import jakarta.persistence.*;
import lombok.*;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Entity
// One key per sender: a retry with the same key cannot create a second transfer.
@Table(name = "transactions", uniqueConstraints = @UniqueConstraint(
        name = "uk_transaction_sender_idempotency_key",
        columnNames = {"sender_wallet_id", "idempotency_key"}))
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class Transaction {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "sender_wallet_id", nullable = false)
    private Wallet senderWallet;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "receiver_wallet_id", nullable = false)
    private Wallet receiverWallet;

    @Column(nullable = false, precision = 19, scale = 2)
    private BigDecimal amount;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private TransactionType type;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private TransactionStatus status;

    @Column
    private String remarks;

    @Column(nullable = false, unique = true)
    private String referenceNumber;

    // client-sent key that makes retries safe
    @Column(length = 64)
    private String idempotencyKey;

    // khalti payment id
    @Column(unique = true)
    private String pidx;

    @Column(nullable = false, updatable = false)
    private LocalDateTime createdAt;

    @PrePersist
    protected void onCreate() {
        createdAt = LocalDateTime.now();
    }
}