package com.ncm.marketplace.usecases.services.payment.gateway;

import com.ncm.marketplace.domains.enterprise.Enterprise;
import com.ncm.marketplace.domains.enums.PaymentProviderEnum;
import com.ncm.marketplace.domains.enums.SubscriptionStatusEnum;
import com.ncm.marketplace.domains.user.UserEnterprise;
import com.ncm.marketplace.domains.user.candidate.UserCandidate;
import com.ncm.marketplace.exceptions.BadRequestException;
import com.ncm.marketplace.exceptions.NotFoundException;
import com.ncm.marketplace.gateways.dtos.requests.services.subscription.CreateSubscriptionRequest;
import com.ncm.marketplace.usecases.services.query.enterprises.EnterpriseQueryService;
import com.ncm.marketplace.usecases.services.query.user.candidate.UserCandidateQueryService;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class PaymentServiceTest {

    private final EnterpriseQueryService enterpriseQueryService = mock(EnterpriseQueryService.class);
    private final UserCandidateQueryService userCandidateQueryService = mock(UserCandidateQueryService.class);

    private final PaymentGateway dlocal = gateway(PaymentProviderEnum.DLOCALGO);

    private static PaymentGateway gateway(PaymentProviderEnum provider) {
        PaymentGateway gateway = mock(PaymentGateway.class);
        when(gateway.provider()).thenReturn(provider);
        return gateway;
    }

    private final PaymentGateway asaas = gateway(PaymentProviderEnum.ASAAS);

    private PaymentService service(List<PaymentGateway> gateways, String countries) {
        return new PaymentService(gateways, enterpriseQueryService, userCandidateQueryService, countries);
    }

    private PaymentService service() {
        return service(List.of(dlocal, asaas), "BR,PY");
    }

    @Test
    void brazilGoesToAsaasAndParaguayToDLocalGo() {
        PaymentService service = service();

        assertSame(asaas, service.forCountry("BR"));
        assertSame(asaas, service.forCountry("br"));
        assertSame(dlocal, service.forCountry("PY"));
    }

    @Test
    void missingCountryDefaultsToBrazil() {
        assertSame(asaas, service().forCountry(null));
        assertSame(asaas, service().forCountry(""));
    }

    @Test
    void unknownCountryIsRejected() {
        assertThrows(BadRequestException.class, () -> service().forCountry("AR"));
    }

    @Test
    void disabledCountryIsRejected() {
        PaymentService brazilOnly = service(List.of(dlocal, asaas), "BR");

        assertSame(asaas, brazilOnly.forCountry("BR"));
        assertThrows(BadRequestException.class, () -> brazilOnly.forCountry("PY"));
    }

    @Test
    void failsAtStartupWhenTheGatewayOfAnEnabledCountryDoesNotExist() {
        assertThrows(IllegalStateException.class, () -> service(List.of(dlocal), "BR,PY"));
        // Com o Brasil desligado, o Asaas não é exigido
        service(List.of(dlocal), "PY");
    }

    @Test
    void newChargesFollowTheChosenCountry() {
        PaymentService service = service();
        CreateSubscriptionRequest brazil = new CreateSubscriptionRequest();
        CreateSubscriptionRequest paraguay = new CreateSubscriptionRequest();
        paraguay.setPaymentCountry("PY");

        service.createUserCandidateSubscription(brazil);
        service.createEnterpriseSubscription(paraguay);
        service.createMentorshipPayment("appt-1", "BR");
        service.createMentorshipPayment("appt-2", "PY");

        verify(asaas).createUserCandidateSubscription(brazil);
        verify(dlocal).createEnterpriseSubscription(paraguay);
        verify(asaas).createMentorshipPayment("appt-1");
        verify(dlocal).createMentorshipPayment("appt-2");
    }

    @Test
    void pixIsOnlyAvailableInBrazil() {
        CreateSubscriptionRequest pixBrazil = new CreateSubscriptionRequest();
        pixBrazil.setPaymentMethod("PIX");
        CreateSubscriptionRequest pixParaguay = new CreateSubscriptionRequest();
        pixParaguay.setPaymentMethod("PIX");
        pixParaguay.setPaymentCountry("PY");

        service().createUserCandidateSubscription(pixBrazil);
        verify(asaas).createUserCandidateSubscription(pixBrazil);

        assertThrows(BadRequestException.class, () -> service().createUserCandidateSubscription(pixParaguay));
        assertThrows(BadRequestException.class, () -> service().createEnterpriseSubscription(pixParaguay));
    }

    @Test
    void cancelUsesTheGatewayOfTheAsaasSubscription() {
        UserCandidate candidate = new UserCandidate();
        candidate.setPaymentProvider(PaymentProviderEnum.ASAAS);
        when(enterpriseQueryService.existsById("c9")).thenReturn(false);
        when(userCandidateQueryService.existsById("c9")).thenReturn(true);
        when(userCandidateQueryService.findByIdOrThrow("c9")).thenReturn(candidate);

        service().cancelSubscription("c9");

        verify(asaas).cancelSubscription("c9");
        verify(dlocal, never()).cancelSubscription("c9");
    }

    @Test
    void cancelUsesTheGatewayOfTheCandidateSubscription() {
        UserCandidate candidate = new UserCandidate();
        candidate.setPaymentProvider(PaymentProviderEnum.DLOCALGO);
        when(enterpriseQueryService.existsById("c1")).thenReturn(false);
        when(userCandidateQueryService.existsById("c1")).thenReturn(true);
        when(userCandidateQueryService.findByIdOrThrow("c1")).thenReturn(candidate);

        service().cancelSubscription("c1");

        verify(dlocal).cancelSubscription("c1");
    }

    @Test
    void cancelUsesTheGatewayOfTheEnterpriseUser() {
        UserEnterprise user = new UserEnterprise();
        user.setPaymentProvider(PaymentProviderEnum.DLOCALGO);
        Enterprise enterprise = mock(Enterprise.class);
        when(enterprise.getUserEnterprise()).thenReturn(user);
        when(enterpriseQueryService.existsById("e1")).thenReturn(true);
        when(enterpriseQueryService.findByIdOrThrow("e1")).thenReturn(enterprise);

        service().cancelSubscription("e1");

        verify(dlocal).cancelSubscription("e1");
    }

    @Test
    void cancelOfLegacyStripeCandidateOnlyMarksItCanceled() {
        UserCandidate legacy = new UserCandidate(); // paymentProvider nulo = Stripe (legado)
        legacy.setSubscriptionStatus(SubscriptionStatusEnum.ACTIVE);
        when(enterpriseQueryService.existsById("c2")).thenReturn(false);
        when(userCandidateQueryService.existsById("c2")).thenReturn(true);
        when(userCandidateQueryService.findByIdOrThrow("c2")).thenReturn(legacy);

        service().cancelSubscription("c2");

        assertEquals(SubscriptionStatusEnum.CANCELED, legacy.getSubscriptionStatus());
        verify(dlocal, never()).cancelSubscription("c2");
    }

    @Test
    void cancelOfLegacyStripeEnterpriseOnlyMarksItCanceled() {
        UserEnterprise legacy = new UserEnterprise();
        legacy.setSubscriptionStatus(SubscriptionStatusEnum.ACTIVE);
        Enterprise enterprise = mock(Enterprise.class);
        when(enterprise.getUserEnterprise()).thenReturn(legacy);
        when(enterpriseQueryService.existsById("e2")).thenReturn(true);
        when(enterpriseQueryService.findByIdOrThrow("e2")).thenReturn(enterprise);

        service().cancelSubscription("e2");

        assertEquals(SubscriptionStatusEnum.CANCELED, legacy.getSubscriptionStatus());
    }

    @Test
    void cancelOfUnknownIdReportsNotFound() {
        when(enterpriseQueryService.existsById("x")).thenReturn(false);
        when(userCandidateQueryService.existsById("x")).thenReturn(false);

        assertThrows(NotFoundException.class, () -> service().cancelSubscription("x"));
    }
}
