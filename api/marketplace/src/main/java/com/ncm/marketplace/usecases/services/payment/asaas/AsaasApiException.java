package com.ncm.marketplace.usecases.services.payment.asaas;

import lombok.Getter;

/** Erro devolvido pela API do Asaas (corpo: {"errors":[{"code":"...","description":"..."}]}). */
@Getter
public class AsaasApiException extends RuntimeException {

    private final int httpStatus;
    private final String code;

    public AsaasApiException(int httpStatus, String code, String message) {
        super("Asaas [HTTP " + httpStatus + ", " + code + "]: " + message);
        this.httpStatus = httpStatus;
        this.code = code;
    }

    /** Erros temporários (a chamada pode ser repetida): 429 e 5xx. */
    public boolean isRetryable() {
        return httpStatus == 429 || httpStatus >= 500;
    }

    public boolean isNotFound() {
        return httpStatus == 404;
    }
}
