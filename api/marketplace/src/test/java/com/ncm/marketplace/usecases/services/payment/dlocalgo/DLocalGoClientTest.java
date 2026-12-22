package com.ncm.marketplace.usecases.services.payment.dlocalgo;

import com.ncm.marketplace.usecases.services.payment.dlocalgo.dto.DLocalGoPaymentRequest;
import com.ncm.marketplace.usecases.services.payment.dlocalgo.dto.DLocalGoPaymentResponse;
import com.ncm.marketplace.usecases.services.payment.dlocalgo.dto.DLocalGoRecurringPaymentRequest;
import com.ncm.marketplace.usecases.services.payment.dlocalgo.dto.DLocalGoRefundRequest;
import com.ncm.marketplace.usecases.services.payment.dlocalgo.dto.DLocalGoRefundResponse;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.web.reactive.function.client.ClientRequest;
import org.springframework.web.reactive.function.client.ClientResponse;
import org.springframework.web.reactive.function.client.ExchangeFunction;
import org.springframework.web.reactive.function.client.WebClient;
import reactor.core.publisher.Mono;

import java.math.BigDecimal;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class DLocalGoClientTest {

    private final AtomicReference<ClientRequest> lastRequest = new AtomicReference<>();

    private DLocalGoClient clientReplying(HttpStatus status, String jsonBody) {
        ExchangeFunction exchange = request -> {
            lastRequest.set(request);
            return Mono.just(ClientResponse.create(status)
                    .header("Content-Type", MediaType.APPLICATION_JSON_VALUE)
                    .body(jsonBody)
                    .build());
        };
        WebClient webClient = WebClient.builder()
                .baseUrl("https://api-sbx.dlocalgo.com")
                .exchangeFunction(exchange)
                .build();
        return new DLocalGoClient(webClient, "KEY", "SECRET");
    }

    @Test
    void createPaymentSendsAuthHeaderAndParsesResponse() {
        DLocalGoClient client = clientReplying(HttpStatus.OK, """
                {"id":"DP-54354","amount":19.99,"currency":"BRL","country":"BR","status":"PENDING",
                 "order_id":"CAND-1","redirect_url":"https://checkout-sbx.dlocalgo.com/validate/abc",
                 "merchant_checkout_token":"abc","direct":false}
                """);

        DLocalGoPaymentResponse response = client.createPayment(DLocalGoPaymentRequest.builder()
                .currency("BRL").country("BR").amount(new BigDecimal("19.99"))
                .orderId("CAND-1").paymentType(DLocalGoPaymentTypes.CARD).allowRecurring(true)
                .build());

        assertEquals("DP-54354", response.id());
        assertEquals("abc", response.merchantCheckoutToken());
        assertEquals("https://checkout-sbx.dlocalgo.com/validate/abc", response.redirectUrl());
        assertFalse(response.isPaid());

        ClientRequest sent = lastRequest.get();
        assertEquals("POST", sent.method().name());
        assertEquals("https://api-sbx.dlocalgo.com/v1/payments", sent.url().toString());
        assertEquals("Bearer KEY:SECRET", sent.headers().getFirst("Authorization"));
    }

    @Test
    void getPaymentDetectsPaidStatus() {
        DLocalGoClient client = clientReplying(HttpStatus.OK,
                "{\"id\":\"DP-1\",\"status\":\"PAID\",\"order_id\":\"MENT-9\",\"amount\":50.00}");

        DLocalGoPaymentResponse response = client.getPayment("DP-1");

        assertTrue(response.isPaid());
        assertEquals("MENT-9", response.orderId());
        assertEquals("https://api-sbx.dlocalgo.com/v1/payments/DP-1", lastRequest.get().url().toString());
    }

    @Test
    void unknownResponseFieldsAreIgnored() {
        DLocalGoClient client = clientReplying(HttpStatus.OK,
                "{\"id\":\"DP-1\",\"status\":\"PAID\",\"novo_campo_do_dlocal\":{\"a\":1}}");

        assertTrue(client.getPayment("DP-1").isPaid());
    }

    @Test
    void recurringPaymentUsesTokenInPath() {
        DLocalGoClient client = clientReplying(HttpStatus.OK, "{\"id\":\"DP-2\",\"status\":\"PENDING\"}");

        client.createRecurringPayment("TOKEN123", DLocalGoRecurringPaymentRequest.builder()
                .amount(new BigDecimal("549.00")).description("Plano").orderId("ENT-1-202611").build());

        assertEquals("https://api-sbx.dlocalgo.com/v1/payments/recurring/TOKEN123", lastRequest.get().url().toString());
    }

    @Test
    void refundIsCreated() {
        DLocalGoClient client = clientReplying(HttpStatus.OK, "{\"id\":\"REF-213\",\"amount\":60,\"status\":\"PENDING\"}");

        DLocalGoRefundResponse refund = client.createRefund(
                DLocalGoRefundRequest.builder().paymentId("DP-1").build());

        assertEquals("REF-213", refund.id());
        assertFalse(refund.isRejected());
    }

    @Test
    void apiErrorBecomesExceptionWithCodeAndMessage() {
        DLocalGoClient client = clientReplying(HttpStatus.BAD_REQUEST,
                "{\"code\":5020,\"message\":\"Refund period exceeded.\"}");

        DLocalGoApiException ex = assertThrows(DLocalGoApiException.class,
                () -> client.createRefund(DLocalGoRefundRequest.builder().paymentId("DP-1").build()));

        assertEquals(400, ex.getHttpStatus());
        assertEquals(5020, ex.getCode());
        assertFalse(ex.isRetryable());
    }

    @Test
    void serverErrorIsRetryable() {
        DLocalGoClient client = clientReplying(HttpStatus.INTERNAL_SERVER_ERROR,
                "{\"code\":7000,\"message\":\"Failed to process the request.\"}");

        DLocalGoApiException ex = assertThrows(DLocalGoApiException.class, () -> client.getPayment("DP-1"));

        assertTrue(ex.isRetryable());
    }

    @Test
    void nonJsonErrorBodyStillProducesException() {
        DLocalGoClient client = clientReplying(HttpStatus.FORBIDDEN, "<html>forbidden</html>");

        DLocalGoApiException ex = assertThrows(DLocalGoApiException.class, () -> client.getPayment("DP-1"));

        assertEquals(403, ex.getHttpStatus());
    }

    @Test
    void failsClearlyWhenNotConfigured() {
        DLocalGoClient client = new DLocalGoClient(WebClient.builder().build(), "", "");

        assertFalse(client.isConfigured());
        assertThrows(IllegalStateException.class, () -> client.getPayment("DP-1"));
    }
}
