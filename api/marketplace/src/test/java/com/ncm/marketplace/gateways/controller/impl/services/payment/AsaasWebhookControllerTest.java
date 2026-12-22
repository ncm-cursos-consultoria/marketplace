package com.ncm.marketplace.gateways.controller.impl.services.payment;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.ncm.marketplace.domains.payment.AsaasWebhookEvent;
import com.ncm.marketplace.gateways.repositories.domains.payment.AsaasWebhookEventRepository;
import com.ncm.marketplace.usecases.services.payment.asaas.AsaasApiException;
import com.ncm.marketplace.usecases.services.payment.asaas.AsaasPaymentProcessor;
import org.junit.jupiter.api.Test;
import org.springframework.http.ResponseEntity;

import java.nio.charset.StandardCharsets;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class AsaasWebhookControllerTest {

    private static final String TOKEN = "token-de-teste-com-mais-de-32-caracteres";
    private static final byte[] BODY = "{\"id\":\"evt_1\",\"event\":\"PAYMENT_CONFIRMED\",\"payment\":{\"id\":\"pay_1\"}}"
            .getBytes(StandardCharsets.UTF_8);

    private final AsaasPaymentProcessor processor = mock(AsaasPaymentProcessor.class);
    private final AsaasWebhookEventRepository repository = mock(AsaasWebhookEventRepository.class);
    private final AsaasWebhookController controller =
            new AsaasWebhookController(processor, repository, new ObjectMapper(), TOKEN);

    private void storeIsEmpty() {
        when(repository.findById("evt_1")).thenReturn(Optional.empty());
        when(repository.save(any(AsaasWebhookEvent.class))).thenAnswer(i -> i.getArgument(0));
    }

    @Test
    void wrongOrMissingTokenIsRejectedAndNothingIsProcessed() throws Exception {
        assertEquals(401, controller.handleWebhook(BODY, "errado").getStatusCode().value());
        assertEquals(401, controller.handleWebhook(BODY, null).getStatusCode().value());
        verifyNoInteractions(processor, repository);
    }

    @Test
    void withoutConfiguredTokenEverythingIsRejected() {
        AsaasWebhookController open = new AsaasWebhookController(processor, repository, new ObjectMapper(), "");

        assertEquals(401, open.handleWebhook(BODY, "").getStatusCode().value());
        assertEquals(401, open.handleWebhook(BODY, null).getStatusCode().value());
    }

    @Test
    void validEventIsStoredProcessedAndMarkedDone() throws Exception {
        storeIsEmpty();

        ResponseEntity<String> response = controller.handleWebhook(BODY, TOKEN);

        assertEquals(200, response.getStatusCode().value());
        verify(processor).process(any());
        org.mockito.ArgumentCaptor<AsaasWebhookEvent> saved = org.mockito.ArgumentCaptor.forClass(AsaasWebhookEvent.class);
        verify(repository, org.mockito.Mockito.times(2)).save(saved.capture());
        assertNotNull(saved.getValue().getProcessedAt());
    }

    @Test
    void repeatedEventIsProcessedOnlyOnce() throws Exception {
        AsaasWebhookEvent done = new AsaasWebhookEvent("evt_1", "PAYMENT_CONFIRMED");
        done.setProcessedAt(java.time.Instant.now());
        when(repository.findById("evt_1")).thenReturn(Optional.of(done));

        assertEquals(200, controller.handleWebhook(BODY, TOKEN).getStatusCode().value());

        verify(processor, never()).process(any());
    }

    @Test
    void eventThatFailedBeforeIsProcessedAgainOnResend() throws Exception {
        when(repository.findById("evt_1")).thenReturn(Optional.of(new AsaasWebhookEvent("evt_1", "PAYMENT_CONFIRMED")));

        assertEquals(200, controller.handleWebhook(BODY, TOKEN).getStatusCode().value());

        verify(processor).process(any());
    }

    @Test
    void temporaryAsaasErrorAsksForResendAndLeavesTheEventPending() throws Exception {
        storeIsEmpty();
        doThrow(new AsaasApiException(503, null, "fora do ar")).when(processor).process(any());

        assertEquals(503, controller.handleWebhook(BODY, TOKEN).getStatusCode().value());

        verify(repository, org.mockito.Mockito.times(1)).save(any(AsaasWebhookEvent.class));
    }

    @Test
    void definitiveAsaasErrorIsAcknowledgedSoTheQueueDoesNotPause() throws Exception {
        storeIsEmpty();
        doThrow(new AsaasApiException(404, null, "cobrança não existe")).when(processor).process(any());

        assertEquals(200, controller.handleWebhook(BODY, TOKEN).getStatusCode().value());
    }

    @Test
    void unexpectedFailureAsksForResend() throws Exception {
        storeIsEmpty();
        doThrow(new RuntimeException("banco fora")).when(processor).process(any());

        assertEquals(500, controller.handleWebhook(BODY, TOKEN).getStatusCode().value());
    }

    @Test
    void unreadableBodyOrMissingIdIsAcknowledged() {
        assertEquals(200, controller.handleWebhook("não é json".getBytes(StandardCharsets.UTF_8), TOKEN).getStatusCode().value());
        assertEquals(200, controller.handleWebhook("{\"event\":\"X\"}".getBytes(StandardCharsets.UTF_8), TOKEN).getStatusCode().value());
        verifyNoInteractions(processor);
    }
}