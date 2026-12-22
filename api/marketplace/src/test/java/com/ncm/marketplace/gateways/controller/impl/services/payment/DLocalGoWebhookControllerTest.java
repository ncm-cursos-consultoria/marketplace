package com.ncm.marketplace.gateways.controller.impl.services.payment;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.ncm.marketplace.usecases.services.payment.dlocalgo.DLocalGoApiException;
import com.ncm.marketplace.usecases.services.payment.dlocalgo.DLocalGoPaymentProcessor;
import com.ncm.marketplace.usecases.services.payment.dlocalgo.DLocalGoSignatureValidator;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;

import java.nio.charset.StandardCharsets;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.*;

class DLocalGoWebhookControllerTest {

    private static final String BODY = "{\"payment_id\":\"DP-1\"}";
    private static final String AUTH = "V2-HMAC-SHA256, Signature: abc";

    private final DLocalGoSignatureValidator validator = mock(DLocalGoSignatureValidator.class);
    private final DLocalGoPaymentProcessor processor = mock(DLocalGoPaymentProcessor.class);
    private final DLocalGoWebhookController controller = new DLocalGoWebhookController(validator, processor, new ObjectMapper());

    private ResponseEntity<String> call(String body) {
        return controller.handleWebhook(body.getBytes(StandardCharsets.UTF_8), AUTH);
    }

    @Test
    void invalidSignatureIsRejectedAndNothingIsProcessed() {
        when(validator.isValid(BODY, AUTH)).thenReturn(false);

        assertEquals(HttpStatus.UNAUTHORIZED, call(BODY).getStatusCode());
        verifyNoInteractions(processor);
    }

    @Test
    void validNotificationIsProcessed() throws Exception {
        when(validator.isValid(BODY, AUTH)).thenReturn(true);

        assertEquals(HttpStatus.OK, call(BODY).getStatusCode());
        verify(processor).processNotification("DP-1");
    }

    @Test
    void signatureIsCheckedAgainstTheExactBody() throws Exception {
        String spaced = "{ \"payment_id\" : \"DP-1\" }";
        when(validator.isValid(spaced, AUTH)).thenReturn(true);

        assertEquals(HttpStatus.OK, call(spaced).getStatusCode());
        verify(validator).isValid(spaced, AUTH);
    }

    @Test
    void bodyWithoutPaymentIdIsAcknowledgedWithoutProcessing() throws Exception {
        String body = "{\"other\":1}";
        when(validator.isValid(body, AUTH)).thenReturn(true);

        assertEquals(HttpStatus.OK, call(body).getStatusCode());
        verify(processor, never()).processNotification(anyString());
    }

    @Test
    void temporaryGatewayErrorAsksForRetry() throws Exception {
        when(validator.isValid(BODY, AUTH)).thenReturn(true);
        doThrow(new DLocalGoApiException(503, null, "down", null)).when(processor).processNotification("DP-1");

        assertEquals(HttpStatus.SERVICE_UNAVAILABLE, call(BODY).getStatusCode());
    }

    @Test
    void permanentGatewayErrorIsAcknowledged() throws Exception {
        when(validator.isValid(BODY, AUTH)).thenReturn(true);
        doThrow(new DLocalGoApiException(404, 5001, "not found", null)).when(processor).processNotification("DP-1");

        assertEquals(HttpStatus.OK, call(BODY).getStatusCode());
    }

    @Test
    void unexpectedErrorAsksForRetry() throws Exception {
        when(validator.isValid(BODY, AUTH)).thenReturn(true);
        doThrow(new RuntimeException("db down")).when(processor).processNotification("DP-1");

        assertEquals(HttpStatus.INTERNAL_SERVER_ERROR, call(BODY).getStatusCode());
    }
}

