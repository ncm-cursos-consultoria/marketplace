package com.ncm.marketplace.usecases.services.payment.gateway;

import com.ncm.marketplace.domains.catalog.Module;
import com.ncm.marketplace.domains.enterprise.Enterprise;
import com.ncm.marketplace.domains.enums.AppointmentStatusEnum;
import com.ncm.marketplace.domains.enums.PaymentProviderEnum;
import com.ncm.marketplace.domains.enums.PlansEnum;
import com.ncm.marketplace.domains.enums.SubscriptionStatusEnum;
import com.ncm.marketplace.domains.mentorship.MentorshipAppointment;
import com.ncm.marketplace.domains.user.UserEnterprise;
import com.ncm.marketplace.domains.user.candidate.UserCandidate;
import com.ncm.marketplace.exceptions.IllegalStateException;
import com.ncm.marketplace.exceptions.NotFoundException;
import com.ncm.marketplace.gateways.dtos.requests.services.subscription.CreateSubscriptionRequest;
import com.ncm.marketplace.gateways.dtos.responses.services.subscription.SubscriptionResponse;
import com.ncm.marketplace.usecases.interfaces.enterprises.CrudEnterprise;
import com.ncm.marketplace.usecases.interfaces.mentorship.MentorshipAppointmentService;
import com.ncm.marketplace.usecases.services.payment.dlocalgo.DLocalGoClient;
import com.ncm.marketplace.usecases.services.payment.dlocalgo.DLocalGoOrderIds;
import com.ncm.marketplace.usecases.services.payment.dlocalgo.DLocalGoPaymentTypes;
import com.ncm.marketplace.usecases.services.payment.dlocalgo.dto.DLocalGoPayer;
import com.ncm.marketplace.usecases.services.payment.dlocalgo.dto.DLocalGoPaymentRequest;
import com.ncm.marketplace.usecases.services.payment.dlocalgo.dto.DLocalGoPaymentResponse;
import com.ncm.marketplace.usecases.services.query.catalog.ModuleQueryService;
import com.ncm.marketplace.usecases.services.query.enterprises.EnterpriseQueryService;
import com.ncm.marketplace.usecases.services.query.mentorship.MentorshipAppointmentQueryService;
import com.ncm.marketplace.usecases.services.query.user.UserEnterpriseQueryService;
import com.ncm.marketplace.usecases.services.query.user.candidate.UserCandidateQueryService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.io.IOException;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.Map;

/**
 * Gateway dLocal Go, usado para pagamentos do Paraguai (cobrança recorrente pelo nosso agendador).
 *
 * - Cartão: o usuário é levado ao checkout hospedado (redirect_url); o cartão não passa por aqui.
 * - A confirmação do pagamento chega pelo webhook (DLocalGoPaymentProcessor), nunca por esta classe.
 * - Mentoria gratuita é confirmada direto, sem gateway.
 */
@Slf4j
@Component
public class DLocalGoGateway implements PaymentGateway {

    /** 16% de taxa + 30% administrativa sobre o valor por hora do mentor. */
    static final BigDecimal MENTORSHIP_FEE_MULTIPLIER = new BigDecimal("1.46");

    // O dLocal Go atende só o Paraguai (o Brasil usa o Asaas). Enviamos o valor em BRL e o checkout
    // hospedado converte para a moeda local do país.
    private static final String COUNTRY = "PY";
    private static final String CURRENCY = "BRL";

    private final DLocalGoClient client;
    private final UserCandidateQueryService userCandidateQueryService;
    private final UserEnterpriseQueryService userEnterpriseQueryService;
    private final EnterpriseQueryService enterpriseQueryService;
    private final CrudEnterprise crudEnterprise;
    private final MentorshipAppointmentService mentorshipAppointmentService;
    private final MentorshipAppointmentQueryService mentorshipAppointmentQueryService;
    private final ModuleQueryService moduleQueryService;

