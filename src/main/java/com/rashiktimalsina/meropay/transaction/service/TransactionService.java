package com.rashiktimalsina.meropay.transaction.service;

import com.rashiktimalsina.meropay.common.exception.ErrorCode;
import com.rashiktimalsina.meropay.common.exception.MeroPayException;
import com.rashiktimalsina.meropay.transaction.dto.TransactionResponse;
import com.rashiktimalsina.meropay.transaction.dto.TransferRequest;
import com.rashiktimalsina.meropay.transaction.entity.Transaction;
import com.rashiktimalsina.meropay.transaction.entity.TransactionStatus;
import com.rashiktimalsina.meropay.transaction.entity.TransactionType;
import com.rashiktimalsina.meropay.transaction.repository.TransactionRepository;
import com.rashiktimalsina.meropay.wallet.entity.Wallet;
import com.rashiktimalsina.meropay.wallet.repository.WalletRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.UUID;

@Slf4j
@Service
@RequiredArgsConstructor
public class TransactionService {

    private final TransactionRepository transactionRepository;
    private final WalletRepository walletRepository;

    @Transactional
    public TransactionResponse transfer(String senderEmail, TransferRequest request) {
        validateMoneyScale(request.getAmount());

        Long senderId = walletRepository.findIdByUserEmail(senderEmail)
                .orElseThrow(() -> new MeroPayException(ErrorCode.WALLET_NOT_FOUND));

        Long receiverId = walletRepository
                .findIdByWalletNumber(request.getReceiverWalletNumber())
                .orElseThrow(() -> new MeroPayException(ErrorCode.WALLET_NOT_FOUND,
                        "Receiver wallet not found"));

        if (senderId.equals(receiverId)) {
            throw new MeroPayException(ErrorCode.INVALID_AMOUNT,
                    "Cannot transfer to your own wallet");
        }


        Wallet firstLocked = lockWallet(Math.min(senderId, receiverId));
        Wallet secondLocked = lockWallet(Math.max(senderId, receiverId));

        Wallet senderWallet = senderId.equals(firstLocked.getId()) ? firstLocked : secondLocked;
        Wallet receiverWallet = senderWallet == firstLocked ? secondLocked : firstLocked;

        if (!senderWallet.isActive()) {
            throw new MeroPayException(ErrorCode.WALLET_INACTIVE,
                    "Your wallet is inactive. Please contact support.");
        }
        if (!receiverWallet.isActive()) {
            throw new MeroPayException(ErrorCode.WALLET_INACTIVE,
                    "Receiver wallet cannot receive money");
        }

        if (senderWallet.getBalance().compareTo(request.getAmount()) < 0) {
            throw new MeroPayException(ErrorCode.INSUFFICIENT_BALANCE);
        }

        senderWallet.setBalance(
                senderWallet.getBalance().subtract(request.getAmount()));
        receiverWallet.setBalance(
                receiverWallet.getBalance().add(request.getAmount()));

        walletRepository.save(senderWallet);
        walletRepository.save(receiverWallet);

        Transaction transaction = Transaction.builder()
                .senderWallet(senderWallet)
                .receiverWallet(receiverWallet)
                .amount(request.getAmount())
                .type(TransactionType.TRANSFER)
                .status(TransactionStatus.SUCCESS)
                .remarks(request.getRemarks())
                .referenceNumber(generateReference())
                .build();

        transactionRepository.save(transaction);
        log.info("Transfer successful: {} -> {} amount: {}",
                senderWallet.getWalletNumber(),
                receiverWallet.getWalletNumber(),
                request.getAmount());

        return mapToResponse(transaction);
    }

    @Transactional(readOnly = true)
    public Page<TransactionResponse> getMyTransactions(
            String email, Pageable pageable) {
        Wallet wallet = walletRepository.findByUserEmail(email)
                .orElseThrow(() -> new MeroPayException(ErrorCode.WALLET_NOT_FOUND));
        return transactionRepository
                .findAllByWalletId(wallet.getId(), pageable)
                .map(this::mapToResponse);
    }

    private void validateMoneyScale(BigDecimal amount) {
        if (amount == null || amount.scale() > 2) {
            throw new MeroPayException(ErrorCode.INVALID_AMOUNT,
                    "Amount can have at most 2 decimal places");
        }
    }

    private Wallet lockWallet(Long walletId) {
        return walletRepository.findByIdForUpdate(walletId)
                .orElseThrow(() -> new MeroPayException(ErrorCode.WALLET_NOT_FOUND));
    }

    private String generateReference() {
        return "TXN" + UUID.randomUUID()
                .toString()
                .replace("-", "")
                .substring(0, 12)
                .toUpperCase();
    }

    private TransactionResponse mapToResponse(Transaction transaction) {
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