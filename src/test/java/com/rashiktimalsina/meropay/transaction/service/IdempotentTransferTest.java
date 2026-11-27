package com.rashiktimalsina.meropay.transaction.service;

import com.rashiktimalsina.meropay.common.exception.ErrorCode;
import com.rashiktimalsina.meropay.common.exception.MeroPayException;
import com.rashiktimalsina.meropay.transaction.dto.TransactionResponse;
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
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

// Bug #12: a retried transfer (same Idempotency-Key) must move money only once.
@Testcontainers
@SpringBootTest(properties = {
        "app.jwt.secret=test-secret-key-that-is-at-least-32-bytes-long!!",
        "app.jwt.expiration=3600000",
        "khalti.secret-key=test-khalti-key",
        "spring.jpa.hibernate.ddl-auto=create-drop",
        "spring.jpa.show-sql=false"
})
class IdempotentTransferTest {

    @Container
    @ServiceConnection
    static PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>("postgres:16-alpine");

    private static final String KEY = "7f3c9a2e-retry-key";

    @Autowired private TransactionService transactionService;
    @Autowired private TransactionRepository transactionRepository;
    @Autowired private WalletRepository walletRepository;
    @Autowired private UserRepository userRepository;

    private Wallet sender;
    private Wallet receiver;
    private Wallet otherSender;

    @BeforeEach
    void setUp() {
        transactionRepository.deleteAll();
        walletRepository.deleteAll();
        userRepository.deleteAll();
        sender = createWallet("sender@test.com", "9800000001", "MPWALLET001", "5000.00");
        receiver = createWallet("receiver@test.com", "9800000002", "MPWALLET002", "0.00");
        otherSender = createWallet("other@test.com", "9800000003", "MPWALLET003", "5000.00");
    }

    @Test
    @DisplayName("same key sent twice (retry) -> money moves once, same answer both times")
    void retryWithSameKey_movesMoneyOnce() {
        TransactionResponse first = transactionService.transfer("sender@test.com", transfer("1000.00"), KEY);
        TransactionResponse retry = transactionService.transfer("sender@test.com", transfer("1000.00"), KEY);

        assertEquals(first.getReferenceNumber(), retry.getReferenceNumber());
        assertBalance(sender, "4000.00");
        assertBalance(receiver, "1000.00");
        assertEquals(1, transactionRepository.count());
    }

    @Test
    @DisplayName("5 requests with the same key at the same moment -> money moves once")
    void parallelSameKey_movesMoneyOnce() throws Exception {
        ExecutorService pool = Executors.newFixedThreadPool(5);
        CountDownLatch startGun = new CountDownLatch(1);
        List<Future<?>> futures = new ArrayList<>();
        for (int i = 0; i < 5; i++) {
            futures.add(pool.submit(() -> {
                startGun.await();
                return transactionService.transfer("sender@test.com", transfer("1000.00"), KEY);
            }));
        }
        startGun.countDown();
        for (Future<?> f : futures) {
            try {
                f.get(30, TimeUnit.SECONDS);
            } catch (Exception ignored) {
                // a request may be rejected; what matters is the money
            }
        }
        pool.shutdown();

        assertBalance(sender, "4000.00");
        assertBalance(receiver, "1000.00");
        assertEquals(1, transactionRepository.count());
    }

    @Test
    @DisplayName("same key but a different amount -> rejected, no money moves")
    void sameKeyDifferentAmount_isRejected() {
        transactionService.transfer("sender@test.com", transfer("1000.00"), KEY);

        MeroPayException ex = assertThrows(MeroPayException.class,
                () -> transactionService.transfer("sender@test.com", transfer("2000.00"), KEY));

        assertEquals(ErrorCode.IDEMPOTENCY_KEY_REUSED, ex.getErrorCode());
        assertBalance(sender, "4000.00");
    }

    @Test
    @DisplayName("different keys -> two real transfers")
    void differentKeys_areTwoTransfers() {
        transactionService.transfer("sender@test.com", transfer("1000.00"), "key-1");
        transactionService.transfer("sender@test.com", transfer("1000.00"), "key-2");

        assertBalance(sender, "3000.00");
        assertBalance(receiver, "2000.00");
    }

    @Test
    @DisplayName("two different senders using the same key -> both transfers happen")
    void sameKeyDifferentSenders_bothHappen() {
        transactionService.transfer("sender@test.com", transfer("1000.00"), KEY);
        transactionService.transfer("other@test.com", transfer("1000.00"), KEY);

        assertBalance(sender, "4000.00");
        assertBalance(otherSender, "4000.00");
        assertBalance(receiver, "2000.00");
    }

    @Test
    @DisplayName("blank or too long key -> rejected")
    void badKey_isRejected() {
        assertThrows(MeroPayException.class,
                () -> transactionService.transfer("sender@test.com", transfer("10.00"), " "));
        assertThrows(MeroPayException.class,
                () -> transactionService.transfer("sender@test.com", transfer("10.00"), "k".repeat(65)));
        assertBalance(sender, "5000.00");
    }

    // ---------- helpers ----------

    private TransferRequest transfer(String amount) {
        TransferRequest request = new TransferRequest();
        request.setReceiverWalletNumber(receiver.getWalletNumber());
        request.setAmount(new BigDecimal(amount));
        return request;
    }

    private void assertBalance(Wallet wallet, String expected) {
        BigDecimal actual = walletRepository.findById(wallet.getId()).orElseThrow().getBalance();
        assertEquals(0, actual.compareTo(new BigDecimal(expected)),
                wallet.getWalletNumber() + " expected " + expected + " but was " + actual);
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
}
