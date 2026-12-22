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
import com.ncm.marketplace.usecases.services.payment.dlocalgo.dto.DLocalGoPaymentResponse;
import com.ncm.marketplace.usecases.services.payment.dlocalgo.dto.DLocalGoRecurringPaymentRequest;
import com.ncm.marketplace.usecases.services.query.relationship.plan.enterprise.PlanEnterpriseQueryService;
import com.ncm.marketplace.usecases.services.query.relationship.plan.user.candidate.PlanUserCandidateQueryService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

/**
 * Renovação mensal das assinaturas do dLocal Go (opção B): no dia do vencimento cobramos o cartão
 * guardado no checkout inicial (POST /v1/payments/recurring/{token}).
 *
 * Roda às 00:30, antes do SubscriptionScheduledService (01:00/01:30), que rebaixa planos vencidos.
 * Não depende de PAYMENT_PROVIDER: quem já assina pelo dLocal Go continua sendo renovado
 * independentemente da configuração.
 *
 * Cada assinante é tratado isoladamente (uma falha não afeta os outros) e a tentativa do dia é
 * reservada no banco ANTES de cobrar, para nunca cobrar duas vezes no mesmo dia (reinício, duas
 * instâncias, etc.).
 */
@Slf4j
@Service
public class DLocalGoRenewalService {

    record DueRenewal(DLocalGoOrderIds.Type type, String userId, String token, BigDecimal amount) {
    }

    private final DLocalGoClient client;
    private final DLocalGoPaymentProcessor processor;
    private final PlanUserCandidateQueryService planUserCandidateQueryService;
    private final PlanEnterpriseQueryService planEnterpriseQueryService;
    private final UserCandidateRepository userCandidateRepository;
    private final UserEnterpriseRepository userEnterpriseRepository;
    private final TransactionTemplate readOnlyTx;
    private final TransactionTemplate writeTx;
    private final BigDecimal candidateAmount;
    private final BigDecimal enterpriseAmount;

    public DLocalGoRenewalService(
            DLocalGoClient client,
            DLocalGoPaymentProcessor processor,
            PlanUserCandidateQueryService planUserCandidateQueryService,
            PlanEnterpriseQueryService planEnterpriseQueryService,
            UserCandidateRepository userCandidateRepository,
            UserEnterpriseRepository userEnterpriseRepository,
            PlatformTransactionManager transactionManager,
            @Value("${dlocalgo.candidate-amount:19.99}") BigDecimal candidateAmount,
            @Value("${dlocalgo.enterprise-amount:549.00}") BigDecimal enterpriseAmount
    ) {
        this.client = client;
        this.processor = processor;
        this.planUserCandidateQueryService = planUserCandidateQueryService;
        this.planEnterpriseQueryService = planEnterpriseQueryService;
        this.userCandidateRepository = userCandidateRepository;
        this.userEnterpriseRepository = userEnterpriseRepository;
        this.readOnlyTx = new TransactionTemplate(transactionManager);
        this.readOnlyTx.setReadOnly(true);
        this.writeTx = new TransactionTemplate(transactionManager);
        this.candidateAmount = candidateAmount;
        this.enterpriseAmount = enterpriseAmount;
    }

    @Scheduled(cron = "0 30 0 * * *")
    public void renewDueSubscriptions() {
        if (!client.isConfigured()) {
            log.debug("dLocal Go não configurado: renovações ignoradas.");
            return;
        }

        List<DueRenewal> due = readOnlyTx.execute(status -> findDue());
        if (due == null || due.isEmpty()) {
            return;
        }

        log.info("Renovações dLocal Go a cobrar hoje: {}", due.size());
        LocalDate today = LocalDate.now();
        due.forEach(renewal -> renew(renewal, today));
    }

