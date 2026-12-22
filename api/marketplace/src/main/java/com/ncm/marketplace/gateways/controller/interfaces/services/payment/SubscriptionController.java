package com.ncm.marketplace.gateways.controller.interfaces.services.payment;

import com.ncm.marketplace.gateways.dtos.requests.services.subscription.CreateSubscriptionRequest;
import com.ncm.marketplace.gateways.dtos.responses.services.subscription.SubscriptionResponse;
import org.springframework.http.ResponseEntity;

public interface SubscriptionController {
    ResponseEntity<SubscriptionResponse> createEnterpriseSubscription(CreateSubscriptionRequest request);
    ResponseEntity<SubscriptionResponse> createUserCandidateSubscription(CreateSubscriptionRequest request);
    ResponseEntity<Void> cancelSubscription(String id);
}
