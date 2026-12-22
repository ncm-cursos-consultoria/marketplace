package com.ncm.marketplace.usecases.services.payment.asaas;

import com.ncm.marketplace.usecases.services.payment.asaas.dto.AsaasCheckoutRequest;
import com.ncm.marketplace.usecases.services.payment.asaas.dto.AsaasCheckoutResponse;
import com.ncm.marketplace.usecases.services.payment.asaas.dto.AsaasPaymentResponse;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.web.reactive.function.client.ClientRequest;
import org.springframework.web.reactive.function.client.ClientResponse;
import org.springframework.web.reactive.function.client.ExchangeFunction;
import org.springframework.web.reactive.function.client.WebClient;
import reactor.core.publisher.Mono;

import java.math.BigDecimal;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class AsaasClientTest {

    private final AtomicReference<ClientRequest> lastRequest = new AtomicReference<>();

    private AsaasClient clientReplying(HttpStatus status, String jsonBody, String apiKey) {
        ExchangeFunction exchange = request -> {
            lastRequest.set(request);
            return Mono.just(ClientResponse.create(status)
                    .header("Content-Type", MediaType.APPLICATION_JSON_VALUE)
                    .body(jsonBody)
                    .build());
        };
        WebClient webClient = WebClient.builder()
                .baseUrl("https://api-sandbox.asaas.com/v3")
                .exchangeFunction(exchange)
                .build();
        return new AsaasClient(webClient, apiKey, "ncm-test");
    }

    @Test
    void createCheckoutSendsHeadersAndParsesLink() {
        AsaasClient client = clientReplying(HttpStatus.OK,
                "{\"id\":\"chk-1\",\"link\":\"https://sandbox.asaas.com/checkoutSession/show/chk-1\",\"status\":\"ACTIVE\",\"novo\":1}",
                "$aact_hmlg_x");

        AsaasCheckoutResponse response = client.createCheckout(AsaasCheckoutRequest.builder()
                .billingTypes(List.of(AsaasCheckoutRequest.CREDIT_CARD))
                .chargeTypes(List.of(AsaasCheckoutRequest.RECURRENT))
                .items(List.of(new AsaasCheckoutRequest.Item("Plano", "Plano", 1, new BigDecimal("19.99"), "img")))
                .build());

        assertEquals("chk-1", response.id());
        assertEquals("https://sandbox.asaas.com/checkoutSession/show/chk-1", response.link());
        ClientRequest sent = lastRequest.get();
        assertEquals("POST", sent.method().name());
        assertEquals("https://api-sandbox.asaas.com/v3/checkouts", sent.url().toString());
        assertEquals("$aact_hmlg_x", sent.headers().getFirst("access_token"));
        assertEquals("ncm-test", sent.headers().getFirst("User-Agent"));
    }

    @Test
    void getPaymentParsesCheckoutSessionAndSubscription() {
        AsaasClient client = clientReplying(HttpStatus.OK, """
                {"object":"payment","id":"pay_1","customer":"cus_1","subscription":"sub_1",
                 "checkoutSession":"chk-1","billingType":"CREDIT_CARD","status":"CONFIRMED",
                 "refunds":[{"status":"DONE"}]}
                """, "k");

        AsaasPaymentResponse payment = client.getPayment("pay_1");

        assertEquals("https://api-sandbox.asaas.com/v3/payments/pay_1", lastRequest.get().url().toString());
        assertEquals("sub_1", payment.subscription());
        assertEquals("chk-1", payment.checkoutSession());
        assertTrue(payment.isPaid());
        assertFalse(payment.isPix());
        assertTrue(payment.hasRefundDone());
    }

    @Test
    void pendingPaymentIsNotPaid() {
        AsaasClient client = clientReplying(HttpStatus.OK, "{\"id\":\"pay_2\",\"status\":\"PENDING\"}", "k");

        assertFalse(client.getPayment("pay_2").isPaid());
    }

    @Test
    void cancelSubscriptionUsesDelete() {
        AsaasClient client = clientReplying(HttpStatus.OK, "{\"deleted\":true,\"id\":\"sub_1\"}", "k");

        client.cancelSubscription("sub_1");

        assertEquals("DELETE", lastRequest.get().method().name());
        assertEquals("https://api-sandbox.asaas.com/v3/subscriptions/sub_1", lastRequest.get().url().toString());
    }

    @Test
    void refundPostsToTheRefundEndpoint() {
        AsaasClient client = clientReplying(HttpStatus.OK, "{\"id\":\"pay_1\",\"status\":\"REFUND_REQUESTED\"}", "k");

        AsaasPaymentResponse payment = client.refundPayment("pay_1");

        assertEquals("POST", lastRequest.get().method().name());
        assertEquals("https://api-sandbox.asaas.com/v3/payments/pay_1/refund", lastRequest.get().url().toString());
        assertFalse(payment.hasRefundDone());
    }

    @Test
    void errorResponseBecomesAsaasApiException() {
        AsaasClient client = clientReplying(HttpStatus.UNAUTHORIZED,
                "{\"errors\":[{\"code\":\"invalid_access_token\",\"description\":\"A chave de API fornecida é inválida\"}]}", "k");

        AsaasApiException e = assertThrows(AsaasApiException.class, () -> client.getPayment("x"));

        assertEquals(401, e.getHttpStatus());
        assertEquals("invalid_access_token", e.getCode());
        assertFalse(e.isRetryable());
    }

    @Test
    void serverErrorsAndRateLimitAreRetryable() {
        assertTrue(assertThrows(AsaasApiException.class,
                () -> clientReplying(HttpStatus.TOO_MANY_REQUESTS, "{}", "k").getPayment("x")).isRetryable());
        assertTrue(assertThrows(AsaasApiException.class,
                () -> clientReplying(HttpStatus.BAD_GATEWAY, "", "k").getPayment("x")).isRetryable());
    }

    @Test
    void withoutApiKeyNothingIsSent() {
        AsaasClient client = clientReplying(HttpStatus.OK, "{}", "");

        assertFalse(client.isConfigured());
        assertThrows(IllegalStateException.class, () -> client.getPayment("x"));
        assertEquals(null, lastRequest.get());
    }
}

