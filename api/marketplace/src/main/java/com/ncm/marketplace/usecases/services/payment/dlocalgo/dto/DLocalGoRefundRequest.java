package com.ncm.marketplace.usecases.services.payment.dlocalgo.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.Builder;

import java.math.BigDecimal;

/** Corpo de POST /v1/refunds. Sem "amount" o reembolso é do valor total. */
@Builder
@JsonInclude(JsonInclude.Include.NON_NULL)
public record DLocalGoRefundRequest(
        @JsonProperty("payment_id") String paymentId,
        BigDecimal amount,
        @JsonProperty("notification_url") String notificationUrl
) {
}

