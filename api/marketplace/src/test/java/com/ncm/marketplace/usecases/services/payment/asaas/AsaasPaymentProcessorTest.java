package com.ncm.marketplace.usecases.services.payment.asaas;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.ncm.marketplace.domains.enterprise.Enterprise;
import com.ncm.marketplace.domains.enums.AppointmentStatusEnum;
import com.ncm.marketplace.domains.enums.PaymentProviderEnum;
import com.ncm.marketplace.domains.enums.PlansEnum;
import com.ncm.marketplace.domains.enums.SubscriptionStatusEnum;
import com.ncm.marketplace.domains.mentorship.MentorshipAppointment;
import com.ncm.marketplace.domains.relationships.plan.enterprise.PlanEnterprise;
import com.ncm.marketplace.domains.relationships.plan.user.candidate.PlanUserCandidate;
import com.ncm.marketplace.domains.user.UserEnterprise;
import com.ncm.marketplace.domains.user.candidate.UserCandidate;
import com.ncm.marketplace.gateways.repositories.domains.mentorship.MentorshipAppointmentRepository;
import com.ncm.marketplace.gateways.repositories.domains.user.candidate.UserCandidateRepository;
import com.ncm.marketplace.gateways.repositories.domains.user.enterprise.UserEnterpriseRepository;
import com.ncm.marketplace.usecases.interfaces.enterprises.CrudEnterprise;
import com.ncm.marketplace.usecases.interfaces.mentorship.MentorshipAppointmentService;
import com.ncm.marketplace.usecases.interfaces.user.candidate.CrudUserCandidate;
import com.ncm.marketplace.usecases.services.payment.asaas.dto.AsaasPaymentResponse;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class AsaasPaymentProcessorTest {

    private final AsaasClient client = mock(AsaasClient.class);
    private final UserCandidateRepository candidateRepo = mock(UserCandidateRepository.class);
    private final UserEnterpriseRepository enterpriseRepo = mock(UserEnterpriseRepository.class);
    private final MentorshipAppointmentRepository mentorshipRepo = mock(MentorshipAppointmentRepository.class);
    private final CrudUserCandidate crudCandidate = mock(CrudUserCandidate.class);
    private final CrudEnterprise crudEnterprise = mock(CrudEnterprise.class);
    private final MentorshipAppointmentService mentorshipService = mock(MentorshipAppointmentService.class);
    private final ObjectMapper mapper = new ObjectMapper();

    private final AsaasPaymentProcessor processor = new AsaasPaymentProcessor(client, candidateRepo, enterpriseRepo,
            mentorshipRepo, crudCandidate, crudEnterprise, mentorshipService);

    private JsonNode event(String type, String paymentId, String subscription) throws Exception {
        String sub = subscription == null ? "null" : "\"" + subscription + "\"";
        return mapper.readTree("{\"id\":\"evt_1\",\"event\":\"" + type + "\",\"payment\":{\"id\":\"" + paymentId
                + "\",\"subscription\":" + sub + "}}");
    }

    private static AsaasPaymentResponse payment(String id, String status, String billingType, String checkout, String subscription) {
        return new AsaasPaymentResponse(id, "cus_1", subscription, checkout, billingType, status, null, null);
    }

    private static UserCandidate candidate() {
        UserCandidate candidate = new UserCandidate();
        candidate.setId("u1");
        candidate.setPlanUserCandidate(new PlanUserCandidate());
        return candidate;
    }

    // ---- candidato ----

    @Test
    void confirmedCardPaymentActivatesTheCandidateAndLinksTheSubscription() throws Exception {
        UserCandidate candidate = candidate();
        when(client.getPayment("pay_1")).thenReturn(payment("pay_1", "CONFIRMED", "CREDIT_CARD", "chk-1", "sub_1"));
        when(candidateRepo.findByAsaasSubscriptionId("sub_1")).thenReturn(Optional.empty());
        when(candidateRepo.findByAsaasCheckoutId("chk-1")).thenReturn(Optional.of(candidate));

        processor.process(event("PAYMENT_CONFIRMED", "pay_1", "sub_1"));

        assertEquals(PaymentProviderEnum.ASAAS, candidate.getPaymentProvider());
        assertEquals(SubscriptionStatusEnum.ACTIVE, candidate.getSubscriptionStatus());
        assertEquals("sub_1", candidate.getAsaasSubscriptionId());
        assertEquals("pay_1", candidate.getAsaasLastPaymentId());
        verify(crudCandidate).updateUserCandidatePlan("u1", PlansEnum.STANDARD.getName());
    }

    @Test
    void monthlyRenewalIsFoundBySubscriptionId() throws Exception {
        UserCandidate candidate = candidate();
        candidate.setAsaasSubscriptionId("sub_1");
        candidate.setAsaasLastPaymentId("pay_1");
        when(client.getPayment("pay_2")).thenReturn(payment("pay_2", "CONFIRMED", "CREDIT_CARD", null, "sub_1"));
        when(candidateRepo.findByAsaasSubscriptionId("sub_1")).thenReturn(Optional.of(candidate));

        processor.process(event("PAYMENT_CONFIRMED", "pay_2", "sub_1"));

        assertEquals("pay_2", candidate.getAsaasLastPaymentId());
        verify(crudCandidate).updateUserCandidatePlan("u1", PlansEnum.STANDARD.getName());
    }

    @Test
    void sameChargeIsProcessedOnlyOnce() throws Exception {
        UserCandidate candidate = candidate();
        candidate.setAsaasLastPaymentId("pay_1");
        when(client.getPayment("pay_1")).thenReturn(payment("pay_1", "RECEIVED", "CREDIT_CARD", "chk-1", "sub_1"));
        when(candidateRepo.findByAsaasSubscriptionId("sub_1")).thenReturn(Optional.of(candidate));

        // PAYMENT_CONFIRMED e, ~32 dias depois, PAYMENT_RECEIVED da mesma cobrança de cartão
        processor.process(event("PAYMENT_RECEIVED", "pay_1", "sub_1"));

        verify(crudCandidate, never()).updateUserCandidatePlan(anyString(), anyString());
    }

    @Test
    void pixPaymentActivatesOneMonthWithoutAutomaticRenewal() throws Exception {
        UserCandidate candidate = candidate();
        when(client.getPayment("pay_3")).thenReturn(payment("pay_3", "RECEIVED", "PIX", "chk-9", null));
        when(candidateRepo.findByAsaasCheckoutId("chk-9")).thenReturn(Optional.of(candidate));

        processor.process(event("PAYMENT_RECEIVED", "pay_3", null));

        // PENDING: o agendador rebaixa no vencimento em vez de prorrogar sozinho
        assertEquals(SubscriptionStatusEnum.PENDING, candidate.getSubscriptionStatus());
        verify(crudCandidate).updateUserCandidatePlan("u1", PlansEnum.STANDARD.getName());
    }

    @Test
    void pendingChargeChangesNothing() throws Exception {
        when(client.getPayment("pay_4")).thenReturn(payment("pay_4", "PENDING", "PIX", "chk-9", null));

        processor.process(event("PAYMENT_CONFIRMED", "pay_4", null));

        verifyNoInteractions(crudCandidate, crudEnterprise, mentorshipService);
    }

    @Test
    void unknownChargeIsIgnoredWithoutError() throws Exception {
        when(client.getPayment("pay_5")).thenReturn(payment("pay_5", "CONFIRMED", "PIX", "chk-x", null));
        when(candidateRepo.findByAsaasCheckoutId("chk-x")).thenReturn(Optional.empty());
        when(enterpriseRepo.findByAsaasCheckoutId("chk-x")).thenReturn(Optional.empty());
        when(mentorshipRepo.findByAsaasCheckoutId("chk-x")).thenReturn(Optional.empty());

        processor.process(event("PAYMENT_CONFIRMED", "pay_5", null));

        verifyNoInteractions(crudCandidate, crudEnterprise, mentorshipService);
    }

    // ---- empresa ----

    @Test
    void confirmedCardPaymentActivatesTheEnterprise() throws Exception {
        Enterprise enterprise = new Enterprise();
        enterprise.setId("e1");
        UserEnterprise user = new UserEnterprise();
        user.setId("ue1");
        user.setEnterprise(enterprise);
        when(client.getPayment("pay_6")).thenReturn(payment("pay_6", "CONFIRMED", "CREDIT_CARD", "chk-2", "sub_2"));
        when(candidateRepo.findByAsaasSubscriptionId("sub_2")).thenReturn(Optional.empty());
        when(candidateRepo.findByAsaasCheckoutId("chk-2")).thenReturn(Optional.empty());
        when(enterpriseRepo.findByAsaasSubscriptionId("sub_2")).thenReturn(Optional.empty());
        when(enterpriseRepo.findByAsaasCheckoutId("chk-2")).thenReturn(Optional.of(user));

        processor.process(event("PAYMENT_CONFIRMED", "pay_6", "sub_2"));

        assertEquals(PaymentProviderEnum.ASAAS, user.getPaymentProvider());
        assertEquals(SubscriptionStatusEnum.ACTIVE, user.getSubscriptionStatus());
        assertEquals("sub_2", user.getAsaasSubscriptionId());
        verify(crudEnterprise).updateEnterprisePlan("e1", PlansEnum.STANDARD.getName());
    }

    // ---- mentoria ----

    @Test
    void paidMentorshipIsConfirmedOnlyWhilePending() throws Exception {
        MentorshipAppointment appointment = new MentorshipAppointment();
        appointment.setId("a1");
        appointment.setStatus(AppointmentStatusEnum.PENDING);
        when(client.getPayment("pay_7")).thenReturn(payment("pay_7", "RECEIVED", "PIX", "chk-m", null));
        when(candidateRepo.findByAsaasCheckoutId("chk-m")).thenReturn(Optional.empty());
        when(enterpriseRepo.findByAsaasCheckoutId("chk-m")).thenReturn(Optional.empty());
        when(mentorshipRepo.findByAsaasCheckoutId("chk-m")).thenReturn(Optional.of(appointment));

        processor.process(event("PAYMENT_RECEIVED", "pay_7", null));

        verify(mentorshipService).confirmPaymentAsaas("a1", "pay_7");
    }

    @Test
    void paidMentorshipThatIsNoLongerPendingIsNotConfirmedAgain() throws Exception {
        MentorshipAppointment appointment = new MentorshipAppointment();
        appointment.setId("a2");
        appointment.setStatus(AppointmentStatusEnum.CANCELED_BY_CANDIDATE);
        when(client.getPayment("pay_8")).thenReturn(payment("pay_8", "RECEIVED", "PIX", "chk-n", null));
        when(candidateRepo.findByAsaasCheckoutId("chk-n")).thenReturn(Optional.empty());
        when(enterpriseRepo.findByAsaasCheckoutId("chk-n")).thenReturn(Optional.empty());
        when(mentorshipRepo.findByAsaasCheckoutId("chk-n")).thenReturn(Optional.of(appointment));

        processor.process(event("PAYMENT_RECEIVED", "pay_8", null));

        verify(mentorshipService, never()).confirmPaymentAsaas(anyString(), anyString());
    }

    // ---- falhas ----

    @Test
    void refusedRenewalMarksPastDueAndExpiresThePlanToday() throws Exception {
        UserCandidate candidate = candidate();
        candidate.setSubscriptionStatus(SubscriptionStatusEnum.ACTIVE);
        candidate.getPlanUserCandidate().setEndDate(LocalDate.now().plusMonths(1));
        when(candidateRepo.findByAsaasSubscriptionId("sub_1")).thenReturn(Optional.of(candidate));
        when(enterpriseRepo.findByAsaasSubscriptionId("sub_1")).thenReturn(Optional.empty());

        processor.process(event("PAYMENT_CREDIT_CARD_CAPTURE_REFUSED", "pay_9", "sub_1"));

        assertEquals(SubscriptionStatusEnum.PAST_DUE, candidate.getSubscriptionStatus());
        assertEquals(LocalDate.now(), candidate.getPlanUserCandidate().getEndDate());
        verifyNoInteractions(client);
    }

    @Test
    void failureOfAStandaloneChargeDoesNotTouchAnyone() throws Exception {
        processor.process(event("PAYMENT_OVERDUE", "pay_10", null));

        verifyNoInteractions(candidateRepo, enterpriseRepo, crudCandidate);
    }

    @Test
    void refusedEnterpriseRenewalMarksPastDue() throws Exception {
        PlanEnterprise plan = new PlanEnterprise();
        plan.setEndDate(LocalDate.now().plusMonths(1));
        Enterprise enterprise = new Enterprise();
        enterprise.setPlanEnterprise(plan);
        UserEnterprise user = new UserEnterprise();
        user.setEnterprise(enterprise);
        user.setSubscriptionStatus(SubscriptionStatusEnum.ACTIVE);
        when(candidateRepo.findByAsaasSubscriptionId("sub_2")).thenReturn(Optional.empty());
        when(enterpriseRepo.findByAsaasSubscriptionId("sub_2")).thenReturn(Optional.of(user));

        processor.process(event("PAYMENT_OVERDUE", "pay_11", "sub_2"));

        assertEquals(SubscriptionStatusEnum.PAST_DUE, user.getSubscriptionStatus());
        assertEquals(LocalDate.now(), plan.getEndDate());
    }

    @Test
    void otherEventsAreIgnored() throws Exception {
        processor.process(mapper.readTree("{\"id\":\"e\",\"event\":\"CHECKOUT_PAID\",\"checkout\":{\"id\":\"c\"}}"));
        processor.process(mapper.readTree("{\"id\":\"e2\",\"event\":\"SOMETHING_NEW\"}"));

        verifyNoInteractions(client, crudCandidate, crudEnterprise, mentorshipService);
    }
}

