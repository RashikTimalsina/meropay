package com.rashiktimalsina.meropay.khalti.controller;

import com.rashiktimalsina.meropay.common.response.ApiResponse;
import com.rashiktimalsina.meropay.khalti.dto.KhaltiInitiateResponse;
import com.rashiktimalsina.meropay.khalti.dto.TopUpRequest;
import com.rashiktimalsina.meropay.khalti.service.KhaltiService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.web.bind.annotation.*;

/**
 * @author RashikTimalsina
 * @created 03/06/2026
 */

@RestController
@RequestMapping("/api/v1/khalti")
@RequiredArgsConstructor
public class KhaltiController {

    private final KhaltiService khaltiService;

    @PostMapping("/initiate")
    public ResponseEntity<ApiResponse<KhaltiInitiateResponse>> initiateTopUp(
            @AuthenticationPrincipal UserDetails userDetails,
            @Valid @RequestBody TopUpRequest request) {
        KhaltiInitiateResponse response = khaltiService
                .initiateTopUp(userDetails.getUsername(), request);
        return ResponseEntity.ok(
                ApiResponse.success("Payment initiated", response));
    }

    @GetMapping("/callback")
    public ResponseEntity<ApiResponse<String>> callback(
            @RequestParam String pidx,
            @RequestParam String status) {

        if (!"Completed".equalsIgnoreCase(status)) {
            return ResponseEntity.ok(
                    ApiResponse.failure("Payment was not completed"));
        }

        String result = khaltiService.verifyAndCredit(pidx);
        return ResponseEntity.ok(ApiResponse.success(result));
    }
}