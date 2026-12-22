package com.ncm.marketplace.gateways.dtos.requests.services.subscription;

import jakarta.validation.constraints.NotEmpty;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class CreateSubscriptionRequest {
    @NotEmpty
    private String id;

    /** País em que o cliente paga: BR (Asaas) ou PY (dLocal Go). Sem valor = BR. */
    private String paymentCountry;

    /** CARD (padrão, assinatura mensal) ou PIX (um mês avulso; só no Brasil). */
    private String paymentMethod;
}
