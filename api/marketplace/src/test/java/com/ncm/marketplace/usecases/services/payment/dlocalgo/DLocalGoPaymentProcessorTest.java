package com.ncm.marketplace.usecases.services.payment.dlocalgo;

import com.ncm.marketplace.domains.enterprise.Enterprise;
import com.ncm.marketplace.domains.enums.AppointmentStatusEnum;
import com.ncm.marketplace.domains.enums.PaymentProviderEnum;
import com.ncm.marketplace.domains.enums.PlansEnum;
import com.ncm.marketplace.domains.enums.SubscriptionStatusEnum;
import com.ncm.marketplace.domains.mentorship.MentorshipAppointment;
import com.ncm.marketplace.domains.user.UserEnterprise;
import com.ncm.marketplace.domains.user.candidate.UserCandidate;
import com.ncm.marketplace.exceptions.NotFoundException;
import com.ncm.marketplace.usecases.interfaces.enterprises.CrudEnterprise;
import com.ncm.marketplace.usecases.interfaces.mentorship.MentorshipAppointmentService;
import com.ncm.marketplace.usecases.interfaces.user.candidate.CrudUserCandidate;
import com.ncm.marketplace.usecases.services.payment.dlocalgo.dto.DLocalGoPaymentResponse;
import com.ncm.marketplace.usecases.services.query.mentorship.MentorshipAppointmentQueryService;
import com.ncm.marketplace.usecases.services.query.user.UserEnterpriseQueryService;
import com.ncm.marketplace.usecases.services.query.user.candidate.UserCandidateQueryService;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.*;

class DLocalGoPaymentProcessorTest {

    private final DLocalGoClient client = mock(DLocalGoClient.class);
    private final UserCandidateQueryService candidateQuery = mock(UserCandidateQueryService.class);
    private final UserEnterpriseQueryService enterpriseQuery = mock(UserEnterpriseQueryService.class);
    private final CrudUserCandidate crudCandidate = mock(CrudUserCandidate.class);
    private final CrudEnterprise crudEnterprise = mock(CrudEnterprise.class);
    private final MentorshipAppointmentService mentorshipService = mock(MentorshipAppointmentService.class);
    private final MentorshipAppointmentQueryService mentorshipQuery = mock(MentorshipAppointmentQueryService.class);

    private final DLocalGoPaymentProcessor processor = new DLocalGoPaymentProcessor(
            client, candidateQuery, enterpriseQuery, crudCandidate, crudEnterprise, mentorshipService, mentorshipQuery);

    private static DLocalGoPaymentResponse payment(String id, String status, String orderId, String token) {
        return new DLocalGoPaymentResponse(id, null, "BRL", "BR", null, status, null, null, orderId, null, token, null, null, null);
    }

    private static UserCandidate candidate(String id) {
        UserCandidate user = new UserCandidate();
        user.setId(id);
        return user;
    }

    // ---- mentoria ----

    @Test
    void paidMentorshipIsConfirmedOnce() throws Exception {
        MentorshipAppointment appointment = new MentorshipAppointment();
        appointment.setStatus(AppointmentStatusEnum.PENDING);
        when(mentorshipQuery.findByIdOrThrow("a1")).thenReturn(appointment);

        processor.apply(payment("DP-1", "PAID", "MENT_a1_abc", null), null);

        verify(mentorshipService).confirmPaymentDLocalGo("a1", "DP-1");
    }

    @Test
    void duplicateMentorshipNotificationIsIgnored() throws Exception {
        MentorshipAppointment appointment = new MentorshipAppointment();
        appointment.setStatus(AppointmentStatusEnum.PAID);
        appointment.setDlocalPaymentId("DP-1");
        when(mentorshipQuery.findByIdOrThrow("a1")).thenReturn(appointment);

        processor.apply(payment("DP-1", "PAID", "MENT_a1_abc", null), null);

        verify(mentorshipService, never()).confirmPaymentDLocalGo(anyString(), anyString());
    }

