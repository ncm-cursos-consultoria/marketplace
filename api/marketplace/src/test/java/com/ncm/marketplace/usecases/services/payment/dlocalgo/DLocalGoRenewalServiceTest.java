package com.ncm.marketplace.usecases.services.payment.dlocalgo;

import com.ncm.marketplace.domains.enterprise.Enterprise;
import com.ncm.marketplace.domains.enums.PaymentProviderEnum;
import com.ncm.marketplace.domains.enums.SubscriptionStatusEnum;
import com.ncm.marketplace.domains.relationships.plan.enterprise.PlanEnterprise;
import com.ncm.marketplace.domains.relationships.plan.user.candidate.PlanUserCandidate;
import com.ncm.marketplace.domains.user.UserEnterprise;
import com.ncm.marketplace.domains.user.candidate.UserCandidate;
import com.ncm.marketplace.gateways.repositories.domains.user.candidate.UserCandidateRepository;
import com.ncm.marketplace.gateways.repositories.domains.user.enterprise.UserEnterpriseRepository;
import com.ncm.marketplace.usecases.services.payment.dlocalgo.DLocalGoRenewalService.DueRenewal;
import com.ncm.marketplace.usecases.services.payment.dlocalgo.dto.DLocalGoPaymentResponse;
import com.ncm.marketplace.usecases.services.payment.dlocalgo.dto.DLocalGoRecurringPaymentRequest;
import com.ncm.marketplace.usecases.services.query.relationship.plan.enterprise.PlanEnterpriseQueryService;
import com.ncm.marketplace.usecases.services.query.relationship.plan.user.candidate.PlanUserCandidateQueryService;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.transaction.PlatformTransactionManager;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

class DLocalGoRenewalServiceTest {

    private static final LocalDate TODAY = LocalDate.of(2026, 12, 1);

    private final DLocalGoClient client = mock(DLocalGoClient.class);
    private final DLocalGoPaymentProcessor processor = mock(DLocalGoPaymentProcessor.class);
    private final PlanUserCandidateQueryService planCandidates = mock(PlanUserCandidateQueryService.class);
    private final PlanEnterpriseQueryService planEnterprises = mock(PlanEnterpriseQueryService.class);
    private final UserCandidateRepository candidateRepository = mock(UserCandidateRepository.class);
    private final UserEnterpriseRepository enterpriseRepository = mock(UserEnterpriseRepository.class);

    private final DLocalGoRenewalService service = new DLocalGoRenewalService(client, processor, planCandidates,
            planEnterprises, candidateRepository, enterpriseRepository, mock(PlatformTransactionManager.class),
            new BigDecimal("19.99"), new BigDecimal("549.00"));

    private static UserCandidate activeCandidate() {
        UserCandidate user = new UserCandidate();
        user.setId("u1");
        user.setPaymentProvider(PaymentProviderEnum.DLOCALGO);
        user.setSubscriptionStatus(SubscriptionStatusEnum.ACTIVE);
        user.setDlocalCheckoutToken("TOKEN-1");
        return user;
    }

    private static PlanUserCandidate planOf(UserCandidate user) {
        PlanUserCandidate plan = new PlanUserCandidate();
        plan.setUserCandidate(user);
        return plan;
    }

    private static DLocalGoPaymentResponse paid() {
        return new DLocalGoPaymentResponse("DP-9", null, "BRL", "BR", null, "PAID", null, null,
                null, null, null, null, null, null);
    }

    // ---- quem é cobrado ----

    @Test
    void onlyActiveDLocalGoSubscribersWithTokenAreCharged() {
        UserCandidate ok = activeCandidate();

        UserCandidate trialOrCanceled = activeCandidate();
        trialOrCanceled.setId("u2");
        trialOrCanceled.setSubscriptionStatus(SubscriptionStatusEnum.PENDING);

        UserCandidate stripeUser = activeCandidate();
        stripeUser.setId("u3");
        stripeUser.setPaymentProvider(null);

        UserCandidate noToken = activeCandidate();
        noToken.setId("u4");
        noToken.setDlocalCheckoutToken(null);

        when(planCandidates.findAllDueUntilToday()).thenReturn(Set.of(planOf(ok), planOf(trialOrCanceled), planOf(stripeUser), planOf(noToken)));

        UserEnterprise enterpriseUser = new UserEnterprise();
        enterpriseUser.setId("ue1");
        enterpriseUser.setPaymentProvider(PaymentProviderEnum.DLOCALGO);
        enterpriseUser.setSubscriptionStatus(SubscriptionStatusEnum.ACTIVE);
        enterpriseUser.setDlocalCheckoutToken("TOKEN-E");
        Enterprise enterprise = new Enterprise();
        enterprise.setUserEnterprise(enterpriseUser);
        PlanEnterprise planEnterprise = new PlanEnterprise();
        planEnterprise.setEnterprise(enterprise);
        when(planEnterprises.findAllDueUntilToday()).thenReturn(Set.of(planEnterprise));

        List<DueRenewal> due = service.findDue();

        assertEquals(2, due.size());
        assertTrue(due.contains(new DueRenewal(DLocalGoOrderIds.Type.CANDIDATE_RENEWAL, "u1", "TOKEN-1", new BigDecimal("19.99"))));
        assertTrue(due.contains(new DueRenewal(DLocalGoOrderIds.Type.ENTERPRISE_RENEWAL, "ue1", "TOKEN-E", new BigDecimal("549.00"))));
    }

