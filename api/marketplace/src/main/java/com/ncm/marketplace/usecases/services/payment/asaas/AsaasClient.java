package com.ncm.marketplace.usecases.services.payment.asaas;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.ncm.marketplace.usecases.services.payment.asaas.dto.AsaasCheckoutRequest;
import com.ncm.marketplace.usecases.services.payment.asaas.dto.AsaasCheckoutResponse;
import com.ncm.marketplace.usecases.services.payment.asaas.dto.AsaasPaymentResponse;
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
 * Cliente HTTP da API do Asaas.
 *
 * Autenticação: header access_token (chave $aact_hmlg_... no sandbox, $aact_prod_... em produção) e
 * User-Agent obrigatório. Ambientes: https://api-sandbox.asaas.com/v3 | https://api.asaas.com/v3
 *
 * Inerte: sem a chave a aplicação sobe normalmente e as chamadas falham com IllegalStateException.
 */
@Slf4j
@Component
public class AsaasClient {

    // A documentação pede timeout mínimo de 60 s
    private static final Duration TIMEOUT = Duration.ofSeconds(60);
    private static final ObjectMapper ERROR_MAPPER = new ObjectMapper();

    private final WebClient webClient;
    private final String apiKey;
    private final String userAgent;

    @Autowired
    public AsaasClient(
            WebClient.Builder webClientBuilder,
            @Value("${asaas.base-url:https://api-sandbox.asaas.com/v3}") String baseUrl,
            @Value("${asaas.api-key:}") String apiKey,
            @Value("${asaas.user-agent:ncm-marketplace}") String userAgent
    ) {
        this(webClientBuilder.clone().baseUrl(baseUrl).build(), apiKey, userAgent);
    }

    /** Usado nos testes, com um WebClient falso. */
    AsaasClient(WebClient webClient, String apiKey, String userAgent) {
        this.webClient = webClient;
        this.apiKey = apiKey;
        this.userAgent = userAgent;
    }

    public boolean isConfigured() {
        return apiKey != null && !apiKey.isBlank();
    }

    /** POST /v3/checkouts: cria o checkout hospedado; o cliente deve ser levado ao "link". */
    public AsaasCheckoutResponse createCheckout(AsaasCheckoutRequest request) {
        return execute(
                webClient.post().uri("/checkouts").contentType(MediaType.APPLICATION_JSON).bodyValue(request),
                AsaasCheckoutResponse.class, "POST /checkouts");
    }

    /** GET /v3/payments/{id}: fonte da verdade sobre o status de uma cobrança. */
    public AsaasPaymentResponse getPayment(String paymentId) {
        return execute(webClient.get().uri("/payments/{id}", paymentId),
                AsaasPaymentResponse.class, "GET /payments/{id}");
    }

    /** DELETE /v3/subscriptions/{id}: cancela as próximas cobranças. */
    public void cancelSubscription(String subscriptionId) {
        execute(webClient.delete().uri("/subscriptions/{id}", subscriptionId),
                JsonNode.class, "DELETE /subscriptions/{id}");
    }

    /** POST /v3/payments/{id}/refund: estorno total. Só vale quando refunds[].status = DONE. */
    public AsaasPaymentResponse refundPayment(String paymentId) {
        return execute(webClient.post().uri("/payments/{id}/refund", paymentId)
                        .contentType(MediaType.APPLICATION_JSON).bodyValue("{}"),
                AsaasPaymentResponse.class, "POST /payments/{id}/refund");
    }

    private <T> T execute(WebClient.RequestHeadersSpec<?> spec, Class<T> responseType, String operation) {
        if (!isConfigured()) {
            throw new IllegalStateException("Asaas não configurado: defina ASAAS_API_KEY.");
        }

        log.debug("Asaas: {}", operation);

        try {
            return spec
                    .header("access_token", apiKey)
                    .header(HttpHeaders.USER_AGENT, userAgent)
                    .accept(MediaType.APPLICATION_JSON)
                    .retrieve()
                    .onStatus(HttpStatusCode::isError, response -> response.bodyToMono(String.class)
                            .defaultIfEmpty("")
                            .map(body -> toApiException(response.statusCode().value(), body)))
                    .bodyToMono(responseType)
                    .block(TIMEOUT);
        } catch (WebClientRequestException e) {
            throw new AsaasApiException(503, null, "Falha de conexão com o Asaas: " + e.getMessage());
        } catch (IllegalStateException e) {
            if (e.getMessage() != null && e.getMessage().startsWith("Timeout on blocking read")) {
                throw new AsaasApiException(504, null, "Tempo esgotado ao chamar o Asaas (" + operation + ")");
            }
            throw e;
        }
    }

    private AsaasApiException toApiException(int httpStatus, String body) {
        String code = null;
        String message = body == null || body.isBlank() ? "Erro sem corpo de resposta" : body;

        try {
            JsonNode first = ERROR_MAPPER.readTree(body).path("errors").path(0);
            if (first.hasNonNull("code")) {
                code = first.get("code").asText();
            }
            if (first.hasNonNull("description")) {
                message = first.get("description").asText();
            }
        } catch (Exception ignored) {
            // Corpo fora do formato esperado: mantém o texto bruto
        }

        log.warn("Asaas respondeu erro HTTP {} ({}): {}", httpStatus, code, message);
        return new AsaasApiException(httpStatus, code, message);
    }
}
