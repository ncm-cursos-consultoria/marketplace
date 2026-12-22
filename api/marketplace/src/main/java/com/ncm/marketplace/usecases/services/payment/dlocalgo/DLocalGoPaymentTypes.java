package com.ncm.marketplace.usecases.services.payment.dlocalgo;

/**
 * Valores aceitos em "payment_type" (lista separada por vírgula).
 * Recorrência (allow_recurring = true) só aceita cartão.
 */
public final class DLocalGoPaymentTypes {

    /** Cartão de crédito e débito: único conjunto permitido em cobrança recorrente. */
    public static final String CARD = "CREDIT_CARD,DEBIT_CARD";

    /** Transferência bancária (a confirmar no sandbox se é onde o Pix aparece). */
    public static final String BANK_TRANSFER = "BANK_TRANSFER";

    private DLocalGoPaymentTypes() {
    }
}

