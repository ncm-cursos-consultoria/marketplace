package com.ncm.marketplace.usecases.services.payment.gateway;

import com.ncm.marketplace.domains.enums.PaymentProviderEnum;
import com.ncm.marketplace.gateways.dtos.requests.services.subscription.CreateSubscriptionRequest;
import com.ncm.marketplace.gateways.dtos.responses.services.subscription.SubscriptionResponse;

import java.util.Map;

/**
 * Operações de cobrança que dependem do gateway de pagamento (hoje: dLocal Go).
 */
public interface PaymentGateway {

    PaymentProviderEnum provider();

    SubscriptionResponse createEnterpriseSubscription(CreateSubscriptionRequest request);

    SubscriptionResponse createUserCandidateSubscription(CreateSubscriptionRequest request);

    void cancelSubscription(String id);

    /** Inicia o pagamento de uma mentoria. Retorna, entre outros, a chave "checkoutUrl". */
    Map<String, String> createMentorshipPayment(String appointmentId);
}
