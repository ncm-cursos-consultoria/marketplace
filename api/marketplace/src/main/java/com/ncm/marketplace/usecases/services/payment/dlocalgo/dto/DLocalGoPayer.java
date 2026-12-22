package com.ncm.marketplace.usecases.services.payment.dlocalgo.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.Builder;

/** Dados do pagador. O que não for enviado é pedido ao usuário no checkout do dLocal Go. */
@Builder
@JsonInclude(JsonInclude.Include.NON_NULL)
public record DLocalGoPayer(
        String id,
        String name,
        String email,
        String phone,
        @JsonProperty("document_type") String documentType,
        String document,
        @JsonProperty("user_reference") String userReference
) {
}
