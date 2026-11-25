package com.rashiktimalsina.meropay.khalti.service;

import com.rashiktimalsina.meropay.common.exception.ErrorCode;
import com.rashiktimalsina.meropay.common.exception.MeroPayException;
import com.rashiktimalsina.meropay.khalti.dto.KhaltiInitiateRequest;
import com.rashiktimalsina.meropay.khalti.dto.KhaltiInitiateResponse;
import com.rashiktimalsina.meropay.khalti.dto.KhaltiVerifyResponse;
import com.rashiktimalsina.meropay.khalti.dto.TopUpRequest;
import com.rashiktimalsina.meropay.transaction.entity.Transaction;
import com.rashiktimalsina.meropay.transaction.entity.TransactionStatus;
import com.rashiktimalsina.meropay.transaction.entity.TransactionType;
import com.rashiktimalsina.meropay.transaction.repository.TransactionRepository;
import com.rashiktimalsina.meropay.wallet.entity.Wallet;
import com.rashiktimalsina.meropay.wallet.repository.WalletRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.client.RestTemplate;

import java.math.BigDecimal;
import java.util.Map;
import java.util.UUID;

/**
 * @author RashikTimalsina
 * @created 03/06/2026
 */

@Slf4j
@Service
@RequiredArgsConstructor
public class KhaltiService {

    private final WalletRepository walletRepository;
    private final TransactionRepository transactionRepository;
    private final RestTemplate restTemplate;
    private final TransactionTemplate transactionTemplate;

    @Value("${khalti.secret-key}")
    private String secretKey;

    @Value("${khalti.initiate-url}")
    private String initiateUrl;

    @Value("${khalti.verify-url}")
    private String verifyUrl;

    // Not @Transactional: keep the PENDING row even if Khalti fails.
    public KhaltiInitiateResponse initiateTopUp(String email, TopUpRequest request) {
        Wallet wallet = walletRepository.findByUserEmail(email)
                .orElseThrow(() -> new MeroPayException(ErrorCode.WALLET_NOT_FOUND));

        if (!wallet.isActive()) {
            throw new MeroPayException(ErrorCode.WALLET_INACTIVE,
                    "Your wallet is inactive. Please contact support.");
        }

        // Rs to paisa; fails instead of cutting off decimals.
        long amountInPaisa = request.getAmount().movePointRight(2).longValueExact();

        // Save PENDING top-up before calling Khalti.
        String reference = "TOPUP" + UUID.randomUUID().toString()
                .replace("-", "").substring(0, 12).toUpperCase();
        Transaction topUp = transactionRepository.save(Transaction.builder()
                .senderWallet(wallet)
                .receiverWallet(wallet)
                .amount(request.getAmount())
                .type(TransactionType.TOP_UP)
                .status(TransactionStatus.PENDING)
                .remarks("Khalti top-up")
                .referenceNumber(reference)
                .build());

        KhaltiInitiateRequest khaltiRequest = KhaltiInitiateRequest.builder()
                .returnUrl("http://localhost:8090/api/v1/khalti/callback")
                .websiteUrl("http://localhost:8090")
                .amount(amountInPaisa)
                .purchaseOrderId(reference)
                .purchaseOrderName("MeroPay Wallet TopUp - " + wallet.getWalletNumber())
                .build();

        // Ask Khalti for a payment.
        KhaltiInitiateResponse khaltiResponse;
        try {
            khaltiResponse = restTemplate.postForEntity(
                    initiateUrl, new HttpEntity<>(khaltiRequest, khaltiHeaders()),
                    KhaltiInitiateResponse.class).getBody();
        } catch (Exception e) {
            log.error("Khalti initiate failed: {}", e.getMessage());
            markFailed(topUp);
            throw new MeroPayException(ErrorCode.TRANSACTION_FAILED,
                    "Failed to initiate payment: " + e.getMessage());
        }

        if (khaltiResponse == null || khaltiResponse.getPidx() == null) {
            markFailed(topUp);
            throw new MeroPayException(ErrorCode.TRANSACTION_FAILED,
                    "Failed to initiate payment");
        }

        // Save pidx so the callback can find this top-up.
        topUp.setPidx(khaltiResponse.getPidx());
        transactionRepository.save(topUp);
        log.info("Top-up initiated: {} pidx={} amount={}",
                reference, khaltiResponse.getPidx(), request.getAmount());

        return khaltiResponse;
    }

