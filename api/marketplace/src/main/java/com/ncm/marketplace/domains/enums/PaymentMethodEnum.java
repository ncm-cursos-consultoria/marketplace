package com.ncm.marketplace.domains.enums;

import com.ncm.marketplace.exceptions.BadRequestException;

/** Forma de pagamento escolhida na assinatura. CARD é o padrão (assinatura recorrente). */
public enum PaymentMethodEnum {
    CARD,
    PIX;

    public static PaymentMethodEnum fromCode(String code) {
        if (code == null || code.isBlank()) {
            return CARD;
        }
        try {
            return valueOf(code.trim().toUpperCase());
        } catch (IllegalArgumentException e) {
            throw new BadRequestException("Forma de pagamento inválida: " + code + " (use CARD ou PIX).");
        }
    }
}

