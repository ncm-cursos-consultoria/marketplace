package com.ncm.marketplace.usecases.services.payment.dlocalgo.dto;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;

import java.math.BigDecimal;

/**
 * Resposta de POST /v1/payments, GET /v1/payments/:id e POST /v1/payments/recurring/:token.
 * Status possíveis: PENDING, PAID, REJECTED, CANCELLED, EXPIRED.
 */
@JsonIgnoreProperties(ignoreUnknown = true)
public record DLocalGoPaymentResponse(
        String id,
        BigDecimal amount,
        String currency,
        String country,
        String description,
        String status,
        @JsonProperty("status_detail") String statusDetail,
        @JsonProperty("rejected_reason") String rejectedReason,
        @JsonProperty("order_id") String orderId,
        @JsonProperty("redirect_url") String redirectUrl,
        @JsonProperty("merchant_checkout_token") String merchantCheckoutToken,
        @JsonProperty("payment_type") String paymentType,
        @JsonProperty("created_date") String createdDate,
        @JsonProperty("approved_date") String approvedDate
) {
    public static final String STATUS_PENDING = "PENDING";
    public static final String STATUS_PAID = "PAID";
    public static final String STATUS_REJECTED = "REJECTED";
    public static final String STATUS_CANCELLED = "CANCELLED";
    public static final String STATUS_EXPIRED = "EXPIRED";

    public boolean isPaid() {
        return STATUS_PAID.equalsIgnoreCase(status);
    }

    /** Pagamento que não vai mais ser concluído (recusado, cancelado ou expirado). */
    public boolean isFailed() {
        return STATUS_REJECTED.equalsIgnoreCase(status)
                || STATUS_CANCELLED.equalsIgnoreCase(status)
                || STATUS_EXPIRED.equalsIgnoreCase(status);
    }
}
