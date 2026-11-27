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

/**
 * Bug #4: an admin could freeze a wallet (active = false), but transfers never
 * checked the flag, so a frozen wallet could still send and receive money.
 */
@Testcontainers
@SpringBootTest(properties = {
        "app.jwt.secret=test-secret-key-that-is-at-least-32-bytes-long!!",
        "app.jwt.expiration=3600000",
        "khalti.secret-key=test-khalti-key",
        "spring.jpa.hibernate.ddl-auto=create-drop",
        "spring.jpa.show-sql=false"
})
class InactiveWalletTransferTest {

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
    @DisplayName("frozen sender cannot send money")
    void frozenSender_cannotTransfer() {
        freeze(sender);

        MeroPayException ex = assertThrows(MeroPayException.class,
                () -> transactionService.transfer("sender@test.com", transferOf("50.00"), UUID.randomUUID().toString()));

        assertEquals(ErrorCode.WALLET_INACTIVE, ex.getErrorCode());
        assertNoMoneyMoved();
    }

    @Test
    @DisplayName("nobody can send money to a frozen receiver")
    void frozenReceiver_cannotReceive() {
        freeze(receiver);

        MeroPayException ex = assertThrows(MeroPayException.class,
                () -> transactionService.transfer("sender@test.com", transferOf("50.00"), UUID.randomUUID().toString()));

        assertEquals(ErrorCode.WALLET_INACTIVE, ex.getErrorCode());
        assertNoMoneyMoved();
    }

    @Test
    @DisplayName("unfreezing the wallet allows transfers again")
    void unfrozenWallet_canTransferAgain() {
        freeze(sender);
        unfreeze(sender);

        transactionService.transfer("sender@test.com", transferOf("50.00"), UUID.randomUUID().toString());

        assertEquals(0, balanceOf(sender).compareTo(new BigDecimal("50.00")));
        assertEquals(0, balanceOf(receiver).compareTo(new BigDecimal("50.00")));
    }

    // ---------- helpers ----------

    private void assertNoMoneyMoved() {
        assertEquals(0, balanceOf(sender).compareTo(new BigDecimal("100.00")), "sender balance changed");
        assertEquals(0, balanceOf(receiver).compareTo(BigDecimal.ZERO), "receiver balance changed");
        assertEquals(0, transactionRepository.count(), "a transaction was saved");
    }

    // Same thing AdminService.toggleWalletStatus does.
    private void freeze(Wallet wallet) {
        setActive(wallet, false);
    }

    private void unfreeze(Wallet wallet) {
        setActive(wallet, true);
    }

    private void setActive(Wallet wallet, boolean active) {
        Wallet fresh = walletRepository.findById(wallet.getId()).orElseThrow();
        fresh.setActive(active);
        walletRepository.save(fresh);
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
