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
import com.ncm.marketplace.exceptions.NotFoundException;
import com.ncm.marketplace.gateways.dtos.requests.services.subscription.CreateSubscriptionRequest;
import com.ncm.marketplace.gateways.dtos.responses.services.subscription.SubscriptionResponse;
import com.ncm.marketplace.usecases.interfaces.enterprises.CrudEnterprise;
import com.ncm.marketplace.usecases.interfaces.mentorship.MentorshipAppointmentService;
import com.ncm.marketplace.usecases.services.payment.dlocalgo.DLocalGoClient;
import com.ncm.marketplace.usecases.services.payment.dlocalgo.DLocalGoPaymentTypes;
import com.ncm.marketplace.usecases.services.payment.dlocalgo.dto.DLocalGoPaymentRequest;
import com.ncm.marketplace.usecases.services.payment.dlocalgo.dto.DLocalGoPaymentResponse;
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
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.*;

class DLocalGoGatewayTest {

    private final DLocalGoClient client = mock(DLocalGoClient.class);
    private final UserCandidateQueryService candidateQuery = mock(UserCandidateQueryService.class);
    private final UserEnterpriseQueryService userEnterpriseQuery = mock(UserEnterpriseQueryService.class);
    private final EnterpriseQueryService enterpriseQuery = mock(EnterpriseQueryService.class);
    private final CrudEnterprise crudEnterprise = mock(CrudEnterprise.class);
    private final MentorshipAppointmentService mentorshipService = mock(MentorshipAppointmentService.class);
    private final MentorshipAppointmentQueryService mentorshipQuery = mock(MentorshipAppointmentQueryService.class);
    private final ModuleQueryService moduleQuery = mock(ModuleQueryService.class);

    private DLocalGoGateway gateway(int trialDays) {
        return new DLocalGoGateway(client, candidateQuery, userEnterpriseQuery, enterpriseQuery, crudEnterprise,
                mentorshipService, mentorshipQuery, moduleQuery,
                "https://front.test/", "https://api.test/", new BigDecimal("19.99"), new BigDecimal("549.00"),
                trialDays, "CREDIT_CARD,DEBIT_CARD");
    }

    private static DLocalGoPaymentResponse checkout(String token) {
        return new DLocalGoPaymentResponse("DP-1", null, "BRL", "BR", null, "PENDING", null, null,
                "x", "https://checkout.test/abc", token, null, null, null);
    }

    private static CreateSubscriptionRequest request(String id) {
        CreateSubscriptionRequest request = new CreateSubscriptionRequest();
        request.setId(id);
        return request;
    }

