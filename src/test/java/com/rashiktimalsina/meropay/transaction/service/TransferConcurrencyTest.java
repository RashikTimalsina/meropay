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
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Integration test: runs against a real PostgreSQL started in Docker by Testcontainers.
 * Race conditions need real database locks, so they cannot be tested with Mockito.
 */
@Testcontainers
@SpringBootTest(properties = {
        "app.jwt.secret=test-secret-key-that-is-at-least-32-bytes-long!!",
        "app.jwt.expiration=3600000",
        "khalti.secret-key=test-khalti-key",
        "spring.jpa.hibernate.ddl-auto=create-drop",
        "spring.jpa.show-sql=false"
})
class TransferConcurrencyTest {

    @Container
    @ServiceConnection
    static PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>("postgres:16-alpine");

    private static final int THREADS = 10;

    @Autowired private TransactionService transactionService;
    @Autowired private TransactionRepository transactionRepository;
    @Autowired private WalletRepository walletRepository;
    @Autowired private UserRepository userRepository;

    @BeforeEach
    void cleanDatabase() {
        transactionRepository.deleteAll();
        walletRepository.deleteAll();
        userRepository.deleteAll();
    }

    @Test
    @DisplayName("10 parallel transfers of Rs 20 from Rs 100: exactly 5 succeed, balance never negative")
    void parallelTransfers_neverSpendMoreThanBalance() throws Exception {
        Wallet sender = createWallet("sender@test.com", "9800000001", "MPSENDER001", "100.00");
        Wallet receiver = createWallet("receiver@test.com", "9800000002", "MPRECEIVER1", "0.00");

        AtomicInteger succeeded = new AtomicInteger();
        AtomicInteger insufficient = new AtomicInteger();

        runInParallel(THREADS, i -> {
            try {
                transactionService.transfer("sender@test.com", transferTo(receiver, "20.00"), UUID.randomUUID().toString());
                succeeded.incrementAndGet();
            } catch (MeroPayException e) {
                if (e.getErrorCode() == ErrorCode.INSUFFICIENT_BALANCE) {
                    insufficient.incrementAndGet();
                } else {
                    throw e;
                }
            }
        });

        BigDecimal senderBalance = balanceOf(sender);
        BigDecimal receiverBalance = balanceOf(receiver);

        assertEquals(5, succeeded.get(), "only Rs 100 / Rs 20 = 5 transfers can succeed");
        assertEquals(5, insufficient.get());
        assertEquals(0, senderBalance.compareTo(BigDecimal.ZERO), "sender balance: " + senderBalance);
        assertEquals(0, receiverBalance.compareTo(new BigDecimal("100.00")), "receiver balance: " + receiverBalance);
        assertEquals(5, transactionRepository.count());
    }

    @Test
    @DisplayName("A->B and B->A at the same time: no deadlock, total money unchanged")
    void oppositeTransfers_doNotDeadlock_andKeepTotal() throws Exception {
        Wallet a = createWallet("a@test.com", "9800000003", "MPWALLETAAA", "1000.00");
        Wallet b = createWallet("b@test.com", "9800000004", "MPWALLETBBB", "1000.00");

        runInParallel(THREADS, i -> {
            if (i % 2 == 0) {
                transactionService.transfer("a@test.com", transferTo(b, "10.00"), UUID.randomUUID().toString());
            } else {
                transactionService.transfer("b@test.com", transferTo(a, "10.00"), UUID.randomUUID().toString());
            }
        });

        BigDecimal total = balanceOf(a).add(balanceOf(b));
        assertEquals(0, total.compareTo(new BigDecimal("2000.00")), "money created or lost, total: " + total);
        assertEquals(THREADS, transactionRepository.count());
    }



    @FunctionalInterface
    private interface Task {
        void run(int index) throws Exception;
    }

    /** Starts all tasks at the same moment, waits for all, and rethrows the first unexpected error. */
    private void runInParallel(int count, Task task) throws Exception {
        ExecutorService pool = Executors.newFixedThreadPool(count);
        CountDownLatch startGun = new CountDownLatch(1);
        List<Future<?>> futures = new ArrayList<>();

        for (int i = 0; i < count; i++) {
            final int index = i;
            futures.add(pool.submit(() -> {
                startGun.await();          // every thread waits here
                task.run(index);
                return null;
            }));
        }
        startGun.countDown();              //  all start together

        // Wait for ALL tasks before failing, so no thread keeps writing into the next test.
        Exception firstError = null;
        for (Future<?> f : futures) {
            try {
                f.get(30, TimeUnit.SECONDS);
            } catch (Exception e) {
                if (firstError == null) firstError = e;
            }
        }
        pool.shutdown();
        if (firstError != null) throw firstError;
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

    private TransferRequest transferTo(Wallet receiver, String amount) {
        TransferRequest request = new TransferRequest();
        request.setReceiverWalletNumber(receiver.getWalletNumber());
        request.setAmount(new BigDecimal(amount));
        return request;
    }

    private BigDecimal balanceOf(Wallet wallet) {
        return walletRepository.findById(wallet.getId()).orElseThrow().getBalance();
    }
}
