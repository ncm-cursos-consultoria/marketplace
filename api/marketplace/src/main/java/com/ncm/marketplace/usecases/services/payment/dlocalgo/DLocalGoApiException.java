package com.ncm.marketplace.usecases.services.payment.dlocalgo;

import lombok.Getter;

/**
 * Erro devolvido pela API do dLocal Go (corpo: {"code": 5000, "message": "...", "param": "..."}).
 */
@Getter
public class DLocalGoApiException extends RuntimeException {

    private final int httpStatus;
    private final Integer code;
    private final String param;

    public DLocalGoApiException(int httpStatus, Integer code, String message, String param) {
        super("dLocal Go [HTTP " + httpStatus + ", code " + code + "]: " + message
                + (param != null ? " (param: " + param + ")" : ""));
        this.httpStatus = httpStatus;
        this.code = code;
        this.param = param;
    }

    /** Erros temporários (a chamada pode ser repetida): 429 e 5xx. */
    public boolean isRetryable() {
        return httpStatus == 429 || httpStatus >= 500;
    }
}
