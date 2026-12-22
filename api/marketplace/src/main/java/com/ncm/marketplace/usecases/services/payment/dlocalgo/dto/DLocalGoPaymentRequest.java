package com.ncm.marketplace.usecases.services.payment.dlocalgo.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.Builder;

import java.math.BigDecimal;

/**
 * Corpo de POST /v1/payments. Campos nulos não são enviados.
 * "amount" é em unidade normal da moeda (ex.: 19.99), NÃO em centavos.
 */
@Builder
@JsonInclude(JsonInclude.Include.NON_NULL)
public record DLocalGoPaymentRequest(
        String country,
        String currency,
        BigDecimal amount,
        @JsonProperty("order_id") String orderId,
        DLocalGoPayer payer,
        String description,
        @JsonProperty("success_url") String successUrl,
        @JsonProperty("back_url") String backUrl,
        @JsonProperty("notification_url") String notificationUrl,
        @JsonProperty("payment_type") String paymentType,
        @JsonProperty("allow_recurring") Boolean allowRecurring
) {
}
