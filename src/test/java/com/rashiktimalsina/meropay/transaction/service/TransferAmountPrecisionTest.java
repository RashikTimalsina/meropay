package com.rashiktimalsina.meropay.transaction.service;

import com.rashiktimalsina.meropay.common.exception.ErrorCode;
import com.rashiktimalsina.meropay.common.exception.MeroPayException;
import com.rashiktimalsina.meropay.transaction.dto.TransferRequest;
import com.rashiktimalsina.meropay.transaction.repository.TransactionRepository;
import com.rashiktimalsina.meropay.user.entity.Role;
import com.rashiktimalsina.meropay.user.entity.User;
import com.rashiktimalsina.meropay.user.repository.UserRepository;
import com.rashiktimalsina.meropay.wallet.entity.Wallet;
import com.rashiktimalsina.meropay.wallet.repository.WalletRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import java.math.BigDecimal;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

@Testcontainers
@SpringBootTest(properties = {
        "app.jwt.secret=test-secret-key-that-is-at-least-32-bytes-long!!",
        "app.jwt.expiration=3600000",
        "khalti.secret-key=test-khalti-key",
        "spring.jpa.hibernate.ddl-auto=create-drop",
        "spring.jpa.show-sql=false"
})
class TransferAmountPrecisionTest {

    @Container
    @ServiceConnection
    static PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>("postgres:16-alpine");

    @Autowired private TransactionService transactionService;
    @Autowired private TransactionRepository transactionRepository;
    @Autowired private WalletRepository walletRepository;
    @Autowired private UserRepository userRepository;

    private Wallet sender;
    private Wallet receiver;

    @BeforeEach
    void setUp() {
        transactionRepository.deleteAll();
        walletRepository.deleteAll();
        userRepository.deleteAll();
        sender = createWallet("sender@test.com", "9800000001", "MPSENDER001", "100.00");
        receiver = createWallet("receiver@test.com", "9800000002", "MPRECEIVER1", "0.00");
    }

    @Test
    @DisplayName("transfer of 1.005: total money in the system must not change")
    void threeDecimalTransfer_doesNotCreateMoney() {
        try {
            transactionService.transfer("sender@test.com", transferOf("1.005"), UUID.randomUUID().toString());
        } catch (MeroPayException ignored) {

        }

        BigDecimal total = balanceOf(sender).add(balanceOf(receiver));
        assertEquals(0, total.compareTo(new BigDecimal("100.00")),
                "money created or lost! sender=" + balanceOf(sender)
                        + " receiver=" + balanceOf(receiver) + " total=" + total);
    }

    @Test
    @DisplayName("service rejects more than 2 decimals even when called without @Valid")
    void threeDecimalTransfer_isRejectedByService() {
        MeroPayException ex = assertThrows(MeroPayException.class,
                () -> transactionService.transfer("sender@test.com", transferOf("1.005"), UUID.randomUUID().toString()));

        assertEquals(ErrorCode.INVALID_AMOUNT, ex.getErrorCode());
        assertEquals(0, transactionRepository.count(), "no transaction must be saved");
    }

    @Test
    @DisplayName("up to 2 decimals still works")
    void twoDecimalTransfer_works() {
        transactionService.transfer("sender@test.com", transferOf("1.50"), UUID.randomUUID().toString());
        transactionService.transfer("sender@test.com", transferOf("1.5"), UUID.randomUUID().toString());

        assertEquals(0, balanceOf(sender).compareTo(new BigDecimal("97.00")));
        assertEquals(0, balanceOf(receiver).compareTo(new BigDecimal("3.00")));
    }


    private Wallet createWallet(String email, String phone, String walletNumber, String balance) {
        User user = userRepository.save(User.builder()
                .email(email)
                .password("not-used")
                .fullName("Test User")
                .phoneNumber(phone)
                .role(Role.ROLE_USER)
                .build());
        return walletRepository.save(Wallet.builder()
                .user(user)
                .walletNumber(walletNumber)
                .balance(new BigDecimal(balance))
                .build());
    }

    private TransferRequest transferOf(String amount) {
        TransferRequest request = new TransferRequest();
        request.setReceiverWalletNumber(receiver.getWalletNumber());
        request.setAmount(new BigDecimal(amount));
        return request;
    }

    private BigDecimal balanceOf(Wallet wallet) {
        return walletRepository.findById(wallet.getId()).orElseThrow().getBalance();
    }
}
