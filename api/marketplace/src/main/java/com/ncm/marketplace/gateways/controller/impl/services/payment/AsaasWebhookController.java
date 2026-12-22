package com.ncm.marketplace.gateways.controller.impl.services.payment;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.ncm.marketplace.domains.payment.AsaasWebhookEvent;
import com.ncm.marketplace.gateways.repositories.domains.payment.AsaasWebhookEventRepository;
import com.ncm.marketplace.usecases.services.payment.asaas.AsaasApiException;
import com.ncm.marketplace.usecases.services.payment.asaas.AsaasPaymentProcessor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Instant;

/**
 * Webhook do Asaas (POST /asaas/webhook).
 *
 * - Autenticação: header "asaas-access-token" igual ao authToken configurado no Asaas (não é HMAC).
 * - Entrega "pelo menos uma vez": o id do evento é gravado e evento já processado é ignorado.
 * - Erro definitivo (corpo ilegível, cobrança desconhecida): 200, para não travar a fila do Asaas
 *   (15 falhas seguidas a pausam). Erro temporário (API do Asaas fora do ar, banco): 5xx, e o
 *   evento fica sem "processedAt" para ser refeito quando o Asaas reenviar.
 */
@Slf4j
@RestController
@RequestMapping("/asaas")
public class AsaasWebhookController {

    private final AsaasPaymentProcessor processor;
    private final AsaasWebhookEventRepository eventRepository;
    private final ObjectMapper objectMapper;
    private final String authToken;

    public AsaasWebhookController(
            AsaasPaymentProcessor processor,
            AsaasWebhookEventRepository eventRepository,
            ObjectMapper objectMapper,
            @Value("${asaas.webhook-token:}") String authToken
    ) {
        this.processor = processor;
        this.eventRepository = eventRepository;
        this.objectMapper = objectMapper;
        this.authToken = authToken;
    }

    @PostMapping("/webhook")
    public ResponseEntity<String> handleWebhook(
            @RequestBody byte[] body,
            @RequestHeader(value = "asaas-access-token", required = false) String token
    ) {
        if (!tokenMatches(token)) {
            log.warn("Webhook Asaas com token inválido ou ausente: rejeitado.");
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).body("Invalid token");
        }

        JsonNode event;
        try {
            event = objectMapper.readTree(new String(body, StandardCharsets.UTF_8));
        } catch (Exception e) {
            log.error("Webhook Asaas com corpo ilegível: {}", e.getMessage());
            return ResponseEntity.ok().build();
        }

        String eventId = event.path("id").asText(null);
        String eventType = event.path("event").asText("");
        if (eventId == null || eventId.isBlank()) {
            log.error("Webhook Asaas sem id de evento ({}).", eventType);
            return ResponseEntity.ok().build();
        }

        AsaasWebhookEvent stored = eventRepository.findById(eventId).orElse(null);
        if (stored != null && stored.getProcessedAt() != null) {
            log.info("Webhook Asaas {} ({}) repetido: ignorado.", eventId, eventType);
            return ResponseEntity.ok().build();
        }
        if (stored == null) {
            stored = eventRepository.save(new AsaasWebhookEvent(eventId, eventType));
        }

        try {
            processor.process(event);
        } catch (AsaasApiException e) {
            if (e.isRetryable()) {
                log.error("Erro temporário no evento Asaas {} ({}): {}. O Asaas vai reenviar.", eventId, eventType, e.getMessage());
                return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE).build();
            }
            log.error("Evento Asaas {} ({}) não pôde ser processado: {}", eventId, eventType, e.getMessage());
        } catch (Exception e) {
            log.error("Falha ao processar o evento Asaas {} ({}). O Asaas vai reenviar.", eventId, eventType, e);
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).build();
        }

        stored.setProcessedAt(Instant.now());
        eventRepository.save(stored);
        return ResponseEntity.ok().build();
    }

    /** Comparação em tempo constante. Sem token configurado, nada é aceito. */
    private boolean tokenMatches(String received) {
        if (authToken == null || authToken.isBlank() || received == null) {
            return false;
        }
        return MessageDigest.isEqual(
                authToken.getBytes(StandardCharsets.UTF_8),
                received.getBytes(StandardCharsets.UTF_8));
    }
}
