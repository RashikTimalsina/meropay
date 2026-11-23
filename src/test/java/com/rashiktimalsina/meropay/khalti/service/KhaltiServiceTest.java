package com.rashiktimalsina.meropay.khalti.service;

import com.rashiktimalsina.meropay.common.exception.ErrorCode;
import com.rashiktimalsina.meropay.common.exception.MeroPayException;
import com.rashiktimalsina.meropay.khalti.dto.TopUpRequest;
import com.rashiktimalsina.meropay.transaction.repository.TransactionRepository;
import com.rashiktimalsina.meropay.wallet.entity.Wallet;
import com.rashiktimalsina.meropay.wallet.repository.WalletRepository;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.web.client.RestTemplate;

import java.math.BigDecimal;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class KhaltiServiceTest {

    @Mock private WalletRepository walletRepository;
    @Mock private TransactionRepository transactionRepository;
    @Mock private RestTemplate restTemplate;

    @InjectMocks private KhaltiService khaltiService;

    @Test
    @DisplayName("initiateTopUp - frozen wallet is rejected and Khalti is never called")
    void initiateTopUp_frozenWallet_isRejected() {
        Wallet frozen = Wallet.builder()
                .id(1L)
                .walletNumber("MP1234567890")
                .balance(BigDecimal.ZERO)
                .active(false)
                .build();
        when(walletRepository.findByUserEmail("rashik@test.com")).thenReturn(Optional.of(frozen));

        TopUpRequest request = new TopUpRequest();
        request.setAmount(new BigDecimal("100.00"));

        MeroPayException ex = assertThrows(MeroPayException.class,
                () -> khaltiService.initiateTopUp("rashik@test.com", request));

        assertEquals(ErrorCode.WALLET_INACTIVE, ex.getErrorCode());
        verifyNoInteractions(restTemplate);   // no payment was started at Khalti
    }
}
