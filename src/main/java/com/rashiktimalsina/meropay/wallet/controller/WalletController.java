package com.rashiktimalsina.meropay.wallet.controller;

import com.rashiktimalsina.meropay.common.response.ApiResponse;
import com.rashiktimalsina.meropay.wallet.dto.WalletResponse;
import com.rashiktimalsina.meropay.wallet.service.WalletService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/wallet")
@RequiredArgsConstructor
public class WalletController {

    private final WalletService walletService;

    @PostMapping("/create")
    public ResponseEntity<ApiResponse<WalletResponse>> createWallet(
            @AuthenticationPrincipal UserDetails userDetails) {
        WalletResponse response = walletService.createWallet(userDetails.getUsername());
        return ResponseEntity
                .status(HttpStatus.CREATED)
                .body(ApiResponse.success("Wallet created successfully", response));
    }

    @GetMapping("/me")
    public ResponseEntity<ApiResponse<WalletResponse>> getMyWallet(
            @AuthenticationPrincipal UserDetails userDetails) {
        WalletResponse response = walletService.getMyWallet(userDetails.getUsername());
        return ResponseEntity.ok(ApiResponse.success("Wallet fetched successfully", response));
    }
}