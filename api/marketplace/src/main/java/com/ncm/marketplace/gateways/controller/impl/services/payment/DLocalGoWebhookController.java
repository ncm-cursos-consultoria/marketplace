package com.ncm.marketplace.gateways.controller.impl.services.payment;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.ncm.marketplace.usecases.services.payment.dlocalgo.DLocalGoApiException;
import com.ncm.marketplace.usecases.services.payment.dlocalgo.DLocalGoPaymentProcessor;
import com.ncm.marketplace.usecases.services.payment.dlocalgo.DLocalGoSignatureValidator;
import com.ncm.marketplace.usecases.services.payment.dlocalgo.dto.DLocalGoNotification;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.nio.charset.StandardCharsets;

/**
 * Notificações do dLocal Go. O corpo traz só {"payment_id": "..."}; o status real é consultado na API.
 *
 * Resposta 200 = recebido (o dLocal Go não reenvia). Qualquer outra resposta faz o dLocal Go
 * reenviar a cada 10 minutos por até 30 dias, então:
 * - assinatura inválida: 401
 * - erro temporário (API do dLocal Go fora do ar, falha no banco): 5xx, para reenviar
 * - erro definitivo (corpo sem payment_id, pedido desconhecido): 200, para não reenviar à toa
 */
@Slf4j
@RestController
@RequiredArgsConstructor
@RequestMapping("/dlocalgo")
public class DLocalGoWebhookController {

    private final DLocalGoSignatureValidator signatureValidator;
    private final DLocalGoPaymentProcessor paymentProcessor;
    private final ObjectMapper objectMapper;

    @PostMapping("/webhook")
    public ResponseEntity<String> handleWebhook(
            @RequestBody byte[] body,
            @RequestHeader(value = "Authorization", required = false) String authorization
    ) {
        // A assinatura é sobre os bytes exatos recebidos: não reserializar o JSON
        String rawBody = new String(body, StandardCharsets.UTF_8);

        if (!signatureValidator.isValid(rawBody, authorization)) {
            log.warn("Notificação dLocal Go com assinatura inválida: rejeitada.");
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).body("Invalid signature");
        }

        String paymentId;
        try {
            DLocalGoNotification notification = objectMapper.readValue(rawBody, DLocalGoNotification.class);
            paymentId = notification.paymentId();
        } catch (Exception e) {
            log.error("Notificação dLocal Go com corpo ilegível: {}", e.getMessage());
            return ResponseEntity.ok().build();
        }

        if (paymentId == null || paymentId.isBlank()) {
            log.error("Notificação dLocal Go sem payment_id.");
            return ResponseEntity.ok().build();
        }

        try {
            paymentProcessor.processNotification(paymentId);
            return ResponseEntity.ok().build();
        } catch (DLocalGoApiException e) {
            if (e.isRetryable()) {
                log.error("Erro temporário ao consultar o pagamento {}: {}. O dLocal Go vai reenviar.", paymentId, e.getMessage());
                return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE).build();
            }
            log.error("Pagamento {} não pôde ser consultado no dLocal Go: {}", paymentId, e.getMessage());
            return ResponseEntity.ok().build();
        } catch (Exception e) {
            log.error("Falha ao processar a notificação do pagamento {}. O dLocal Go vai reenviar.", paymentId, e);
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).build();
        }
    }
}
