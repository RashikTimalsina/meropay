package com.rashiktimalsina.meropay.khalti.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotNull;
import lombok.Getter;
import lombok.Setter;

import java.math.BigDecimal;

/**
 * @author RashikTimalsina
 * @created 03/06/2026
 */

@Getter
@Setter
public class TopUpRequest {

    @NotNull(message = "Amount is required")
    @DecimalMin(value = "10.0", message = "Minimum top-up amount is Rs. 10")
    @Digits(integer = 17, fraction = 2, message = "Amount can have at most 2 decimal places")
    private BigDecimal amount;
}