package com.ncm.marketplace.usecases.services.payment.asaas.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import lombok.Builder;

import java.math.BigDecimal;
import java.util.List;

/** Corpo de POST /v3/checkouts. */
@Builder
@JsonInclude(JsonInclude.Include.NON_NULL)
public record AsaasCheckoutRequest(
        List<String> billingTypes,
        List<String> chargeTypes,
        Integer minutesToExpire,
        String externalReference,
        Callback callback,
        List<Item> items,
        CustomerData customerData,
        Subscription subscription
) {
    public static final String CREDIT_CARD = "CREDIT_CARD";
    public static final String PIX = "PIX";
    public static final String DETACHED = "DETACHED";
    public static final String RECURRENT = "RECURRENT";

    @JsonInclude(JsonInclude.Include.NON_NULL)
    public record Callback(String successUrl, String cancelUrl, String expiredUrl) {
    }

    @JsonInclude(JsonInclude.Include.NON_NULL)
    public record Item(String name, String description, Integer quantity, BigDecimal value, String imageBase64) {
    }

    /** Só nome e e-mail: o CPF/CNPJ é digitado pelo pagador no checkout. */
    @JsonInclude(JsonInclude.Include.NON_NULL)
    public record CustomerData(String name, String email) {
    }

    /** Obrigatório quando chargeTypes tem RECURRENT. nextDueDate = data da primeira cobrança. */
    @JsonInclude(JsonInclude.Include.NON_NULL)
    public record Subscription(String cycle, String nextDueDate, String endDate) {
    }
}
