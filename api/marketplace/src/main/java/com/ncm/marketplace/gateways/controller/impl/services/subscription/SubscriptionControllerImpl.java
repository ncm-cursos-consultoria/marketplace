package com.ncm.marketplace.gateways.controller.impl.services.subscription;

import com.ncm.marketplace.gateways.controller.interfaces.services.payment.SubscriptionController;
import com.ncm.marketplace.gateways.dtos.requests.services.subscription.CreateSubscriptionRequest;
import com.ncm.marketplace.gateways.dtos.responses.services.subscription.SubscriptionResponse;
import com.ncm.marketplace.usecases.services.payment.gateway.PaymentService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequiredArgsConstructor
@RequestMapping("/subscription")
@Tag(name = "Subscription")
public class SubscriptionControllerImpl implements SubscriptionController {

    private final PaymentService paymentService;

    @PostMapping("/enterprise")
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Make enterprise subscription")
    @Override
    public ResponseEntity<SubscriptionResponse> createEnterpriseSubscription(@Valid @RequestBody CreateSubscriptionRequest request) {
        return ResponseEntity.ok(paymentService.createEnterpriseSubscription(request));
    }

    @PostMapping("/user/candidate")
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Make user candidate subscription")
    @Override
    public ResponseEntity<SubscriptionResponse> createUserCandidateSubscription(@Valid @RequestBody CreateSubscriptionRequest request) {
        return ResponseEntity.ok(paymentService.createUserCandidateSubscription(request));
    }

    @DeleteMapping("/cancel/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(summary = "Cancel user subscription")
    @Override
    public ResponseEntity<Void> cancelSubscription(@PathVariable String id) {
        paymentService.cancelSubscription(id);
        return ResponseEntity.ok().build();
    }
}