    @Test
    void paidMentorshipThatIsNoLongerPendingIsNotConfirmed() throws Exception {
        MentorshipAppointment appointment = new MentorshipAppointment();
        appointment.setStatus(AppointmentStatusEnum.CANCELED_BY_CANDIDATE);
        when(mentorshipQuery.findByIdOrThrow("a1")).thenReturn(appointment);

        processor.apply(payment("DP-2", "PAID", "MENT_a1_abc", null), null);

        verify(mentorshipService, never()).confirmPaymentDLocalGo(anyString(), anyString());
    }

    @Test
    void rejectedMentorshipLeavesAppointmentPending() throws Exception {
        processor.apply(payment("DP-3", "REJECTED", "MENT_a1_abc", null), null);

        verifyNoInteractions(mentorshipService);
    }

    // ---- assinatura do candidato ----

    @Test
    void firstPaymentActivatesCandidateAndKeepsToken() throws Exception {
        UserCandidate user = candidate("u1");
        when(candidateQuery.findByIdOrThrow("u1")).thenReturn(user);

        processor.apply(payment("DP-10", "PAID", "CAND_u1_abc", "TOKEN-A"), null);

        assertEquals(PaymentProviderEnum.DLOCALGO, user.getPaymentProvider());
        assertEquals("TOKEN-A", user.getDlocalCheckoutToken());
        assertEquals("DP-10", user.getDlocalLastPaymentId());
        assertEquals(SubscriptionStatusEnum.ACTIVE, user.getSubscriptionStatus());
        verify(crudCandidate).updateUserCandidatePlan("u1", PlansEnum.STANDARD.getName());
    }

    @Test
    void firstPaymentWithoutTokenInQueryKeepsTheOneSavedAtCheckout() throws Exception {
        UserCandidate user = candidate("u1");
        user.setDlocalCheckoutToken("SAVED");
        when(candidateQuery.findByIdOrThrow("u1")).thenReturn(user);

        processor.apply(payment("DP-10", "PAID", "CAND_u1_abc", null), null);

        assertEquals("SAVED", user.getDlocalCheckoutToken());
        assertEquals(SubscriptionStatusEnum.ACTIVE, user.getSubscriptionStatus());
    }

    @Test
    void duplicateCandidateNotificationDoesNotExtendTwice() throws Exception {
        UserCandidate user = candidate("u1");
        user.setDlocalLastPaymentId("DP-10");
        when(candidateQuery.findByIdOrThrow("u1")).thenReturn(user);

        processor.apply(payment("DP-10", "PAID", "CAND_u1_abc", "TOKEN-A"), null);

        verify(crudCandidate, never()).updateUserCandidatePlan(anyString(), anyString());
    }

    @Test
    void renewalExtendsPlanWithoutChangingToken() throws Exception {
        UserCandidate user = candidate("u1");
        user.setPaymentProvider(PaymentProviderEnum.DLOCALGO);
        user.setDlocalCheckoutToken("TOKEN-A");
        user.setDlocalLastPaymentId("DP-10");
        user.setSubscriptionStatus(SubscriptionStatusEnum.ACTIVE);
        when(candidateQuery.findByIdOrThrow("u1")).thenReturn(user);

        processor.apply(payment("DP-11", "PAID", "RENC_u1_20261201", "OTHER"), null);

        assertEquals("TOKEN-A", user.getDlocalCheckoutToken());
        assertEquals("DP-11", user.getDlocalLastPaymentId());
        verify(crudCandidate).updateUserCandidatePlan("u1", PlansEnum.STANDARD.getName());
    }

    @Test
    void rejectedRenewalMarksPastDue() throws Exception {
        UserCandidate user = candidate("u1");
        user.setPaymentProvider(PaymentProviderEnum.DLOCALGO);
        user.setSubscriptionStatus(SubscriptionStatusEnum.ACTIVE);
        when(candidateQuery.findByIdOrThrow("u1")).thenReturn(user);

        processor.apply(payment("DP-12", "REJECTED", "RENC_u1_20261201", null), null);

        assertEquals(SubscriptionStatusEnum.PAST_DUE, user.getSubscriptionStatus());
        verify(crudCandidate, never()).updateUserCandidatePlan(anyString(), anyString());
    }

