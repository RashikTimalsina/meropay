package com.rashiktimalsina.meropay.admin.controller;

import com.rashiktimalsina.meropay.admin.service.AdminService;
import com.rashiktimalsina.meropay.common.response.ApiResponse;
import com.rashiktimalsina.meropay.transaction.dto.TransactionResponse;
import com.rashiktimalsina.meropay.user.dto.UserResponse;
import com.rashiktimalsina.meropay.wallet.dto.WalletResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/**
 * @author RashikTimalsina
 * @created 03/06/2026
 */

@RestController
@RequestMapping("/api/v1/admin")
@RequiredArgsConstructor
@PreAuthorize("hasRole('ROLE_ADMIN')")
public class AdminController {

    private final AdminService adminService;

    @GetMapping("/users")
    public ResponseEntity<ApiResponse<Page<UserResponse>>> getAllUsers(
            @PageableDefault(size = 10) Pageable pageable) {
        return ResponseEntity.ok(
                ApiResponse.success("Users fetched", adminService.getAllUsers(pageable)));
    }

    @GetMapping("/users/{userId}/wallet")
    public ResponseEntity<ApiResponse<WalletResponse>> getUserWallet(
            @PathVariable Long userId) {
        return ResponseEntity.ok(
                ApiResponse.success("Wallet fetched", adminService.getUserWallet(userId)));
    }

    @PatchMapping("/users/{userId}/toggle")
    public ResponseEntity<ApiResponse<String>> toggleUserStatus(
            @PathVariable Long userId) {
        return ResponseEntity.ok(
                ApiResponse.success(adminService.toggleUserStatus(userId)));
    }

    @PatchMapping("/wallets/{walletId}/toggle")
    public ResponseEntity<ApiResponse<String>> toggleWalletStatus(
            @PathVariable Long walletId) {
        return ResponseEntity.ok(
                ApiResponse.success(adminService.toggleWalletStatus(walletId)));
    }

    @GetMapping("/transactions")
    public ResponseEntity<ApiResponse<Page<TransactionResponse>>> getAllTransactions(
            @PageableDefault(size = 10) Pageable pageable) {
        return ResponseEntity.ok(
                ApiResponse.success("Transactions fetched",
                        adminService.getAllTransactions(pageable)));
    }

    @GetMapping("/fraud/large-transactions")
    public ResponseEntity<ApiResponse<List<TransactionResponse>>> flaggedLargeTransactions() {
        return ResponseEntity.ok(
                ApiResponse.success("Flagged transactions",
                        adminService.flaggedLargeTransactions()));
    }

    @GetMapping("/fraud/high-frequency")
    public ResponseEntity<ApiResponse<List<WalletResponse>>> flaggedHighFrequencyWallets() {
        return ResponseEntity.ok(
                ApiResponse.success("High frequency wallets",
                        adminService.flaggedHighFrequencyWallets()));
    }
}