    private final String frontendUrl;
    private final String notificationBaseUrl;
    private final BigDecimal candidateAmount;
    private final BigDecimal enterpriseAmount;
    private final int enterpriseTrialDays;
    private final String mentorshipPaymentType;

    public DLocalGoGateway(
            DLocalGoClient client,
            UserCandidateQueryService userCandidateQueryService,
            UserEnterpriseQueryService userEnterpriseQueryService,
            EnterpriseQueryService enterpriseQueryService,
            CrudEnterprise crudEnterprise,
            MentorshipAppointmentService mentorshipAppointmentService,
            MentorshipAppointmentQueryService mentorshipAppointmentQueryService,
            ModuleQueryService moduleQueryService,
            @Value("${myapp.frontend-url:https://marketplace.ncmconsultoria.com.br}") String frontendUrl,
            @Value("${dlocalgo.notification-base-url:}") String notificationBaseUrl,
            @Value("${dlocalgo.candidate-amount:19.99}") BigDecimal candidateAmount,
            @Value("${dlocalgo.enterprise-amount:549.00}") BigDecimal enterpriseAmount,
            @Value("${dlocalgo.enterprise-trial-days:30}") int enterpriseTrialDays,
            @Value("${dlocalgo.mentorship-payment-type:CREDIT_CARD,DEBIT_CARD}") String mentorshipPaymentType
    ) {
        this.client = client;
        this.userCandidateQueryService = userCandidateQueryService;
        this.userEnterpriseQueryService = userEnterpriseQueryService;
        this.enterpriseQueryService = enterpriseQueryService;
        this.crudEnterprise = crudEnterprise;
        this.mentorshipAppointmentService = mentorshipAppointmentService;
        this.mentorshipAppointmentQueryService = mentorshipAppointmentQueryService;
        this.moduleQueryService = moduleQueryService;
        this.frontendUrl = stripTrailingSlash(frontendUrl);
        this.notificationBaseUrl = stripTrailingSlash(notificationBaseUrl);
        this.candidateAmount = candidateAmount;
        this.enterpriseAmount = enterpriseAmount;
        this.enterpriseTrialDays = enterpriseTrialDays;
        this.mentorshipPaymentType = mentorshipPaymentType;
    }

    @Override
    public PaymentProviderEnum provider() {
        return PaymentProviderEnum.DLOCALGO;
    }

    @Override
    @Transactional
    public SubscriptionResponse createUserCandidateSubscription(CreateSubscriptionRequest request) {
        UserCandidate candidate = userCandidateQueryService.findByIdOrThrow(request.getId());

        DLocalGoPaymentResponse payment = client.createPayment(subscriptionPayment(
                DLocalGoOrderIds.candidateSubscription(candidate.getId()),
                candidateAmount,
                "Plano Standard - NCM Marketplace (mensal)",
                candidate.getFullName(),
                candidate.getEmail()));

        // O token só é documentado na resposta da criação: guardamos já aqui para as renovações.
        // Não sobrescreve o token de uma assinatura ativa (um checkout abandonado não pode quebrar renovações).
        boolean hasActiveToken = candidate.getPaymentProvider() == PaymentProviderEnum.DLOCALGO
                && candidate.getSubscriptionStatus() == SubscriptionStatusEnum.ACTIVE
                && candidate.getDlocalCheckoutToken() != null;
        if (!hasActiveToken && payment.merchantCheckoutToken() != null) {
            candidate.setDlocalCheckoutToken(payment.merchantCheckoutToken());
        }

        return pendingCheckout(payment);
    }

