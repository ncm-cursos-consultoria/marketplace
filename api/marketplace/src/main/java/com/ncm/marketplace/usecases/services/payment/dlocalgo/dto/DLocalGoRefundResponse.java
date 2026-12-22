package com.ncm.marketplace.usecases.services.payment.dlocalgo.dto;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;

import java.math.BigDecimal;

/** Resposta de POST /v1/refunds e GET /v1/refunds/:id. Status: PENDING, SUCCESS, REJECTED, CANCELLED. */
@JsonIgnoreProperties(ignoreUnknown = true)
public record DLocalGoRefundResponse(
        String id,
        @JsonProperty("payment_id") String paymentId,
        BigDecimal amount,
        String currency,
        String status
) {
    public boolean isRejected() {
        return "REJECTED".equalsIgnoreCase(status) || "CANCELLED".equalsIgnoreCase(status);
    }
}