    @Test
    void rejectedFirstPaymentChangesNothing() throws Exception {
        UserCandidate user = candidate("u1");
        user.setSubscriptionStatus(SubscriptionStatusEnum.ACTIVE);
        user.setPaymentProvider(PaymentProviderEnum.DLOCALGO);
        when(candidateQuery.findByIdOrThrow("u1")).thenReturn(user);

        processor.apply(payment("DP-13", "EXPIRED", "CAND_u1_abc", null), null);

        assertEquals(SubscriptionStatusEnum.ACTIVE, user.getSubscriptionStatus());
    }

    // ---- assinatura da empresa ----

    @Test
    void firstPaymentActivatesEnterprise() throws Exception {
        Enterprise enterprise = new Enterprise();
        enterprise.setId("e1");
        UserEnterprise user = new UserEnterprise();
        user.setId("ue1");
        user.setEnterprise(enterprise);
        when(enterpriseQuery.findByIdOrThrow("ue1")).thenReturn(user);

        processor.apply(payment("DP-20", "PAID", "ENT_ue1_abc", "TOKEN-E"), null);

        assertEquals(PaymentProviderEnum.DLOCALGO, user.getPaymentProvider());
        assertEquals("TOKEN-E", user.getDlocalCheckoutToken());
        assertEquals(SubscriptionStatusEnum.ACTIVE, user.getSubscriptionStatus());
        verify(crudEnterprise).updateEnterprisePlan("e1", PlansEnum.STANDARD.getName());
    }

    // ---- casos de borda ----

    @Test
    void pendingPaymentIsIgnored() throws Exception {
        processor.apply(payment("DP-30", "PENDING", "CAND_u1_abc", null), null);

        verifyNoInteractions(candidateQuery, crudCandidate);
    }

    @Test
    void unknownOrderIdIsIgnored() throws Exception {
        processor.apply(payment("DP-31", "PAID", "83778", null), null);

        verifyNoInteractions(candidateQuery, enterpriseQuery, mentorshipQuery, mentorshipService);
    }

    @Test
    void missingRecordDoesNotMakeTheWebhookFail() {
        when(candidateQuery.findByIdOrThrow("ghost")).thenThrow(new NotFoundException("nope"));

        assertDoesNotThrow(() -> processor.apply(payment("DP-32", "PAID", "CAND_ghost_abc", "T"), null));
    }

    @Test
    void fallbackOrderIdIsUsedWhenApiOmitsIt() throws Exception {
        UserCandidate user = candidate("u1");
        user.setPaymentProvider(PaymentProviderEnum.DLOCALGO);
        user.setSubscriptionStatus(SubscriptionStatusEnum.ACTIVE);
        when(candidateQuery.findByIdOrThrow("u1")).thenReturn(user);

        processor.apply(payment("DP-33", "PAID", null, null), "RENC_u1_20261201");

        verify(crudCandidate).updateUserCandidatePlan("u1", PlansEnum.STANDARD.getName());
    }

    @Test
    void notificationQueriesThePaymentInTheApi() throws Exception {
        when(client.getPayment("DP-40")).thenReturn(payment("DP-40", "PENDING", "CAND_u1_abc", null));

        processor.processNotification("DP-40");

        verify(client).getPayment("DP-40");
    }

    @Test
    void markRenewalFailedOnlyAffectsActiveDLocalGoSubscribers() {
        UserCandidate stripeUser = candidate("s1");
        stripeUser.setSubscriptionStatus(SubscriptionStatusEnum.ACTIVE);
        when(candidateQuery.findByIdOrThrow("s1")).thenReturn(stripeUser);

        processor.markRenewalFailed(DLocalGoOrderIds.Type.CANDIDATE_RENEWAL, "s1");

        assertEquals(SubscriptionStatusEnum.ACTIVE, stripeUser.getSubscriptionStatus());
        verify(crudCandidate, never()).updateUserCandidatePlan(any(), any());
    }
}

