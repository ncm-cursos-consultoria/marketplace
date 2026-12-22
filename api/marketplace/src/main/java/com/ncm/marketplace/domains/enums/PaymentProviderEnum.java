package com.ncm.marketplace.domains.enums;

/**
 * Gateway de pagamento que recebeu/processa uma cobrança.
 *
 * STRIPE é legado: o Stripe não é mais usado, mas registros anteriores à migração têm este valor
 * (ou o campo nulo, tratado como STRIPE) e precisam continuar sendo reconhecidos.
 */
public enum PaymentProviderEnum {
    STRIPE,
    DLOCALGO,
    ASAAS;

    public static PaymentProviderEnum orDefault(PaymentProviderEnum provider) {
        return provider == null ? STRIPE : provider;
    }
}