package com.rashiktimalsina.meropay.admin.service;

import com.rashiktimalsina.meropay.transaction.dto.TransactionResponse;
import com.rashiktimalsina.meropay.transaction.entity.Transaction;
import com.rashiktimalsina.meropay.transaction.entity.TransactionStatus;
import com.rashiktimalsina.meropay.transaction.entity.TransactionType;
import com.rashiktimalsina.meropay.transaction.repository.TransactionRepository;
import com.rashiktimalsina.meropay.transaction.service.TransactionService;
import com.rashiktimalsina.meropay.user.entity.Role;
import com.rashiktimalsina.meropay.user.entity.User;
import com.rashiktimalsina.meropay.user.repository.UserRepository;
import com.rashiktimalsina.meropay.wallet.dto.WalletResponse;
import com.rashiktimalsina.meropay.wallet.entity.Wallet;
import com.rashiktimalsina.meropay.wallet.repository.WalletRepository;
import jakarta.persistence.EntityManagerFactory;
import org.hibernate.SessionFactory;
import org.hibernate.stat.Statistics;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.data.domain.PageRequest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

// Bug #11: fraud checks loaded whole tables, ran findAll() in a loop, had no time window,
// and transaction lists loaded wallets one by one (N+1).
@Testcontainers
@SpringBootTest(properties = {
        "app.jwt.secret=test-secret-key-that-is-at-least-32-bytes-long!!",
        "app.jwt.expiration=3600000",
        "khalti.secret-key=test-khalti-key",
        "spring.jpa.hibernate.ddl-auto=create-drop",
        "spring.jpa.show-sql=false",
        "spring.jpa.properties.hibernate.generate_statistics=true"
})
class AdminFraudQueriesTest {

    @Container
    @ServiceConnection
    static PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>("postgres:16-alpine");

    @Autowired private AdminService adminService;
    @Autowired private TransactionService transactionService;
    @Autowired private TransactionRepository transactionRepository;
    @Autowired private WalletRepository walletRepository;
    @Autowired private UserRepository userRepository;
    @Autowired private JdbcTemplate jdbc;
    @Autowired private EntityManagerFactory emf;

    private Statistics stats;
    private final List<Wallet> wallets = new ArrayList<>();

    @BeforeEach
    void setUp() {
        transactionRepository.deleteAll();
        walletRepository.deleteAll();
        userRepository.deleteAll();
        wallets.clear();
        for (int i = 0; i < 8; i++) {
            wallets.add(createWallet(i));
        }
        stats = emf.unwrap(SessionFactory.class).getStatistics();
    }

    @Test
    @DisplayName("high frequency: only wallets busy in the last 24h, in at most 2 SQL queries")
    void highFrequency_recentOnly_fewQueries() {
        send(wallets.get(0), wallets.get(1), "10.00", TransactionStatus.SUCCESS, 12);   // busy now
        send(wallets.get(2), wallets.get(1), "10.00", TransactionStatus.SUCCESS, 12);   // busy, but 2 days ago
        makeOld(wallets.get(2), 2);
        send(wallets.get(3), wallets.get(1), "10.00", TransactionStatus.SUCCESS, 2);    // quiet

        stats.clear();
        List<WalletResponse> flagged = adminService.flaggedHighFrequencyWallets();

        assertEquals(List.of("MPWALLET0"), flagged.stream().map(WalletResponse::getWalletNumber).toList());
        assertAtMostQueries(2);
    }

    @Test
    @DisplayName("large transactions: only recent SUCCESS ones; table is not loaded into memory")
    void largeTransactions_recentOnly_noFullTableLoad() {
        send(wallets.get(0), wallets.get(1), "60000.00", TransactionStatus.SUCCESS, 1);  // flagged
        send(wallets.get(2), wallets.get(3), "60000.00", TransactionStatus.SUCCESS, 1);  // too old
        makeOld(wallets.get(2), 40);
        send(wallets.get(4), wallets.get(5), "60000.00", TransactionStatus.FAILED, 1);   // failed
        for (int i = 0; i < 8; i++) {
            send(wallets.get(i), wallets.get((i + 1) % 8), "100.00", TransactionStatus.SUCCESS, 3); // small
        }

        stats.clear();
        List<TransactionResponse> flagged = adminService.flaggedLargeTransactions();

        assertEquals(1, flagged.size());
        assertEquals("MPWALLET0", flagged.get(0).getSenderWalletNumber());
        long transactionsLoaded = stats.getEntityStatistics(Transaction.class.getName()).getLoadCount();
        assertEquals(1, transactionsLoaded, "loaded every transaction into memory to filter in Java");
        assertAtMostQueries(1);
    }

    @Test
    @DisplayName("admin transaction list: wallets come in the same query (no N+1)")
    void adminTransactionList_noNPlusOne() {
        for (int i = 0; i < 8; i++) {
            send(wallets.get(i), wallets.get((i + 1) % 8), "100.00", TransactionStatus.SUCCESS, 1);
        }

        stats.clear();
        adminService.getAllTransactions(PageRequest.of(0, 10));

        assertAtMostQueries(2);   // 1 for the page + 1 count query
    }

    @Test
    @DisplayName("my transactions: wallets come in the same query (no N+1)")
    void myTransactions_noNPlusOne() {
        for (int i = 1; i < 8; i++) {
            send(wallets.get(0), wallets.get(i), "100.00", TransactionStatus.SUCCESS, 1);
        }

        stats.clear();
        transactionService.getMyTransactions("user0@test.com", PageRequest.of(0, 10));

        assertAtMostQueries(3);   // 1 for my wallet + 1 for the page + 1 count query
    }

    // ---------- helpers ----------

    private void assertAtMostQueries(long max) {
        long queries = stats.getPrepareStatementCount();
        assertTrue(queries <= max, "expected at most " + max + " SQL queries but Hibernate ran " + queries);
    }

    private void send(Wallet from, Wallet to, String amount, TransactionStatus status, int times) {
        for (int i = 0; i < times; i++) {
            transactionRepository.save(Transaction.builder()
                    .senderWallet(from)
                    .receiverWallet(to)
                    .amount(new BigDecimal(amount))
                    .type(TransactionType.TRANSFER)
                    .status(status)
                    .referenceNumber("REF" + System.nanoTime() + i)
                    .build());
        }
    }

    private void makeOld(Wallet sender, int daysAgo) {
        jdbc.update("UPDATE transactions SET created_at = now() - make_interval(days => ?) "
                + "WHERE sender_wallet_id = ?", daysAgo, sender.getId());
    }

    private Wallet createWallet(int i) {
        User user = userRepository.save(User.builder()
                .email("user" + i + "@test.com")
                .password("not-used")
                .fullName("User " + i)
                .phoneNumber("980000000" + i)
                .role(Role.ROLE_USER)
                .build());
        return walletRepository.save(Wallet.builder()
                .user(user)
                .walletNumber("MPWALLET" + i)
                .build());
    }
}
