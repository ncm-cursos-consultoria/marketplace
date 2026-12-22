package com.ncm.marketplace.usecases.services.payment.asaas.dto;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

/** Resposta de POST /v3/checkouts. "link" é a página de pagamento do cliente. */
@JsonIgnoreProperties(ignoreUnknown = true)
public record AsaasCheckoutResponse(String id, String link, String status) {
}