    // Khalti callback: credit once, only the amount we asked for.
    public String verifyAndCredit(String pidx) {
        // Quick check without a lock: unknown or finished payments never reach Khalti.
        Transaction found = transactionRepository.findByPidx(pidx)
                .orElseThrow(() -> new MeroPayException(ErrorCode.PAYMENT_NOT_FOUND));
        if (found.getStatus() == TransactionStatus.SUCCESS) {
            return "Top-up already processed. Amount: Rs. " + found.getAmount();
        }
        if (found.getStatus() != TransactionStatus.PENDING) {
            throw new MeroPayException(ErrorCode.PAYMENT_NOT_COMPLETED);
        }

        // Don't trust the callback URL; ask Khalti, with no DB transaction open.
        KhaltiVerifyResponse verifyResponse = lookupAtKhalti(pidx);

        // Short DB transaction: lock, check again, credit.
        return transactionTemplate.execute(status -> credit(pidx, verifyResponse));
    }

    private String credit(String pidx, KhaltiVerifyResponse verifyResponse) {
        // Lock: parallel callbacks for the same pidx wait here.
        Transaction topUp = transactionRepository.findByPidxForUpdate(pidx)
                .orElseThrow(() -> new MeroPayException(ErrorCode.PAYMENT_NOT_FOUND));

        // Already credited by a parallel callback: do nothing.
        if (topUp.getStatus() == TransactionStatus.SUCCESS) {
            return "Top-up already processed. Amount: Rs. " + topUp.getAmount();
        }
        if (topUp.getStatus() != TransactionStatus.PENDING) {
            throw new MeroPayException(ErrorCode.PAYMENT_NOT_COMPLETED);
        }

        if (verifyResponse == null || !"Completed".equals(verifyResponse.getStatus())) {
            throw new MeroPayException(ErrorCode.PAYMENT_NOT_COMPLETED);
        }

        // Paid amount must match what we asked for.
        long expectedPaisa = topUp.getAmount().movePointRight(2).longValueExact();
        if (verifyResponse.getAmount() == null || verifyResponse.getAmount() != expectedPaisa) {
            log.error("Khalti amount mismatch for pidx={}: expected {} paisa, got {}",
                    pidx, expectedPaisa, verifyResponse.getAmount());
            throw new MeroPayException(ErrorCode.PAYMENT_AMOUNT_MISMATCH);
        }

        // Lock wallet and credit our saved amount.
        Wallet wallet = walletRepository.findByIdForUpdate(topUp.getReceiverWallet().getId())
                .orElseThrow(() -> new MeroPayException(ErrorCode.WALLET_NOT_FOUND));
        wallet.setBalance(wallet.getBalance().add(topUp.getAmount()));

        topUp.setStatus(TransactionStatus.SUCCESS);
        topUp.setRemarks("Khalti top-up (Khalti txn: " + verifyResponse.getTransactionId() + ")");

        log.info("Wallet credited via Khalti: {} amount: {} pidx={}",
                wallet.getWalletNumber(), topUp.getAmount(), pidx);

        return "Wallet topped up successfully. Amount: Rs. " + topUp.getAmount();
    }

    private KhaltiVerifyResponse lookupAtKhalti(String pidx) {
        // Map keeps the JSON safe.
        HttpEntity<Map<String, String>> entity =
                new HttpEntity<>(Map.of("pidx", pidx), khaltiHeaders());
        try {
            return restTemplate.postForEntity(verifyUrl, entity, KhaltiVerifyResponse.class)
                    .getBody();
        } catch (Exception e) {
            log.error("Khalti verify failed: {}", e.getMessage());
            throw new MeroPayException(ErrorCode.TRANSACTION_FAILED,
                    "Payment verification failed");
        }
    }

    private HttpHeaders khaltiHeaders() {
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);
        headers.set("Authorization", "Key " + secretKey);
        return headers;
    }

    private void markFailed(Transaction topUp) {
        topUp.setStatus(TransactionStatus.FAILED);
        transactionRepository.save(topUp);
    }
}