    @Override
    @Transactional
    public SubscriptionResponse createEnterpriseSubscription(CreateSubscriptionRequest request) {
        UserEnterprise userEnterprise = userEnterpriseQueryService.findByIdOrThrow(request.getId());
        Enterprise enterprise = userEnterprise.getEnterprise();

        if (enterprise == null) {
            throw new IllegalStateException("Enterprise cannot be null on user enterprise");
        }

        if (isEligibleForTrial(userEnterprise, enterprise)) {
            return startTrial(userEnterprise, enterprise);
        }

        DLocalGoPaymentResponse payment = client.createPayment(subscriptionPayment(
                DLocalGoOrderIds.enterpriseSubscription(userEnterprise.getId()),
                enterpriseAmount,
                "Plano Standard Empresas - NCM Marketplace (mensal)",
                enterprise.getLegalName(),
                userEnterprise.getEmail()));

        boolean hasActiveToken = userEnterprise.getPaymentProvider() == PaymentProviderEnum.DLOCALGO
                && userEnterprise.getSubscriptionStatus() == SubscriptionStatusEnum.ACTIVE
                && userEnterprise.getDlocalCheckoutToken() != null;
        if (!hasActiveToken && payment.merchantCheckoutToken() != null) {
            userEnterprise.setDlocalCheckoutToken(payment.merchantCheckoutToken());
        }

        return pendingCheckout(payment);
    }

    /**
     * Cancela as renovações. O plano continua até o fim do período já pago; o agendador diário
     * (SubscriptionScheduledService) rebaixa para Básico quando vence, pois o status passa a CANCELED.
     */
    @Override
    @Transactional
    public void cancelSubscription(String id) {
        if (enterpriseQueryService.existsById(id)) {
            UserEnterprise userEnterprise = enterpriseQueryService.findByIdOrThrow(id).getUserEnterprise();
            if (userEnterprise == null) {
                throw new NotFoundException("User not found with id " + id);
            }
            userEnterprise.setSubscriptionStatus(SubscriptionStatusEnum.CANCELED);
        } else if (userCandidateQueryService.existsById(id)) {
            userCandidateQueryService.findByIdOrThrow(id).setSubscriptionStatus(SubscriptionStatusEnum.CANCELED);
        } else {
            throw new NotFoundException("User not found with id " + id);
        }
        log.info("Assinatura dLocal Go cancelada (sem novas renovações) para o id {}", id);
    }

    @Override
    @Transactional
    public Map<String, String> createMentorshipPayment(String appointmentId) {
        MentorshipAppointment appointment = mentorshipAppointmentQueryService.findByIdOrThrow(appointmentId);

        // O candidato paga logo após solicitar, antes de o mentor confirmar: só vale com status PENDING.
        if (appointment.getStatus() != AppointmentStatusEnum.PENDING) {
            throw new IllegalStateException(
                    "Este agendamento não está mais aguardando pagamento (status atual: " + appointment.getStatus() + ").");
        }

        Module module = moduleQueryService.findByIdOrThrow(appointment.getModule().getId());
        Double valuePerHour = module.getMentorshipValuePerHour();

        if (valuePerHour == null || valuePerHour <= 0) {
            try {
                mentorshipAppointmentService.confirmPayment(appointmentId, null);
            } catch (IOException e) {
                throw new java.lang.IllegalStateException(e);
            }
            log.info("Mentoria gratuita confirmada diretamente (sem gateway) para o agendamento id {}", appointmentId);
            return Map.of("checkoutUrl", "", "free", "true");
        }

        UserCandidate candidate = appointment.getCandidate();

        DLocalGoPaymentResponse payment = client.createPayment(DLocalGoPaymentRequest.builder()
                .country(COUNTRY)
                .currency(CURRENCY)
                .amount(mentorshipAmount(valuePerHour))
                .orderId(DLocalGoOrderIds.mentorship(appointmentId))
                .payer(DLocalGoPayer.builder().name(candidate.getFullName()).email(candidate.getEmail()).build())
                .description(truncate("Mentoria: " + module.getTitle(), 100))
                .successUrl(frontendUrl + "/br/payment/success")
                .backUrl(frontendUrl + "/br/payment/failed")
                .notificationUrl(notificationUrl())
                .paymentType(mentorshipPaymentType)
                .build());

        return Map.of("checkoutUrl", payment.redirectUrl());
    }

