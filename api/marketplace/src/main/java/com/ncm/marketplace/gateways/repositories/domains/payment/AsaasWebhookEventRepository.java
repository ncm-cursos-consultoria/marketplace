package com.ncm.marketplace.gateways.repositories.domains.payment;

import com.ncm.marketplace.domains.payment.AsaasWebhookEvent;
import org.springframework.data.jpa.repository.JpaRepository;

public interface AsaasWebhookEventRepository extends JpaRepository<AsaasWebhookEvent, String> {
}
