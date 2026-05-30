package com.rashiktimalsina.meropay.wallet.service;

import com.rashiktimalsina.meropay.common.exception.ErrorCode;
import com.rashiktimalsina.meropay.common.exception.MeroPayException;
import com.rashiktimalsina.meropay.user.entity.User;
import com.rashiktimalsina.meropay.user.repository.UserRepository;
import com.rashiktimalsina.meropay.wallet.dto.WalletResponse;
import com.rashiktimalsina.meropay.wallet.entity.Wallet;
import com.rashiktimalsina.meropay.wallet.repository.WalletRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

@Slf4j
@Service
@RequiredArgsConstructor
public class WalletService {

    private final WalletRepository walletRepository;
    private final UserRepository userRepository;

    @Transactional
    public WalletResponse createWallet(String email) {
        User user = userRepository.findByEmail(email)
                .orElseThrow(() -> new MeroPayException(ErrorCode.USER_NOT_FOUND));

        if (walletRepository.existsByUserId(user.getId())) {
            throw new MeroPayException(ErrorCode.WALLET_ALREADY_EXISTS,
                    "Wallet already exists for this user");
        }

        Wallet wallet = Wallet.builder()
                .user(user)
                .walletNumber(generateWalletNumber())
                .build();

        walletRepository.save(wallet);
        log.info("Wallet created for user: {}", email);

        return mapToResponse(wallet);
    }

    @Transactional(readOnly = true)
    public WalletResponse getMyWallet(String email) {
        Wallet wallet = walletRepository.findByUserEmail(email)
                .orElseThrow(() -> new MeroPayException(ErrorCode.WALLET_ALREADY_EXISTS));
        return mapToResponse(wallet);
    }

    private String generateWalletNumber() {
        return "MP" + UUID.randomUUID()
                .toString()
                .replace("-", "")
                .substring(0, 10)
                .toUpperCase();
    }

    private WalletResponse mapToResponse(Wallet wallet) {
        return WalletResponse.builder()
                .id(wallet.getId())
                .walletNumber(wallet.getWalletNumber())
                .balance(wallet.getBalance())
                .active(wallet.isActive())
                .ownerEmail(wallet.getUser().getEmail())
                .ownerName(wallet.getUser().getFullName())
                .createdAt(wallet.getCreatedAt())
                .build();
    }
}