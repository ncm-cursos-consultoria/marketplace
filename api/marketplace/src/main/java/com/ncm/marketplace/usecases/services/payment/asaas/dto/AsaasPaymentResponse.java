package com.ncm.marketplace.usecases.services.payment.asaas.dto;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

import java.util.List;

/**
 * Cobrança do Asaas (GET /v3/payments/{id}, POST /v3/payments/{id}/refund e o objeto "payment" dos
 * webhooks). "checkoutSession" liga a cobrança ao checkout que criamos; "subscription" liga as
 * cobranças mensais à assinatura.
 */
@JsonIgnoreProperties(ignoreUnknown = true)
public record AsaasPaymentResponse(
        String id,
        String customer,
        String subscription,
        String checkoutSession,
        String billingType,
        String status,
        String externalReference,
        List<Refund> refunds
) {
    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Refund(String status) {
    }

    /** Dinheiro garantido: cartão aprovado (CONFIRMED), Pix ou dinheiro recebido. */
    public boolean isPaid() {
        return "CONFIRMED".equals(status) || "RECEIVED".equals(status) || "RECEIVED_IN_CASH".equals(status);
    }

    public boolean isPix() {
        return "PIX".equals(billingType);
    }

    /** Só vale como devolvido quando o estorno está DONE. */
    public boolean hasRefundDone() {
        return refunds != null && refunds.stream().anyMatch(r -> "DONE".equals(r.status()));
    }
}