    List<DueRenewal> findDue() {
        List<DueRenewal> due = new ArrayList<>();

        for (PlanUserCandidate plan : planUserCandidateQueryService.findAllDueUntilToday()) {
            UserCandidate candidate = plan.getUserCandidate();
            if (candidate != null && isRenewable(candidate.getPaymentProvider(), candidate.getSubscriptionStatus(), candidate.getDlocalCheckoutToken())) {
                due.add(new DueRenewal(DLocalGoOrderIds.Type.CANDIDATE_RENEWAL, candidate.getId(),
                        candidate.getDlocalCheckoutToken(), candidateAmount));
            }
        }

        for (PlanEnterprise plan : planEnterpriseQueryService.findAllDueUntilToday()) {
            Enterprise enterprise = plan.getEnterprise();
            UserEnterprise user = enterprise != null ? enterprise.getUserEnterprise() : null;
            if (user != null && isRenewable(user.getPaymentProvider(), user.getSubscriptionStatus(), user.getDlocalCheckoutToken())) {
                due.add(new DueRenewal(DLocalGoOrderIds.Type.ENTERPRISE_RENEWAL, user.getId(),
                        user.getDlocalCheckoutToken(), enterpriseAmount));
            }
        }
        return due;
    }

    /** Só assinaturas dLocal Go ativas e com cartão guardado. Teste grátis (PENDING) e cancelados ficam de fora. */
    private boolean isRenewable(PaymentProviderEnum provider, SubscriptionStatusEnum status, String token) {
        return provider == PaymentProviderEnum.DLOCALGO
                && status == SubscriptionStatusEnum.ACTIVE
                && token != null && !token.isBlank();
    }

    /**
     * Reserva a renovação do dia numa transação própria (confirmada antes de cobrar). Com a trava de
     * escrita, duas execuções ao mesmo tempo não cobram o mesmo assinante duas vezes. Também confere
     * de novo o status (ex.: cancelado entre a busca e a reserva).
     */
    private boolean claim(DueRenewal renewal, LocalDate today) {
        Boolean claimed = writeTx.execute(status -> {
            if (renewal.type().isCandidate()) {
                UserCandidate user = userCandidateRepository.findByIdForUpdate(renewal.userId()).orElse(null);
                if (user == null || !isRenewable(user.getPaymentProvider(), user.getSubscriptionStatus(), user.getDlocalCheckoutToken())
                        || alreadyTried(user.getDlocalLastRenewalAttempt(), today)) {
                    return false;
                }
                user.setDlocalLastRenewalAttempt(today);
                return true;
            }
            UserEnterprise user = userEnterpriseRepository.findByIdForUpdate(renewal.userId()).orElse(null);
            if (user == null || !isRenewable(user.getPaymentProvider(), user.getSubscriptionStatus(), user.getDlocalCheckoutToken())
                    || alreadyTried(user.getDlocalLastRenewalAttempt(), today)) {
                return false;
            }
            user.setDlocalLastRenewalAttempt(today);
            return true;
        });
        return Boolean.TRUE.equals(claimed);
    }

    private boolean alreadyTried(LocalDate lastAttempt, LocalDate today) {
        return lastAttempt != null && !lastAttempt.isBefore(today);
    }

    void renew(DueRenewal renewal, LocalDate today) {
        try {
            if (!claim(renewal, today)) {
                log.info("Renovação de {} já tentada hoje: ignorada.", renewal.userId());
                return;
            }

            String orderId = renewal.type().isCandidate()
                    ? DLocalGoOrderIds.candidateRenewal(renewal.userId(), today)
                    : DLocalGoOrderIds.enterpriseRenewal(renewal.userId(), today);

            DLocalGoPaymentResponse payment;
            try {
                payment = client.createRecurringPayment(renewal.token(), DLocalGoRecurringPaymentRequest.builder()
                        .amount(renewal.amount())
                        .description("Renovação do Plano Standard - NCM Marketplace")
                        .orderId(orderId)
                        .build());
            } catch (DLocalGoApiException e) {
                if (e.isRetryable()) {
                    // API fora do ar: não pune o assinante; a tentativa é refeita no próximo dia
                    log.error("Renovação de {} adiada: erro temporário no dLocal Go ({}).", renewal.userId(), e.getMessage());
                } else {
                    log.warn("Renovação de {} recusada pelo dLocal Go: {}", renewal.userId(), e.getMessage());
                    processor.markRenewalFailed(renewal.type(), renewal.userId());
                }
                return;
            }

            processor.apply(payment, orderId);
        } catch (Exception e) {
            log.error("Falha inesperada ao renovar a assinatura de {}", renewal.userId(), e);
        }
    }
}

