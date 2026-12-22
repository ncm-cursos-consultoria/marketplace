package com.ncm.marketplace.usecases.services.payment.gateway;

import com.ncm.marketplace.domains.catalog.Module;
import com.ncm.marketplace.domains.enterprise.Enterprise;
import com.ncm.marketplace.domains.enums.AppointmentStatusEnum;
import com.ncm.marketplace.domains.enums.PaymentProviderEnum;
import com.ncm.marketplace.domains.enums.PlansEnum;
import com.ncm.marketplace.domains.enums.SubscriptionStatusEnum;
import com.ncm.marketplace.domains.mentorship.MentorshipAppointment;
import com.ncm.marketplace.domains.relationships.plan.enterprise.PlanEnterprise;
import com.ncm.marketplace.domains.user.UserEnterprise;
import com.ncm.marketplace.domains.user.candidate.UserCandidate;
import com.ncm.marketplace.exceptions.IllegalStateException;
import com.ncm.marketplace.gateways.dtos.requests.services.subscription.CreateSubscriptionRequest;
import com.ncm.marketplace.gateways.dtos.responses.services.subscription.SubscriptionResponse;
import com.ncm.marketplace.usecases.interfaces.enterprises.CrudEnterprise;
import com.ncm.marketplace.usecases.interfaces.mentorship.MentorshipAppointmentService;
import com.ncm.marketplace.usecases.services.payment.asaas.AsaasApiException;
import com.ncm.marketplace.usecases.services.payment.asaas.AsaasClient;
import com.ncm.marketplace.usecases.services.payment.asaas.dto.AsaasCheckoutRequest;
import com.ncm.marketplace.usecases.services.payment.asaas.dto.AsaasCheckoutResponse;
import com.ncm.marketplace.usecases.services.query.catalog.ModuleQueryService;
import com.ncm.marketplace.usecases.services.query.enterprises.EnterpriseQueryService;
import com.ncm.marketplace.usecases.services.query.mentorship.MentorshipAppointmentQueryService;
import com.ncm.marketplace.usecases.services.query.user.UserEnterpriseQueryService;
import com.ncm.marketplace.usecases.services.query.user.candidate.UserCandidateQueryService;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class AsaasGatewayTest {

    private final AsaasClient client = mock(AsaasClient.class);
    private final UserCandidateQueryService candidateQuery = mock(UserCandidateQueryService.class);
    private final UserEnterpriseQueryService userEnterpriseQuery = mock(UserEnterpriseQueryService.class);
    private final EnterpriseQueryService enterpriseQuery = mock(EnterpriseQueryService.class);
    private final CrudEnterprise crudEnterprise = mock(CrudEnterprise.class);
    private final MentorshipAppointmentService mentorshipService = mock(MentorshipAppointmentService.class);
    private final MentorshipAppointmentQueryService mentorshipQuery = mock(MentorshipAppointmentQueryService.class);
    private final ModuleQueryService moduleQuery = mock(ModuleQueryService.class);

    private AsaasGateway gateway(int trialDays, boolean prefill) {
        return new AsaasGateway(client, candidateQuery, userEnterpriseQuery, enterpriseQuery, crudEnterprise,
                mentorshipService, mentorshipQuery, moduleQuery,
                "https://front.test/", new BigDecimal("19.99"), new BigDecimal("549.00"),
                trialDays, 60, prefill, "");
    }

    private AsaasGateway gateway(int trialDays) {
        return gateway(trialDays, false);
    }

    private static AsaasCheckoutResponse checkout() {
        return new AsaasCheckoutResponse("chk-1", "https://sandbox.asaas.com/checkoutSession/show/chk-1", "ACTIVE");
    }

    private static CreateSubscriptionRequest request(String id, String method) {
        CreateSubscriptionRequest request = new CreateSubscriptionRequest();
        request.setId(id);
        request.setPaymentMethod(method);
        return request;
    }

    private AsaasCheckoutRequest sent() {
        ArgumentCaptor<AsaasCheckoutRequest> captor = ArgumentCaptor.forClass(AsaasCheckoutRequest.class);
        verify(client).createCheckout(captor.capture());
        return captor.getValue();
    }

    private static UserCandidate candidate() {
        UserCandidate user = new UserCandidate();
        user.setId("u1");
        user.setEmail("ana@test.com");
        user.setFirstName("Ana");
        user.setLastName("Souza");
        return user;
    }

    private UserEnterprise enterpriseUser(PlanEnterprise plan) {
        Enterprise enterprise = new Enterprise();
        enterprise.setId("e1");
        enterprise.setLegalName("Empresa LTDA");
        enterprise.setPlan(PlansEnum.BASIC.getName());
        enterprise.setPlanEnterprise(plan);
        UserEnterprise user = new UserEnterprise();
        user.setId("ue1");
        user.setEmail("rh@empresa.com");
        user.setEnterprise(enterprise);
        when(userEnterpriseQuery.findByIdOrThrow("ue1")).thenReturn(user);
        return user;
    }

    // ---- candidato ----

    @Test
    void candidateCardCreatesRecurringMonthlyCheckoutStartingToday() {
        UserCandidate user = candidate();
        when(candidateQuery.findByIdOrThrow("u1")).thenReturn(user);
        when(client.createCheckout(any())).thenReturn(checkout());

        SubscriptionResponse response = gateway(30).createUserCandidateSubscription(request("u1", null));

        AsaasCheckoutRequest sent = sent();
        assertEquals(java.util.List.of("CREDIT_CARD"), sent.billingTypes());
        assertEquals(java.util.List.of("RECURRENT"), sent.chargeTypes());
        assertEquals("MONTHLY", sent.subscription().cycle());
        assertEquals(LocalDate.now().toString(), sent.subscription().nextDueDate());
        assertEquals(new BigDecimal("19.99"), sent.items().get(0).value());
        assertEquals(1, sent.items().get(0).quantity());
        assertNotNull(sent.items().get(0).imageBase64());
        assertEquals("https://front.test/br/payment/success", sent.callback().successUrl());
        assertEquals("https://front.test/br/payment/failed", sent.callback().cancelUrl());
        assertTrue(sent.externalReference().startsWith("CAND_u1_"));
        assertNull(sent.customerData());

        assertEquals("https://sandbox.asaas.com/checkoutSession/show/chk-1", response.getCheckoutUrl());
        assertEquals("chk-1", user.getAsaasCheckoutId());
        // nada é ativado antes de o webhook confirmar o pagamento
        assertNull(user.getSubscriptionStatus());
        assertNull(user.getPaymentProvider());
    }

    @Test
    void candidatePixCreatesOneMonthDetachedCheckout() {
        when(candidateQuery.findByIdOrThrow("u1")).thenReturn(candidate());
        when(client.createCheckout(any())).thenReturn(checkout());

        gateway(30).createUserCandidateSubscription(request("u1", "PIX"));

        AsaasCheckoutRequest sent = sent();
        assertEquals(java.util.List.of("PIX"), sent.billingTypes());
        assertEquals(java.util.List.of("DETACHED"), sent.chargeTypes());
        assertNull(sent.subscription());
    }

    @Test
    void customerDataIsOnlySentWhenPrefillIsOn() {
        when(candidateQuery.findByIdOrThrow("u1")).thenReturn(candidate());
        when(client.createCheckout(any())).thenReturn(checkout());

        gateway(30, true).createUserCandidateSubscription(request("u1", null));

        assertEquals("ana@test.com", sent().customerData().email());
    }

    @Test
    void missingCheckoutLinkIsAnError() {
        when(candidateQuery.findByIdOrThrow("u1")).thenReturn(candidate());
        when(client.createCheckout(any())).thenReturn(new AsaasCheckoutResponse("chk-1", null, "ACTIVE"));

        assertThrows(java.lang.IllegalStateException.class,
                () -> gateway(30).createUserCandidateSubscription(request("u1", null)));
    }

    // ---- empresa ----

    @Test
    void firstEnterpriseSubscriptionStartsTheFreeTrialWithoutCallingAsaas() {
        PlanEnterprise plan = new PlanEnterprise();
        UserEnterprise user = enterpriseUser(plan);

        SubscriptionResponse response = gateway(30).createEnterpriseSubscription(request("ue1", null));

        assertEquals("trialing", response.getStatus());
        assertEquals(PaymentProviderEnum.ASAAS, user.getPaymentProvider());
        assertEquals(SubscriptionStatusEnum.PENDING, user.getSubscriptionStatus());
        assertEquals(LocalDate.now(), user.getDlocalTrialStartedAt());
        assertEquals(LocalDate.now().plusDays(30), plan.getEndDate());
        verify(crudEnterprise).updateEnterprisePlan("e1", PlansEnum.STANDARD.getName());
        verifyNoInteractions(client);
    }

    @Test
    void enterpriseAfterTheTrialPaysTheCurrentPrice() {
        UserEnterprise user = enterpriseUser(new PlanEnterprise());
        user.setDlocalTrialStartedAt(LocalDate.now().minusDays(40));
        when(client.createCheckout(any())).thenReturn(checkout());

        gateway(30).createEnterpriseSubscription(request("ue1", null));

        AsaasCheckoutRequest sent = sent();
        assertEquals(new BigDecimal("549.00"), sent.items().get(0).value());
        assertTrue(sent.externalReference().startsWith("ENT_ue1_"));
        assertEquals("chk-1", user.getAsaasCheckoutId());
    }

    // ---- cancelamento ----

    @Test
    void cancelDeletesTheAsaasSubscriptionAndMarksCanceled() {
        UserCandidate user = candidate();
        user.setAsaasSubscriptionId("sub_1");
        when(enterpriseQuery.existsById("u1")).thenReturn(false);
        when(candidateQuery.existsById("u1")).thenReturn(true);
        when(candidateQuery.findByIdOrThrow("u1")).thenReturn(user);

        gateway(30).cancelSubscription("u1");

        verify(client).cancelSubscription("sub_1");
        assertEquals(SubscriptionStatusEnum.CANCELED, user.getSubscriptionStatus());
    }

    @Test
    void cancelOfPixUserWithoutSubscriptionOnlyMarksCanceled() {
        UserCandidate user = candidate();
        when(enterpriseQuery.existsById("u1")).thenReturn(false);
        when(candidateQuery.existsById("u1")).thenReturn(true);
        when(candidateQuery.findByIdOrThrow("u1")).thenReturn(user);

        gateway(30).cancelSubscription("u1");

        verifyNoInteractions(client);
        assertEquals(SubscriptionStatusEnum.CANCELED, user.getSubscriptionStatus());
    }

    @Test
    void cancelWhenAsaasDoesNotKnowTheSubscriptionStillCancelsLocally() {
        UserCandidate user = candidate();
        user.setAsaasSubscriptionId("sub_x");
        when(enterpriseQuery.existsById("u1")).thenReturn(false);
        when(candidateQuery.existsById("u1")).thenReturn(true);
        when(candidateQuery.findByIdOrThrow("u1")).thenReturn(user);
        doThrow(new AsaasApiException(404, null, "não encontrada")).when(client).cancelSubscription("sub_x");

        gateway(30).cancelSubscription("u1");

        assertEquals(SubscriptionStatusEnum.CANCELED, user.getSubscriptionStatus());
    }

    @Test
    void cancelWithAsaasOutageFailsSoItCanBeRetried() {
        UserCandidate user = candidate();
        user.setAsaasSubscriptionId("sub_1");
        when(enterpriseQuery.existsById("u1")).thenReturn(false);
        when(candidateQuery.existsById("u1")).thenReturn(true);
        when(candidateQuery.findByIdOrThrow("u1")).thenReturn(user);
        doThrow(new AsaasApiException(503, null, "fora do ar")).when(client).cancelSubscription("sub_1");

        assertThrows(AsaasApiException.class, () -> gateway(30).cancelSubscription("u1"));
        assertNull(user.getSubscriptionStatus());
    }

    // ---- mentoria ----

    private MentorshipAppointment appointment(Double valuePerHour, AppointmentStatusEnum status) {
        Module module = new Module();
        module.setId("m1");
        module.setTitle("Java");
        module.setMentorshipValuePerHour(valuePerHour);
        MentorshipAppointment appointment = new MentorshipAppointment();
        appointment.setId("a1");
        appointment.setStatus(status);
        appointment.setModule(module);
        appointment.setCandidate(candidate());
        when(mentorshipQuery.findByIdOrThrow("a1")).thenReturn(appointment);
        when(moduleQuery.findByIdOrThrow("m1")).thenReturn(module);
        return appointment;
    }

    @Test
    void mentorshipChargesHourlyValueTimes146WithPixAndCard() {
        MentorshipAppointment appointment = appointment(100.0, AppointmentStatusEnum.PENDING);
        when(client.createCheckout(any())).thenReturn(checkout());

        Map<String, String> result = gateway(30).createMentorshipPayment("a1");

        AsaasCheckoutRequest sent = sent();
        assertEquals(new BigDecimal("146.00"), sent.items().get(0).value());
        assertEquals(java.util.List.of("PIX", "CREDIT_CARD"), sent.billingTypes());
        assertEquals(java.util.List.of("DETACHED"), sent.chargeTypes());
        assertEquals("https://sandbox.asaas.com/checkoutSession/show/chk-1", result.get("checkoutUrl"));
        assertEquals("chk-1", appointment.getAsaasCheckoutId());
    }

    @Test
    void freeMentorshipIsConfirmedWithoutAsaas() throws Exception {
        appointment(0.0, AppointmentStatusEnum.PENDING);

        Map<String, String> result = gateway(30).createMentorshipPayment("a1");

        assertEquals("true", result.get("free"));
        verify(mentorshipService).confirmPayment("a1", null);
        verifyNoInteractions(client);
    }

    @Test
    void mentorshipNoLongerPendingCannotBePaid() {
        appointment(100.0, AppointmentStatusEnum.CANCELED_BY_CANDIDATE);

        assertThrows(IllegalStateException.class, () -> gateway(30).createMentorshipPayment("a1"));
        verifyNoInteractions(client);
    }
}
