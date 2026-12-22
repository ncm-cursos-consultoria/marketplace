package com.ncm.marketplace.usecases.services.payment.dlocalgo;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.ncm.marketplace.usecases.services.payment.dlocalgo.dto.DLocalGoPaymentRequest;
import com.ncm.marketplace.usecases.services.payment.dlocalgo.dto.DLocalGoPaymentResponse;
import com.ncm.marketplace.usecases.services.payment.dlocalgo.dto.DLocalGoRecurringPaymentRequest;
import com.ncm.marketplace.usecases.services.payment.dlocalgo.dto.DLocalGoRefundRequest;
import com.ncm.marketplace.usecases.services.payment.dlocalgo.dto.DLocalGoRefundResponse;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.reactive.function.client.WebClient;
import org.springframework.web.reactive.function.client.WebClientRequestException;

import java.time.Duration;

/**
 * Cliente HTTP da API do dLocal Go.
 *
 * Autenticação: Authorization: Bearer API_KEY:SECRET_KEY (sem Base64).
 * Ambientes: sandbox https://api-sbx.dlocalgo.com | produção https://api.dlocalgo.com
 *
 * Este bean é inerte: só faz chamadas quando algum método é invocado. Sem as chaves
 * configuradas a aplicação sobe normalmente e as chamadas falham com IllegalStateException.
 */
@Slf4j
@Component
public class DLocalGoClient {

    private static final Duration TIMEOUT = Duration.ofSeconds(30);
    private static final ObjectMapper ERROR_MAPPER = new ObjectMapper();

    private final WebClient webClient;
    private final String apiKey;
    private final String secretKey;

    @Autowired
    public DLocalGoClient(
            WebClient.Builder webClientBuilder,
            @Value("${dlocalgo.base-url:https://api-sbx.dlocalgo.com}") String baseUrl,
            @Value("${dlocalgo.api-key:}") String apiKey,
            @Value("${dlocalgo.secret-key:}") String secretKey
    ) {
        this(webClientBuilder.clone().baseUrl(baseUrl).build(), apiKey, secretKey);
    }

    /** Usado nos testes, com um WebClient falso. */
    DLocalGoClient(WebClient webClient, String apiKey, String secretKey) {
        this.webClient = webClient;
        this.apiKey = apiKey;
        this.secretKey = secretKey;
    }

    public boolean isConfigured() {
        return apiKey != null && !apiKey.isBlank() && secretKey != null && !secretKey.isBlank();
    }

    /** POST /v1/payments: cria o checkout; o usuário deve ser levado ao redirect_url. */
    public DLocalGoPaymentResponse createPayment(DLocalGoPaymentRequest request) {
        return execute(
                webClient.post().uri("/v1/payments").contentType(MediaType.APPLICATION_JSON).bodyValue(request),
                DLocalGoPaymentResponse.class,
                "POST /v1/payments"
        );
    }

    /** GET /v1/payments/:id: fonte da verdade sobre o status de um pagamento. */
    public DLocalGoPaymentResponse getPayment(String paymentId) {
        return execute(
                webClient.get().uri("/v1/payments/{id}", paymentId),
                DLocalGoPaymentResponse.class,
                "GET /v1/payments/{id}"
        );
    }

    /**
     * POST /v1/payments/recurring/{merchant_checkout_token}: nova cobrança no cartão já autorizado
     * no checkout original (criado com allow_recurring = true).
     */
    public DLocalGoPaymentResponse createRecurringPayment(String merchantCheckoutToken, DLocalGoRecurringPaymentRequest request) {
        return execute(
                webClient.post().uri("/v1/payments/recurring/{token}", merchantCheckoutToken)
                        .contentType(MediaType.APPLICATION_JSON).bodyValue(request),
                DLocalGoPaymentResponse.class,
                "POST /v1/payments/recurring/{token}"
        );
    }

    /** POST /v1/refunds. */
    public DLocalGoRefundResponse createRefund(DLocalGoRefundRequest request) {
        return execute(
                webClient.post().uri("/v1/refunds").contentType(MediaType.APPLICATION_JSON).bodyValue(request),
                DLocalGoRefundResponse.class,
                "POST /v1/refunds"
        );
    }

    /** GET /v1/refunds/:id. */
    public DLocalGoRefundResponse getRefund(String refundId) {
        return execute(
                webClient.get().uri("/v1/refunds/{id}", refundId),
                DLocalGoRefundResponse.class,
                "GET /v1/refunds/{id}"
        );
    }

    private <T> T execute(WebClient.RequestHeadersSpec<?> spec, Class<T> responseType, String operation) {
        if (!isConfigured()) {
            throw new IllegalStateException("dLocal Go não configurado: defina DLOCALGO_API_KEY e DLOCALGO_SECRET_KEY.");
        }

        log.debug("dLocal Go: {}", operation);

        try {
            return spec
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + apiKey + ":" + secretKey)
                    .accept(MediaType.APPLICATION_JSON)
                    .retrieve()
                    .onStatus(HttpStatusCode::isError, response -> response.bodyToMono(String.class)
                            .defaultIfEmpty("")
                            .map(body -> toApiException(response.statusCode().value(), body)))
                    .bodyToMono(responseType)
                    .block(TIMEOUT);
        } catch (WebClientRequestException e) {
            // Falha de rede/conexão: tratada como erro temporário
            throw new DLocalGoApiException(503, null, "Falha de conexão com o dLocal Go: " + e.getMessage(), null);
        } catch (IllegalStateException e) {
            if (e.getMessage() != null && e.getMessage().startsWith("Timeout on blocking read")) {
                throw new DLocalGoApiException(504, null, "Tempo esgotado ao chamar o dLocal Go (" + operation + ")", null);
            }
            throw e;
        }
    }

    private DLocalGoApiException toApiException(int httpStatus, String body) {
        Integer code = null;
        String message = body == null || body.isBlank() ? "Erro sem corpo de resposta" : body;
        String param = null;

        try {
            JsonNode json = ERROR_MAPPER.readTree(body);
            if (json.hasNonNull("code")) {
                code = json.get("code").asInt();
            }
            if (json.hasNonNull("message")) {
                message = json.get("message").asText();
            }
            if (json.hasNonNull("param")) {
                param = json.get("param").asText();
            }
        } catch (Exception ignored) {
            // Corpo fora do formato esperado: mantém o texto bruto como mensagem
        }

        log.warn("dLocal Go respondeu erro HTTP {} (code {}): {}", httpStatus, code, message);
        return new DLocalGoApiException(httpStatus, code, message, param);
    }
}

