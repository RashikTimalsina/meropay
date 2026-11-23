package com.rashiktimalsina.meropay.admin.service;

import com.rashiktimalsina.meropay.common.exception.ErrorCode;
import com.rashiktimalsina.meropay.common.exception.MeroPayException;
import com.rashiktimalsina.meropay.transaction.dto.TransactionResponse;
import com.rashiktimalsina.meropay.transaction.entity.Transaction;
import com.rashiktimalsina.meropay.transaction.entity.TransactionStatus;
import com.rashiktimalsina.meropay.transaction.repository.TransactionRepository;
import com.rashiktimalsina.meropay.user.dto.UserResponse;
import com.rashiktimalsina.meropay.user.entity.User;
import com.rashiktimalsina.meropay.user.repository.UserRepository;
import com.rashiktimalsina.meropay.wallet.dto.WalletResponse;
import com.rashiktimalsina.meropay.wallet.entity.Wallet;
import com.rashiktimalsina.meropay.wallet.repository.WalletRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.List;

/**
 * @author RashikTimalsina
 * @created 03/06/2026
 */

@Slf4j
@Service
@RequiredArgsConstructor
public class AdminService {

    private final UserRepository userRepository;
    private final WalletRepository walletRepository;
    private final TransactionRepository transactionRepository;

    // Threshold for fraud detection — transactions above this are flagged
    private static final BigDecimal FRAUD_THRESHOLD = new BigDecimal("50000");
    private static final int HIGH_FREQUENCY_THRESHOLD = 10;

    public Page<UserResponse> getAllUsers(Pageable pageable) {
        return userRepository.findAll(pageable)
                .map(user -> UserResponse.builder()
                        .id(user.getId())

                        .role(user.getRole())
                        .enabled(user.isEnabled())
                        .createdAt(user.getCreatedAt())
                        .build());
    }

    // Keep the DB session open so lazy fields can load.
    @Transactional(readOnly = true)
    public WalletResponse getUserWallet(Long userId) {
        Wallet wallet = walletRepository.findByUserId(userId)
                .orElseThrow(() -> new MeroPayException(ErrorCode.WALLET_NOT_FOUND));
        return mapWalletToResponse(wallet);
    }

    @Transactional
    public String toggleUserStatus(Long userId) {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new MeroPayException(ErrorCode.USER_NOT_FOUND));
        user.setEnabled(!user.isEnabled());
        userRepository.save(user);
        String status = user.isEnabled() ? "enabled" : "disabled";
        log.warn("Admin action: User {} has been {}", user.getEmail(), status);
        return "User " + user.getEmail() + " has been " + status;
    }

    @Transactional
    public String toggleWalletStatus(Long walletId) {
        // Lock so a stale balance can't overwrite a running transfer.
        Wallet wallet = walletRepository.findByIdForUpdate(walletId)
                .orElseThrow(() -> new MeroPayException(ErrorCode.WALLET_NOT_FOUND));
        wallet.setActive(!wallet.isActive());
        walletRepository.save(wallet);
        String status = wallet.isActive() ? "activated" : "deactivated";
        log.warn("Admin action: Wallet {} has been {}", wallet.getWalletNumber(), status);
        return "Wallet " + wallet.getWalletNumber() + " has been " + status;
    }

    @Transactional(readOnly = true)
    public Page<TransactionResponse> getAllTransactions(Pageable pageable) {
        return transactionRepository.findAll(pageable)
                .map(this::mapTransactionToResponse);
    }

    // Fraud Detection — large amount transactions
    @Transactional(readOnly = true)
    public List<TransactionResponse> flaggedLargeTransactions() {
        return transactionRepository.findAll().stream()
                .filter(t -> t.getAmount().compareTo(FRAUD_THRESHOLD) >= 0)
                .filter(t -> t.getStatus() == TransactionStatus.SUCCESS)
                .map(this::mapTransactionToResponse)
                .toList();
    }

    // Fraud Detection — high frequency transactions per wallet
    @Transactional(readOnly = true)
    public List<WalletResponse> flaggedHighFrequencyWallets() {
        return walletRepository.findAll().stream()
                .filter(wallet -> {
                    long count = transactionRepository.findAll().stream()
                            .filter(t -> t.getSenderWallet().getId()
                                    .equals(wallet.getId()))
                            .count();
                    return count >= HIGH_FREQUENCY_THRESHOLD;
                })
                .map(this::mapWalletToResponse)
                .toList();
    }

    private WalletResponse mapWalletToResponse(Wallet wallet) {
        return WalletResponse.builder()
                .id(wallet.getId())
                .walletNumber(wallet.getWalletNumber())
                .balance(wallet.getBalance())
                .active(wallet.isActive())
                .ownerEmail(wallet.getUser().getEmail())
                .ownerName(wallet.getUser().getFullName())
                .createdAt(wallet.getCreatedAt())
                .build();
    }

    private TransactionResponse mapTransactionToResponse(Transaction transaction) {
        return TransactionResponse.builder()
                .id(transaction.getId())
                .referenceNumber(transaction.getReferenceNumber())
                .amount(transaction.getAmount())
                .type(transaction.getType())
                .status(transaction.getStatus())
                .remarks(transaction.getRemarks())
                .senderWalletNumber(transaction.getSenderWallet().getWalletNumber())
                .receiverWalletNumber(transaction.getReceiverWallet().getWalletNumber())
                .createdAt(transaction.getCreatedAt())
                .build();
    }
}