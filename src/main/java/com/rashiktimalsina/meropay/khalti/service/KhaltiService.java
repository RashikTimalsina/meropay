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
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.client.RestTemplate;

import java.math.BigDecimal;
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

    @Value("${khalti.secret-key}")
    private String secretKey;

    @Value("${khalti.initiate-url}")
    private String initiateUrl;

    @Value("${khalti.verify-url}")
    private String verifyUrl;

    public KhaltiInitiateResponse initiateTopUp(String email, TopUpRequest request) {
        Wallet wallet = walletRepository.findByUserEmail(email)
                .orElseThrow(() -> new MeroPayException(ErrorCode.WALLET_NOT_FOUND));

        if (!wallet.isActive()) {
            throw new MeroPayException(ErrorCode.WALLET_INACTIVE,
                    "Your wallet is inactive. Please contact support.");
        }

        // Khalti amount is in paisa (1 Rs = 100 paisa)
        long amountInPaisa = request.getAmount()
                .multiply(BigDecimal.valueOf(100))
                .longValue();

        KhaltiInitiateRequest khaltiRequest = KhaltiInitiateRequest.builder()
                .returnUrl("http://localhost:8090/api/v1/khalti/callback")
                .websiteUrl("http://localhost:8090")
                .amount(amountInPaisa)
                .purchaseOrderId(UUID.randomUUID().toString())
                .purchaseOrderName("MeroPay Wallet TopUp - " + wallet.getWalletNumber())
                .build();

        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);
        headers.set("Authorization", "Key " + secretKey);

        HttpEntity<KhaltiInitiateRequest> entity =
                new HttpEntity<>(khaltiRequest, headers);

        try {
            ResponseEntity<KhaltiInitiateResponse> response = restTemplate.postForEntity(
                    initiateUrl, entity, KhaltiInitiateResponse.class);
            log.info("Khalti initiate response: {}", response.getBody());
            return response.getBody();
        } catch (Exception e) {
            log.error("Khalti initiate failed: {}", e.getMessage());
            throw new MeroPayException(ErrorCode.TRANSACTION_FAILED,
                    "Failed to initiate payment: " + e.getMessage());
        }
    }

    @Transactional
    public String verifyAndCredit(String pidx) {
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);
        headers.set("Authorization", "Key " + secretKey);

        String body = "{\"pidx\":\"" + pidx + "\"}";
        HttpEntity<String> entity = new HttpEntity<>(body, headers);

        KhaltiVerifyResponse verifyResponse;
        try {
            ResponseEntity<KhaltiVerifyResponse> response = restTemplate.postForEntity(
                    verifyUrl, entity, KhaltiVerifyResponse.class);
            verifyResponse = response.getBody();
        } catch (Exception e) {
            log.error("Khalti verify failed: {}", e.getMessage());
            throw new MeroPayException(ErrorCode.TRANSACTION_FAILED,
                    "Payment verification failed");
        }

        if (verifyResponse == null || !"Completed".equals(verifyResponse.getStatus())) {
            throw new MeroPayException(ErrorCode.TRANSACTION_FAILED,
                    "Payment not completed");
        }

        // Find wallet from transaction reference
        // For simplicity using a system wallet as sender for top-ups
        Wallet wallet = walletRepository.findAll().stream()
                .filter(w -> w.getWalletNumber().equals(
                        extractWalletFromPidx(pidx)))
                .findFirst()
                .orElseThrow(() -> new MeroPayException(ErrorCode.WALLET_NOT_FOUND));

        BigDecimal amount = BigDecimal.valueOf(verifyResponse.getAmount())
                .divide(BigDecimal.valueOf(100));

        wallet.setBalance(wallet.getBalance().add(amount));
        walletRepository.save(wallet);

        Transaction transaction = Transaction.builder()
                .senderWallet(wallet)
                .receiverWallet(wallet)
                .amount(amount)
                .type(TransactionType.TOP_UP)
                .status(TransactionStatus.SUCCESS)
                .remarks("Khalti top-up")
                .referenceNumber("TOPUP" + verifyResponse.getTransactionId())
                .build();

        transactionRepository.save(transaction);
        log.info("Wallet credited via Khalti: {} amount: {}",
                wallet.getWalletNumber(), amount);

        return "Wallet topped up successfully. Amount: Rs. " + amount;
    }

    private String extractWalletFromPidx(String pidx) {
        return pidx;
    }
}