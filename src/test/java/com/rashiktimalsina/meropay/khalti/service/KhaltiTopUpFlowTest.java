package com.rashiktimalsina.meropay.khalti.service;

import com.rashiktimalsina.meropay.common.exception.MeroPayException;
import com.rashiktimalsina.meropay.khalti.dto.KhaltiInitiateResponse;
import com.rashiktimalsina.meropay.khalti.dto.KhaltiVerifyResponse;
import com.rashiktimalsina.meropay.khalti.dto.TopUpRequest;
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
import org.springframework.http.ResponseEntity;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.web.client.RestTemplate;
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
import java.util.concurrent.atomic.AtomicBoolean;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;

/**
 * Bugs #5 and #6: the Khalti callback could never find the wallet (top-up never worked),
 * and nothing stopped the same callback from crediting twice.
 * Khalti itself is faked with @MockitoBean RestTemplate; the database is real (Testcontainers).
 */
@Testcontainers
@SpringBootTest(properties = {
        "app.jwt.secret=test-secret-key-that-is-at-least-32-bytes-long!!",
        "app.jwt.expiration=3600000",
        "khalti.secret-key=test-khalti-key",
        "spring.jpa.hibernate.ddl-auto=create-drop",
        "spring.jpa.show-sql=false"
})
class KhaltiTopUpFlowTest {

    @Container
    @ServiceConnection
    static PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>("postgres:16-alpine");

    private static final String EMAIL = "user@test.com";
    private static final String PIDX = "bZQLD9wRVWo4CdESSfuSsB";

    @MockitoBean private RestTemplate restTemplate;   // fake Khalti

    @Autowired private KhaltiService khaltiService;
    @Autowired private TransactionRepository transactionRepository;
    @Autowired private WalletRepository walletRepository;
    @Autowired private UserRepository userRepository;

    private Wallet wallet;

    @BeforeEach
    void setUp() {
        transactionRepository.deleteAll();
        walletRepository.deleteAll();
        userRepository.deleteAll();
        wallet = createWallet(EMAIL, "9800000001", "MPWALLET001", "0.00");
    }

    @Test
    @DisplayName("initiate Rs 100, Khalti says Completed -> wallet credited with Rs 100")
    void completedPayment_creditsTheRightWallet() {
        initiateTopUp("100.00");
        khaltiLookupReturns("Completed", 10000L);   // 10000 paisa = Rs 100

        khaltiService.verifyAndCredit(PIDX);

        assertBalance("100.00");
    }

    @Test
    @DisplayName("same callback twice -> credited only once (#6)")
    void sameCallbackTwice_creditsOnce() {
        initiateTopUp("100.00");
        khaltiLookupReturns("Completed", 10000L);

        khaltiService.verifyAndCredit(PIDX);
        khaltiService.verifyAndCredit(PIDX);   // replay

        assertBalance("100.00");
    }

    @Test
    @DisplayName("5 callbacks at the same time -> credited only once (#6)")
    void parallelCallbacks_creditOnce() throws Exception {
        initiateTopUp("100.00");
        khaltiLookupReturns("Completed", 10000L);

        ExecutorService pool = Executors.newFixedThreadPool(5);
        CountDownLatch startGun = new CountDownLatch(1);
        List<Future<?>> futures = new ArrayList<>();
        for (int i = 0; i < 5; i++) {
            futures.add(pool.submit(() -> {
                startGun.await();
                return khaltiService.verifyAndCredit(PIDX);
            }));
        }
        startGun.countDown();
        for (Future<?> f : futures) {
            try {
                f.get(30, TimeUnit.SECONDS);
            } catch (Exception ignored) {
                // a thread may fail; what matters is the final balance
            }
        }
        pool.shutdown();

        assertBalance("100.00");
    }

    @Test
    @DisplayName("Khalti paid amount differs from what we asked -> no credit")
    void amountMismatch_isNotCredited() {
        initiateTopUp("100.00");
        khaltiLookupReturns("Completed", 1000L);   // user paid only Rs 10

        assertThrows(MeroPayException.class, () -> khaltiService.verifyAndCredit(PIDX));

        assertBalance("0.00");
    }

    @Test
    @DisplayName("payment not completed at Khalti -> no credit")
    void notCompleted_isNotCredited() {
        initiateTopUp("100.00");
        khaltiLookupReturns("User canceled", 10000L);

        assertThrows(MeroPayException.class, () -> khaltiService.verifyAndCredit(PIDX));

        assertBalance("0.00");
    }

    @Test
    @DisplayName("unknown pidx (never initiated by us) -> no credit")
    void unknownPidx_isNotCredited() {
        khaltiLookupReturns("Completed", 10000L);

        assertThrows(MeroPayException.class, () -> khaltiService.verifyAndCredit("someone-elses-pidx"));

        assertBalance("0.00");
    }

    @Test
    @DisplayName("Khalti lookup runs with no DB transaction open (#10)")
    void khaltiLookup_runsOutsideDbTransaction() {
        initiateTopUp("100.00");
        KhaltiVerifyResponse lookup = new KhaltiVerifyResponse();
        lookup.setPidx(PIDX);
        lookup.setStatus("Completed");
        lookup.setAmount(10000L);
        AtomicBoolean txOpenDuringHttpCall = new AtomicBoolean();
        when(restTemplate.postForEntity(anyString(), any(), eq(KhaltiVerifyResponse.class)))
                .thenAnswer(call -> {
                    txOpenDuringHttpCall.set(TransactionSynchronizationManager.isActualTransactionActive());
                    return ResponseEntity.ok(lookup);
                });

        khaltiService.verifyAndCredit(PIDX);

        assertFalse(txOpenDuringHttpCall.get(),
                "DB transaction (and row lock + connection) was held while waiting for Khalti");
        assertBalance("100.00");
    }

    // ---------- helpers ----------

    private void initiateTopUp(String amount) {
        KhaltiInitiateResponse khaltiResponse = new KhaltiInitiateResponse();
        khaltiResponse.setPidx(PIDX);
        khaltiResponse.setPaymentUrl("https://test-pay.khalti.com/?pidx=" + PIDX);
        when(restTemplate.postForEntity(anyString(), any(), eq(KhaltiInitiateResponse.class)))
                .thenReturn(ResponseEntity.ok(khaltiResponse));

        TopUpRequest request = new TopUpRequest();
        request.setAmount(new BigDecimal(amount));
        khaltiService.initiateTopUp(EMAIL, request);
    }

    private void khaltiLookupReturns(String status, long amountInPaisa) {
        KhaltiVerifyResponse lookup = new KhaltiVerifyResponse();
        lookup.setPidx(PIDX);
        lookup.setStatus(status);
        lookup.setAmount(amountInPaisa);
        lookup.setTransactionId("KHALTI-TXN-1");
        when(restTemplate.postForEntity(anyString(), any(), eq(KhaltiVerifyResponse.class)))
                .thenReturn(ResponseEntity.ok(lookup));
    }

    private void assertBalance(String expected) {
        BigDecimal actual = walletRepository.findById(wallet.getId()).orElseThrow().getBalance();
        assertEquals(0, actual.compareTo(new BigDecimal(expected)),
                "expected balance " + expected + " but was " + actual);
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
