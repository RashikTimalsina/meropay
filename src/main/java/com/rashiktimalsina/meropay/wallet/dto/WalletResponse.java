package com.rashiktimalsina.meropay.wallet.dto;

import lombok.Builder;
import lombok.Getter;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Getter
@Builder
public class WalletResponse {
    private Long id;
    private String walletNumber;
    private BigDecimal balance;
    private boolean active;
    private String ownerEmail;
    private String ownerName;
    private LocalDateTime createdAt;
}