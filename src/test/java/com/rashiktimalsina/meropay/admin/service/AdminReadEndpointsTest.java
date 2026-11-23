package com.rashiktimalsina.meropay.admin.service;

import com.rashiktimalsina.meropay.transaction.dto.TransactionResponse;
import com.rashiktimalsina.meropay.transaction.entity.Transaction;
import com.rashiktimalsina.meropay.transaction.entity.TransactionStatus;
import com.rashiktimalsina.meropay.transaction.entity.TransactionType;
import com.rashiktimalsina.meropay.transaction.repository.TransactionRepository;
import com.rashiktimalsina.meropay.user.entity.Role;
import com.rashiktimalsina.meropay.user.entity.User;
import com.rashiktimalsina.meropay.user.repository.UserRepository;
import com.rashiktimalsina.meropay.wallet.dto.WalletResponse;
import com.rashiktimalsina.meropay.wallet.entity.Wallet;
import com.rashiktimalsina.meropay.wallet.repository.WalletRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import java.math.BigDecimal;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

// Bug #7: admin read methods touch lazy fields after the DB session is closed.
@Testcontainers
@SpringBootTest(properties = {
        "app.jwt.secret=test-secret-key-that-is-at-least-32-bytes-long!!",
        "app.jwt.expiration=3600000",
        "khalti.secret-key=test-khalti-key",
        "spring.jpa.hibernate.ddl-auto=create-drop",
        "spring.jpa.show-sql=false"
})
class AdminReadEndpointsTest {

    @Container
    @ServiceConnection
    static PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>("postgres:16-alpine");

    @Autowired private AdminService adminService;
    @Autowired private TransactionRepository transactionRepository;
    @Autowired private WalletRepository walletRepository;
    @Autowired private UserRepository userRepository;

    private User alice;
    private Wallet aliceWallet;
    private Wallet bobWallet;

    @BeforeEach
    void setUp() {
        transactionRepository.deleteAll();
        walletRepository.deleteAll();
        userRepository.deleteAll();
        alice = createUser("alice@test.com", "9800000001");
        aliceWallet = createWallet(alice, "MPWALLET001");
        bobWallet = createWallet(createUser("bob@test.com", "9800000002"), "MPWALLET002");
    }

    @Test
    @DisplayName("admin views a user's wallet -> owner email is returned")
    void getUserWallet_returnsOwner() {
        WalletResponse response = adminService.getUserWallet(alice.getId());

        assertEquals("alice@test.com", response.getOwnerEmail());
    }

    @Test
    @DisplayName("admin lists all transactions -> wallet numbers are returned")
    void getAllTransactions_returnsWalletNumbers() {
        saveTransfer("100.00", 1);

        Page<TransactionResponse> page = adminService.getAllTransactions(PageRequest.of(0, 10));

        assertEquals("MPWALLET001", page.getContent().get(0).getSenderWalletNumber());
        assertEquals("MPWALLET002", page.getContent().get(0).getReceiverWalletNumber());
    }

    @Test
    @DisplayName("fraud: large transaction -> it is listed")
    void flaggedLargeTransactions_listsBigTransfer() {
        saveTransfer("50000.00", 1);

        List<TransactionResponse> flagged = adminService.flaggedLargeTransactions();

        assertEquals(1, flagged.size());
        assertEquals("MPWALLET001", flagged.get(0).getSenderWalletNumber());
    }

    @Test
    @DisplayName("fraud: wallet sent 10 transfers -> it is listed")
    void flaggedHighFrequencyWallets_listsBusyWallet() {
        saveTransfer("10.00", 10);

        List<WalletResponse> flagged = adminService.flaggedHighFrequencyWallets();

        assertEquals(1, flagged.size());
        assertEquals("alice@test.com", flagged.get(0).getOwnerEmail());
    }

    // ---------- helpers ----------

    private void saveTransfer(String amount, int times) {
        for (int i = 0; i < times; i++) {
            transactionRepository.save(Transaction.builder()
                    .senderWallet(aliceWallet)
                    .receiverWallet(bobWallet)
                    .amount(new BigDecimal(amount))
                    .type(TransactionType.TRANSFER)
                    .status(TransactionStatus.SUCCESS)
                    .referenceNumber("REF" + System.nanoTime() + i)
                    .build());
        }
    }

    private User createUser(String email, String phone) {
        return userRepository.save(User.builder()
                .email(email)
                .password("not-used")
                .fullName("Test User")
                .phoneNumber(phone)
                .role(Role.ROLE_USER)
                .build());
    }

    private Wallet createWallet(User user, String walletNumber) {
        return walletRepository.save(Wallet.builder()
                .user(user)
                .walletNumber(walletNumber)
                .build());
    }
}