    // ---------------------------------------------------------------------------------------------

    private boolean isEligibleForTrial(UserEnterprise userEnterprise, Enterprise enterprise) {
        return enterpriseTrialDays > 0
                && userEnterprise.getDlocalTrialStartedAt() == null
                && userEnterprise.getStripeCustomerId() == null
                && userEnterprise.getStripeSubscriptionId() == null
                && !PlansEnum.STANDARD.getName().equals(enterprise.getPlan());
    }

    /**
     * Teste grátis controlado por nós, sem cartão: STANDARD por N dias. O status fica PENDING para
     * que o agendador diário rebaixe a empresa ao fim do período (ACTIVE seria prorrogado sem cobrança).
     * Depois do teste, "Assinar" leva ao checkout.
     */
    private SubscriptionResponse startTrial(UserEnterprise userEnterprise, Enterprise enterprise) {
        userEnterprise.setPaymentProvider(PaymentProviderEnum.DLOCALGO);
        userEnterprise.setDlocalTrialStartedAt(LocalDate.now());
        userEnterprise.setSubscriptionStatus(SubscriptionStatusEnum.PENDING);

        crudEnterprise.updateEnterprisePlan(enterprise.getId(), PlansEnum.STANDARD.getName());
        // updateEnterprisePlan fixa +1 mês; o teste vale exatamente enterpriseTrialDays dias
        enterprise.getPlanEnterprise().setEndDate(LocalDate.now().plusDays(enterpriseTrialDays));

        log.info("Teste grátis de {} dias iniciado para a empresa {}", enterpriseTrialDays, enterprise.getId());

        return SubscriptionResponse.builder()
                .subscriptionId(userEnterprise.getId())
                .status("trialing")
                .build();
    }

    private DLocalGoPaymentRequest subscriptionPayment(String orderId, BigDecimal amount, String description,
                                                       String payerName, String payerEmail) {
        return DLocalGoPaymentRequest.builder()
                .country(COUNTRY)
                .currency(CURRENCY)
                .amount(amount)
                .orderId(orderId)
                .payer(DLocalGoPayer.builder().name(payerName).email(payerEmail).build())
                .description(truncate(description, 100))
                .successUrl(frontendUrl + "/br/payment/success")
                .backUrl(frontendUrl + "/br/payment/failed")
                .notificationUrl(notificationUrl())
                // Recorrência por token só aceita cartão de crédito/débito
                .paymentType(DLocalGoPaymentTypes.CARD)
                .allowRecurring(true)
                .build();
    }

    private SubscriptionResponse pendingCheckout(DLocalGoPaymentResponse payment) {
        return SubscriptionResponse.builder()
                .subscriptionId(payment.id())
                .status("pending")
                .checkoutUrl(payment.redirectUrl())
                .build();
    }

    /** Valor por hora do mentor + taxas, em reais com 2 casas (o dLocal Go não usa centavos). */
    static BigDecimal mentorshipAmount(double valuePerHour) {
        return BigDecimal.valueOf(valuePerHour)
                .multiply(MENTORSHIP_FEE_MULTIPLIER)
                .setScale(2, RoundingMode.HALF_UP);
    }

    private String notificationUrl() {
        if (notificationBaseUrl.isBlank()) {
            log.warn("dlocalgo.notification-base-url não configurado: o dLocal Go não vai avisar os pagamentos.");
            return null;
        }
        return notificationBaseUrl + "/dlocalgo/webhook";
    }

    private static String truncate(String value, int max) {
        return value != null && value.length() > max ? value.substring(0, max) : value;
    }

    private static String stripTrailingSlash(String url) {
        if (url == null) {
            return "";
        }
        return url.endsWith("/") ? url.substring(0, url.length() - 1) : url;
    }
}