    @Test
    void nothingRunsWithoutCredentials() {
        when(client.isConfigured()).thenReturn(false);

        service.renewDueSubscriptions();

        verifyNoInteractions(planCandidates, planEnterprises, processor);
    }

    // ---- cobrança ----

    @Test
    void renewalChargesTheStoredTokenAndAppliesTheResult() throws Exception {
        UserCandidate user = activeCandidate();
        when(candidateRepository.findByIdForUpdate("u1")).thenReturn(Optional.of(user));
        when(client.createRecurringPayment(eq("TOKEN-1"), any())).thenReturn(paid());

        service.renew(new DueRenewal(DLocalGoOrderIds.Type.CANDIDATE_RENEWAL, "u1", "TOKEN-1", new BigDecimal("19.99")), TODAY);

        ArgumentCaptor<DLocalGoRecurringPaymentRequest> captor = ArgumentCaptor.forClass(DLocalGoRecurringPaymentRequest.class);
        verify(client).createRecurringPayment(eq("TOKEN-1"), captor.capture());
        assertEquals(new BigDecimal("19.99"), captor.getValue().amount());
        assertEquals("RENC_u1_20261201", captor.getValue().orderId());
        assertEquals(TODAY, user.getDlocalLastRenewalAttempt());
        verify(processor).apply(any(), eq("RENC_u1_20261201"));
    }

    @Test
    void secondAttemptOnTheSameDayDoesNotChargeAgain() throws Exception {
        UserCandidate user = activeCandidate();
        user.setDlocalLastRenewalAttempt(TODAY);
        when(candidateRepository.findByIdForUpdate("u1")).thenReturn(Optional.of(user));

        service.renew(new DueRenewal(DLocalGoOrderIds.Type.CANDIDATE_RENEWAL, "u1", "TOKEN-1", new BigDecimal("19.99")), TODAY);

        verify(client, never()).createRecurringPayment(anyString(), any());
        verify(processor, never()).apply(any(), any());
    }

    @Test
    void subscriptionCanceledAfterTheSearchIsNotCharged() throws Exception {
        UserCandidate user = activeCandidate();
        user.setSubscriptionStatus(SubscriptionStatusEnum.CANCELED);
        when(candidateRepository.findByIdForUpdate("u1")).thenReturn(Optional.of(user));

        service.renew(new DueRenewal(DLocalGoOrderIds.Type.CANDIDATE_RENEWAL, "u1", "TOKEN-1", new BigDecimal("19.99")), TODAY);

        verify(client, never()).createRecurringPayment(anyString(), any());
    }

    @Test
    void declinedChargeMarksTheRenewalAsFailed() throws Exception {
        when(candidateRepository.findByIdForUpdate("u1")).thenReturn(Optional.of(activeCandidate()));
        when(client.createRecurringPayment(anyString(), any()))
                .thenThrow(new DLocalGoApiException(400, 5000, "Card declined", null));

        service.renew(new DueRenewal(DLocalGoOrderIds.Type.CANDIDATE_RENEWAL, "u1", "TOKEN-1", new BigDecimal("19.99")), TODAY);

        verify(processor).markRenewalFailed(DLocalGoOrderIds.Type.CANDIDATE_RENEWAL, "u1");
        verify(processor, never()).apply(any(), any());
    }

    @Test
    void temporaryGatewayErrorDoesNotPunishTheSubscriber() throws Exception {
        when(candidateRepository.findByIdForUpdate("u1")).thenReturn(Optional.of(activeCandidate()));
        when(client.createRecurringPayment(anyString(), any()))
                .thenThrow(new DLocalGoApiException(503, null, "down", null));

        service.renew(new DueRenewal(DLocalGoOrderIds.Type.CANDIDATE_RENEWAL, "u1", "TOKEN-1", new BigDecimal("19.99")), TODAY);

        verify(processor, never()).markRenewalFailed(any(), anyString());
    }

    @Test
    void oneFailureDoesNotStopTheOtherRenewals() {
        when(candidateRepository.findByIdForUpdate(anyString())).thenThrow(new RuntimeException("db down"));

        assertDoesNotThrow(() -> service.renew(
                new DueRenewal(DLocalGoOrderIds.Type.CANDIDATE_RENEWAL, "u1", "TOKEN-1", new BigDecimal("19.99")), TODAY));
    }
}
