package com.rashiktimalsina.meropay.khalti.dto;

import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.Getter;
import lombok.Setter;

/**
 * @author RashikTimalsina
 * @created 03/06/2026
 */

@Getter
@Setter
public class KhaltiVerifyResponse {

    private String pidx;
    private Long amount;
    private String status;

    @JsonProperty("transaction_id")
    private String transactionId;

    @JsonProperty("fee")
    private Long fee;

    private boolean refunded;
}