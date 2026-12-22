package com.ncm.marketplace.domains.payment;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.Instant;

/**
 * Evento de webhook do Asaas já recebido. A chave é o "id" do evento: o Asaas entrega "pelo menos
 * uma vez", então o mesmo evento pode chegar repetido e só deve ser processado uma vez.
 */
@Getter
@Setter
@NoArgsConstructor
@Entity
public class AsaasWebhookEvent {

    @Id
    @Column(length = 255)
    private String id;

    private String eventType;
    private Instant receivedAt;
    /** Nulo enquanto o processamento não terminou com sucesso (será refeito se o Asaas reenviar). */
    private Instant processedAt;

    public AsaasWebhookEvent(String id, String eventType) {
        this.id = id;
        this.eventType = eventType;
        this.receivedAt = Instant.now();
    }
}