    private DLocalGoPaymentRequest sentRequest() {
        ArgumentCaptor<DLocalGoPaymentRequest> captor = ArgumentCaptor.forClass(DLocalGoPaymentRequest.class);
        verify(client).createPayment(captor.capture());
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
    void candidateSubscriptionCreatesRecurringCardCheckout() {
        UserCandidate user = candidate();
        when(candidateQuery.findByIdOrThrow("u1")).thenReturn(user);
        when(client.createPayment(any())).thenReturn(checkout("TOKEN-1"));

        SubscriptionResponse response = gateway(30).createUserCandidateSubscription(request("u1"));

        DLocalGoPaymentRequest sent = sentRequest();
        assertEquals(new BigDecimal("19.99"), sent.amount());
        assertEquals("BRL", sent.currency());
        assertEquals("PY", sent.country());
        assertEquals(Boolean.TRUE, sent.allowRecurring());
        assertEquals(DLocalGoPaymentTypes.CARD, sent.paymentType());
        assertTrue(sent.orderId().startsWith("CAND_u1_"));
        assertEquals("ana@test.com", sent.payer().email());
        assertEquals("https://front.test/br/payment/success", sent.successUrl());
        assertEquals("https://front.test/br/payment/failed", sent.backUrl());
        assertEquals("https://api.test/dlocalgo/webhook", sent.notificationUrl());

        assertEquals("https://checkout.test/abc", response.getCheckoutUrl());
        assertEquals("TOKEN-1", user.getDlocalCheckoutToken());
        // nada é ativado antes de o webhook confirmar o pagamento
        assertNull(user.getSubscriptionStatus());
        assertNull(user.getPaymentProvider());
    }

    @Test
    void abandonedCheckoutDoesNotReplaceTheTokenOfAnActiveSubscription() {
        UserCandidate user = candidate();
        user.setPaymentProvider(PaymentProviderEnum.DLOCALGO);
        user.setSubscriptionStatus(SubscriptionStatusEnum.ACTIVE);
        user.setDlocalCheckoutToken("ACTIVE-TOKEN");
        when(candidateQuery.findByIdOrThrow("u1")).thenReturn(user);
        when(client.createPayment(any())).thenReturn(checkout("NEW-TOKEN"));

        gateway(30).createUserCandidateSubscription(request("u1"));

        assertEquals("ACTIVE-TOKEN", user.getDlocalCheckoutToken());
    }

    // ---- empresa ----

    @Test
    void firstEnterpriseSubscriptionStartsTrialWithoutCallingTheGateway() {
        PlanEnterprise plan = new PlanEnterprise();
        UserEnterprise user = enterpriseUser(plan);

        SubscriptionResponse response = gateway(30).createEnterpriseSubscription(request("ue1"));

        verifyNoInteractions(client);
        verify(crudEnterprise).updateEnterprisePlan("e1", PlansEnum.STANDARD.getName());
        assertEquals("trialing", response.getStatus());
        assertNull(response.getCheckoutUrl());
        assertEquals(PaymentProviderEnum.DLOCALGO, user.getPaymentProvider());
        assertEquals(SubscriptionStatusEnum.PENDING, user.getSubscriptionStatus());
        assertEquals(LocalDate.now(), user.getDlocalTrialStartedAt());
        assertEquals(LocalDate.now().plusDays(30), plan.getEndDate());
    }

    @Test
    void usedTrialGoesToCheckout() {
        UserEnterprise user = enterpriseUser(new PlanEnterprise());
        user.setDlocalTrialStartedAt(LocalDate.now().minusDays(40));
        when(client.createPayment(any())).thenReturn(checkout("TOKEN-E"));

        SubscriptionResponse response = gateway(30).createEnterpriseSubscription(request("ue1"));

        DLocalGoPaymentRequest sent = sentRequest();
        assertEquals(new BigDecimal("549.00"), sent.amount());
        assertTrue(sent.orderId().startsWith("ENT_ue1_"));
        assertEquals("https://checkout.test/abc", response.getCheckoutUrl());
        assertEquals("TOKEN-E", user.getDlocalCheckoutToken());
        verify(crudEnterprise, never()).updateEnterprisePlan(anyString(), anyString());
    }

    @Test
    void formerStripeCustomerDoesNotGetAnotherTrial() {
        UserEnterprise user = enterpriseUser(new PlanEnterprise());
        user.setStripeCustomerId("cus_123");
        when(client.createPayment(any())).thenReturn(checkout("TOKEN-E"));

        gateway(30).createEnterpriseSubscription(request("ue1"));

        verify(client).createPayment(any());
        verify(crudEnterprise, never()).updateEnterprisePlan(anyString(), anyString());
    }

    @Test
    void trialDisabledByConfigGoesStraightToCheckout() {
        enterpriseUser(new PlanEnterprise());
        when(client.createPayment(any())).thenReturn(checkout("TOKEN-E"));

        SubscriptionResponse response = gateway(0).createEnterpriseSubscription(request("ue1"));

        assertEquals("pending", response.getStatus());
        verify(client).createPayment(any());
    }

    // ---- mentoria ----

    private MentorshipAppointment appointment(Double valuePerHour, AppointmentStatusEnum status) {
        Module module = new Module();
        module.setId("m1");
        module.setTitle("Mentoria de Carreira");
        module.setMentorshipValuePerHour(valuePerHour);
        MentorshipAppointment appointment = new MentorshipAppointment();
        appointment.setStatus(status);
        appointment.setModule(module);
        appointment.setCandidate(candidate());
        when(mentorshipQuery.findByIdOrThrow("a1")).thenReturn(appointment);
        when(moduleQuery.findByIdOrThrow("m1")).thenReturn(module);
        return appointment;
    }

    @Test
    void paidMentorshipChargesValueTimesFees() {
        appointment(100.0, AppointmentStatusEnum.PENDING);
        when(client.createPayment(any())).thenReturn(checkout(null));

        Map<String, String> result = gateway(30).createMentorshipPayment("a1");

        DLocalGoPaymentRequest sent = sentRequest();
        assertEquals(new BigDecimal("146.00"), sent.amount());
        assertTrue(sent.orderId().startsWith("MENT_a1_"));
        assertNull(sent.allowRecurring());
        assertEquals("CREDIT_CARD,DEBIT_CARD", sent.paymentType());
        assertEquals("https://checkout.test/abc", result.get("checkoutUrl"));
    }

    @Test
    void freeMentorshipIsConfirmedWithoutTheGateway() throws Exception {
        appointment(0.0, AppointmentStatusEnum.PENDING);

        Map<String, String> result = gateway(30).createMentorshipPayment("a1");

        verifyNoInteractions(client);
        verify(mentorshipService).confirmPayment("a1", null);
        assertEquals("true", result.get("free"));
    }

    @Test
    void mentorshipNotAwaitingPaymentIsRejected() {
        appointment(100.0, AppointmentStatusEnum.PAID);

        assertThrows(com.ncm.marketplace.exceptions.IllegalStateException.class,
                () -> gateway(30).createMentorshipPayment("a1"));
        verifyNoInteractions(client);
    }

    @Test
    void mentorshipAmountRoundsToCents() {
        assertEquals(new BigDecimal("146.00"), DLocalGoGateway.mentorshipAmount(100.0));
        assertEquals(new BigDecimal("48.66"), DLocalGoGateway.mentorshipAmount(33.33));
    }

    // ---- cancelamento ----

    @Test
    void cancelStopsRenewalsForCandidate() {
        UserCandidate user = candidate();
        user.setSubscriptionStatus(SubscriptionStatusEnum.ACTIVE);
        when(enterpriseQuery.existsById("u1")).thenReturn(false);
        when(candidateQuery.existsById("u1")).thenReturn(true);
        when(candidateQuery.findByIdOrThrow("u1")).thenReturn(user);

        gateway(30).cancelSubscription("u1");

        assertEquals(SubscriptionStatusEnum.CANCELED, user.getSubscriptionStatus());
    }

    @Test
    void cancelStopsRenewalsForEnterprise() {
        UserEnterprise user = enterpriseUser(new PlanEnterprise());
        user.setSubscriptionStatus(SubscriptionStatusEnum.ACTIVE);
        when(enterpriseQuery.existsById("e1")).thenReturn(true);
        when(enterpriseQuery.findByIdOrThrow("e1")).thenReturn(user.getEnterprise());
        user.getEnterprise().setUserEnterprise(user);

        gateway(30).cancelSubscription("e1");

        assertEquals(SubscriptionStatusEnum.CANCELED, user.getSubscriptionStatus());
    }

    @Test
    void cancelUnknownIdIsNotFound() {
        assertThrows(NotFoundException.class, () -> gateway(30).cancelSubscription("ghost"));
    }
}


