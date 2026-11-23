package com.rashiktimalsina.meropay.admin.service;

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
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import java.math.BigDecimal;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

/**
 * Bug #20: AdminService.toggleWalletStatus read the wallet WITHOUT a lock.
 * Hibernate's UPDATE writes every column, so if a transfer changed the balance
 * in between, the admin's save wrote the OLD balance back and undid the transfer.
 */
@Testcontainers
@SpringBootTest(properties = {
        "app.jwt.secret=test-secret-key-that-is-at-least-32-bytes-long!!",
        "app.jwt.expiration=3600000",
        "khalti.secret-key=test-khalti-key",
        "spring.jpa.hibernate.ddl-auto=create-drop",
        "spring.jpa.show-sql=false"
})
class AdminWalletToggleConcurrencyTest {

    @Container
    @ServiceConnection
    static PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>("postgres:16-alpine");

    @Autowired private AdminService adminService;
    @Autowired private WalletRepository walletRepository;
    @Autowired private TransactionRepository transactionRepository;
    @Autowired private UserRepository userRepository;
    @Autowired private PlatformTransactionManager transactionManager;

    private Wallet wallet;

    @BeforeEach
    void setUp() {
        transactionRepository.deleteAll();
        walletRepository.deleteAll();
        userRepository.deleteAll();
        wallet = createWallet("user@test.com", "9800000001", "MPWALLET001", "100.00");
    }

    @Test
    @DisplayName("admin freeze during a running transfer must not undo the balance change")
    void freezeDuringTransfer_keepsNewBalance() throws Exception {
        ExecutorService pool = Executors.newFixedThreadPool(2);
        CountDownLatch transferHasLock = new CountDownLatch(1);
        TransactionTemplate tx = new TransactionTemplate(transactionManager);

        // Thread 1 acts like TransactionService.transfer: lock the wallet,
        // take Rs 50 out, then hold the lock a little before committing.
        Future<?> transfer = pool.submit(() -> tx.executeWithoutResult(status -> {
            Wallet locked = walletRepository.findByIdForUpdate(wallet.getId()).orElseThrow();
            locked.setBalance(locked.getBalance().subtract(new BigDecimal("50.00")));
            walletRepository.saveAndFlush(locked);   // UPDATE sent, row lock held
            transferHasLock.countDown();
            sleep(1500);                              // admin runs during this time
        }));                                          // commit: balance = 50

        transferHasLock.await(10, TimeUnit.SECONDS);

        // Thread 2: the admin freezes the same wallet while the transfer is still running.
        Future<String> freeze = pool.submit(() -> adminService.toggleWalletStatus(wallet.getId()));

        transfer.get(30, TimeUnit.SECONDS);
        freeze.get(30, TimeUnit.SECONDS);
        pool.shutdown();

        Wallet result = walletRepository.findById(wallet.getId()).orElseThrow();
        assertFalse(result.isActive(), "wallet should be frozen");
        assertEquals(0, result.getBalance().compareTo(new BigDecimal("50.00")),
                "transfer was undone by the admin freeze! balance = " + result.getBalance());
    }

    // ---------- helpers ----------

    private static void sleep(long millis) {
        try {
            Thread.sleep(millis);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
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
