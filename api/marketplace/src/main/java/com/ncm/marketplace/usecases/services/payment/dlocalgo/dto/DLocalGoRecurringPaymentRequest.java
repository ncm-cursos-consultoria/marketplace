package com.ncm.marketplace.usecases.services.payment.dlocalgo.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.Builder;

import java.math.BigDecimal;

/**
 * Corpo de POST /v1/payments/recurring/{merchant_checkout_token} (cobrança recorrente com cartão).
 * Campos conforme a referência oficial "Create a recurring charge": amount (obrigatório, > 0),
 * description e order_id (opcionais). Em caso de falha, o redirect_url da resposta permite ao
 * cliente tentar de novo com outro cartão.
 */
@Builder
@JsonInclude(JsonInclude.Include.NON_NULL)
public record DLocalGoRecurringPaymentRequest(
        BigDecimal amount,
        String description,
        @JsonProperty("order_id") String orderId
) {
}
