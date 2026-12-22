package com.ncm.marketplace.usecases.services.payment.dlocalgo.dto;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;

/**
 * Corpo da notificação enviada pelo dLocal Go: apenas o ID. O status real deve ser
 * obtido consultando a API (GET /v1/payments/:id); nunca confiar no corpo da notificação.
 */
@JsonIgnoreProperties(ignoreUnknown = true)
public record DLocalGoNotification(
        @JsonProperty("payment_id") String paymentId
) {
}

