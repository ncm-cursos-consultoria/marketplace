package com.ncm.marketplace.domains.enums;

import com.ncm.marketplace.exceptions.BadRequestException;

/**
 * País escolhido pelo cliente na hora de pagar. Define o gateway: Brasil usa o Asaas (Pix e cartão,
 * em reais) e Paraguai usa o dLocal Go (cartão).
 */
public enum PaymentCountryEnum {
    BR(PaymentProviderEnum.ASAAS),
    PY(PaymentProviderEnum.DLOCALGO);

    private final PaymentProviderEnum provider;

    PaymentCountryEnum(PaymentProviderEnum provider) {
        this.provider = provider;
    }

    public PaymentProviderEnum provider() {
        return provider;
    }

    /** Sem valor = Brasil (clientes e telas antigas não enviam o país). Valor desconhecido = erro 400. */
    public static PaymentCountryEnum fromCode(String code) {
        if (code == null || code.isBlank()) {
            return BR;
        }
        try {
            return valueOf(code.trim().toUpperCase());
        } catch (IllegalArgumentException e) {
            throw new BadRequestException("País de pagamento inválido: " + code + " (use BR ou PY).");
        }
    }
}
