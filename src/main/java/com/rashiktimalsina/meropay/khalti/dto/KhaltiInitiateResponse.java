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
public class KhaltiInitiateResponse {

    @JsonProperty("pidx")
    private String pidx;

    @JsonProperty("payment_url")
    private String paymentUrl;

    @JsonProperty("expires_at")
    private String expiresAt;

    @JsonProperty("expires_in")
    private Integer expiresIn;
}