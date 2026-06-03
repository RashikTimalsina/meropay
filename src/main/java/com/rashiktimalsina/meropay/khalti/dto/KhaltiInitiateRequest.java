package com.rashiktimalsina.meropay.khalti.dto;

import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.Builder;
import lombok.Getter;

/**
 * @author RashikTimalsina
 * @created 03/06/2026
 */

@Getter
@Builder
public class KhaltiInitiateRequest {

    @JsonProperty("return_url")
    private String returnUrl;

    @JsonProperty("website_url")
    private String websiteUrl;

    private Long amount;

    @JsonProperty("purchase_order_id")
    private String purchaseOrderId;

    @JsonProperty("purchase_order_name")
    private String purchaseOrderName;
}