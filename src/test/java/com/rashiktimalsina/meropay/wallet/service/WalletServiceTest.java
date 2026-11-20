package com.rashiktimalsina.meropay.wallet.service;

import com.rashiktimalsina.meropay.common.exception.ErrorCode;
import com.rashiktimalsina.meropay.common.exception.MeroPayException;
import com.rashiktimalsina.meropay.user.entity.User;
import com.rashiktimalsina.meropay.user.repository.UserRepository;
import com.rashiktimalsina.meropay.wallet.dto.WalletResponse;
import com.rashiktimalsina.meropay.wallet.entity.Wallet;
import com.rashiktimalsina.meropay.wallet.repository.WalletRepository;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * @author RashikTimalsina
 * @created 15/07/2026
 */


@ExtendWith(MockitoExtension.class)
public class WalletServiceTest {

    @Mock
    private WalletRepository walletRepository;

    @Mock
    private UserRepository userRepository;

    @InjectMocks
    private WalletService walletService;


    @Test
    @DisplayName("createWallet- should throw exception when user not found")
    void createWallet_shouldThrowException_whenUserNotFound(){


        // Arrange
        when(userRepository.findByEmail("rashik@test.com"))
                .thenReturn(Optional.empty());

        // Act & Assert
        assertThrows(MeroPayException.class, () ->
                walletService.createWallet("rashik@test.com")
        );
    }

    @Test
    @DisplayName("createWallet - should throw exception when wallet already exists")
    void createWallet_shouldThrowException_whenWalletAlreadyExists() {

        // Arrange
        User user = User.builder()
                .id(1L)
                .email("rashik@test.com")
                .build();

        when(userRepository.findByEmail("rashik@test.com"))
                .thenReturn(Optional.of(user));

        when(walletRepository.existsByUserId(1L))
                .thenReturn(true);

        // Act & Assert
        assertThrows(MeroPayException.class, () ->
                walletService.createWallet("rashik@test.com")
        );
    }

    @Test
    @DisplayName("createWallet - should create wallet successfully")
    void createWallet_shouldCreateWallet_successfully() {

        // Arrange
        User user = User.builder()
                .id(1L)
                .email("rashik@test.com")
                .fullName("Rashik Timalsina")
                .build();

        when(userRepository.findByEmail("rashik@test.com"))
                .thenReturn(Optional.of(user));

        when(walletRepository.existsByUserId(1L))
                .thenReturn(false);

        when(walletRepository.save(any(Wallet.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

        // Act
        WalletResponse response = walletService.createWallet("rashik@test.com");

        // Assert
        assertNotNull(response);
        assertNotNull(response.getWalletNumber());
        assertTrue(response.getWalletNumber().startsWith("MP"));
        assertEquals("rashik@test.com", response.getOwnerEmail());
        assertEquals("Rashik Timalsina", response.getOwnerName());
        verify(walletRepository).save(any(Wallet.class));
    }


    @Test
    @DisplayName("getMyWallet - should return wallet successfully")
    void getMyWallet_shouldReturnWallet_successfully() {

        // Arrange
        User user = User.builder()
                .id(1L)
                .email("rashik@test.com")
                .fullName("Rashik Timalsina")
                .build();

        Wallet wallet = Wallet.builder()
                .id(1L)
                .walletNumber("MP1234567890")
                .balance(java.math.BigDecimal.ZERO)
                .user(user)
                .build();

        when(walletRepository.findByUserEmail("rashik@test.com"))
                .thenReturn(Optional.of(wallet));

        // Act
        WalletResponse response = walletService.getMyWallet("rashik@test.com");

        // Assert
        assertNotNull(response);
        assertEquals("MP1234567890", response.getWalletNumber());
        assertEquals("rashik@test.com", response.getOwnerEmail());
    }

    @Test
    @DisplayName("getMyWallet - should throw exception when wallet not found")
    void getMyWallet_shouldThrowException_whenWalletNotFound() {

        // Arrange
        when(walletRepository.findByUserEmail("rashik@test.com"))
                .thenReturn(Optional.empty());

        // Act & Assert
        MeroPayException exception = assertThrows(MeroPayException.class, () ->
                walletService.getMyWallet("rashik@test.com")
        );

        assertEquals(ErrorCode.WALLET_NOT_FOUND, exception.getErrorCode());
    }

}
