package com.ncm.marketplace.usecases.services.payment.asaas;

import com.fasterxml.jackson.databind.JsonNode;
import com.ncm.marketplace.domains.enterprise.Enterprise;
import com.ncm.marketplace.domains.enums.AppointmentStatusEnum;
import com.ncm.marketplace.domains.enums.PaymentProviderEnum;
import com.ncm.marketplace.domains.enums.PlansEnum;
import com.ncm.marketplace.domains.enums.SubscriptionStatusEnum;
import com.ncm.marketplace.domains.mentorship.MentorshipAppointment;
import com.ncm.marketplace.domains.user.UserEnterprise;
import com.ncm.marketplace.domains.user.candidate.UserCandidate;
import com.ncm.marketplace.gateways.repositories.domains.mentorship.MentorshipAppointmentRepository;
import com.ncm.marketplace.gateways.repositories.domains.user.candidate.UserCandidateRepository;
import com.ncm.marketplace.gateways.repositories.domains.user.enterprise.UserEnterpriseRepository;
import com.ncm.marketplace.usecases.interfaces.enterprises.CrudEnterprise;
import com.ncm.marketplace.usecases.interfaces.mentorship.MentorshipAppointmentService;
import com.ncm.marketplace.usecases.interfaces.user.candidate.CrudUserCandidate;
import com.ncm.marketplace.usecases.services.payment.asaas.dto.AsaasPaymentResponse;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.io.IOException;
import java.time.LocalDate;
import java.util.Optional;

/**
 * Aplica no sistema os eventos de cobrança do Asaas (ativar plano, confirmar mentoria, marcar
 * atraso). Chamado pelo webhook.
 *
 * Quem pagou é descoberto pela própria cobrança, sem depender de CPF/CNPJ:
 *  1. "subscription" da cobrança  -> assinatura já ligada a um usuário (renovações mensais);
 *  2. "checkoutSession" da cobrança -> checkout que criamos (primeira cobrança, Pix, mentoria).
 *
 * Antes de liberar qualquer coisa, o status é consultado na API (GET /v3/payments/{id}); o corpo do
 * webhook não é usado para decidir. Tudo é idempotente.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class AsaasPaymentProcessor {

    private final AsaasClient client;
    private final UserCandidateRepository userCandidateRepository;
    private final UserEnterpriseRepository userEnterpriseRepository;
    private final MentorshipAppointmentRepository mentorshipAppointmentRepository;
    private final CrudUserCandidate crudUserCandidate;
    private final CrudEnterprise crudEnterprise;
    private final MentorshipAppointmentService mentorshipAppointmentService;

    /** @param event corpo completo do webhook ("event", "payment" ou "checkout"). */
    @Transactional
    public void process(JsonNode event) throws IOException {
        String type = event.path("event").asText("");

        switch (type) {
            case "PAYMENT_CONFIRMED", "PAYMENT_RECEIVED" -> onPaid(event.path("payment").path("id").asText(null));
            case "PAYMENT_OVERDUE", "PAYMENT_CREDIT_CARD_CAPTURE_REFUSED" -> onFailed(event.path("payment"), type);
            case "PAYMENT_REFUNDED" -> log.info("Asaas: cobrança {} estornada.", event.path("payment").path("id").asText());
            case "PAYMENT_CHARGEBACK_REQUESTED" -> log.error(
                    "REVISAR: chargeback solicitado no Asaas para a cobrança {}. Tratar manualmente no painel.",
                    event.path("payment").path("id").asText());
            case "CHECKOUT_PAID", "CHECKOUT_CANCELED", "CHECKOUT_EXPIRED", "CHECKOUT_CREATED", "SUBSCRIPTION_CREATED" ->
                    log.info("Asaas: evento {} registrado (a liberação do plano vem pelos eventos de cobrança).", type);
            default -> log.debug("Asaas: evento {} ignorado.", type);
        }
    }

    // ---------------------------------------------------------------------------------------------

    private void onPaid(String paymentId) throws IOException {
        if (paymentId == null || paymentId.isBlank()) {
            log.error("Asaas: evento de pagamento sem id da cobrança.");
            return;
        }

        AsaasPaymentResponse payment = client.getPayment(paymentId);
        if (!payment.isPaid()) {
            log.info("Asaas: cobrança {} em status {}: aguardando.", payment.id(), payment.status());
            return;
        }

        if (applyToCandidate(payment) || applyToEnterprise(payment) || applyToMentorship(payment)) {
            return;
        }
        log.error("REVISAR: cobrança Asaas {} paga (checkout {}, assinatura {}) não pertence a nenhum usuário/mentoria conhecido.",
                payment.id(), payment.checkoutSession(), payment.subscription());
    }

    private boolean applyToCandidate(AsaasPaymentResponse payment) {
        Optional<UserCandidate> found = Optional.empty();
        if (notBlank(payment.subscription())) {
            found = userCandidateRepository.findByAsaasSubscriptionId(payment.subscription());
        }
        if (found.isEmpty() && notBlank(payment.checkoutSession())) {
            found = userCandidateRepository.findByAsaasCheckoutId(payment.checkoutSession());
        }
        if (found.isEmpty()) {
            return false;
        }

        UserCandidate candidate = found.get();
        if (payment.id().equals(candidate.getAsaasLastPaymentId())) {
            log.info("Cobrança Asaas {} do candidato {} já processada.", payment.id(), candidate.getId());
            return true;
        }

        candidate.setPaymentProvider(PaymentProviderEnum.ASAAS);
        candidate.setAsaasLastPaymentId(payment.id());
        if (notBlank(payment.subscription())) {
            candidate.setAsaasSubscriptionId(payment.subscription());
        }
        // Pix avulso não renova sozinho: PENDING faz o agendador rebaixar no vencimento (como o teste grátis).
        candidate.setSubscriptionStatus(statusFor(payment));
        crudUserCandidate.updateUserCandidatePlan(candidate.getId(), PlansEnum.STANDARD.getName());
        log.info("Plano STANDARD ativo/renovado para o candidato {} (cobrança Asaas {})", candidate.getId(), payment.id());
        return true;
    }

    private boolean applyToEnterprise(AsaasPaymentResponse payment) {
        Optional<UserEnterprise> found = Optional.empty();
        if (notBlank(payment.subscription())) {
            found = userEnterpriseRepository.findByAsaasSubscriptionId(payment.subscription());
        }
        if (found.isEmpty() && notBlank(payment.checkoutSession())) {
            found = userEnterpriseRepository.findByAsaasCheckoutId(payment.checkoutSession());
        }
        if (found.isEmpty()) {
            return false;
        }

        UserEnterprise user = found.get();
        Enterprise enterprise = user.getEnterprise();
        if (enterprise == null) {
            log.error("REVISAR: usuário-empresa {} sem empresa; cobrança Asaas {} não aplicada.", user.getId(), payment.id());
            return true;
        }
        if (payment.id().equals(user.getAsaasLastPaymentId())) {
            log.info("Cobrança Asaas {} da empresa {} já processada.", payment.id(), enterprise.getId());
            return true;
        }

        user.setPaymentProvider(PaymentProviderEnum.ASAAS);
        user.setAsaasLastPaymentId(payment.id());
        if (notBlank(payment.subscription())) {
            user.setAsaasSubscriptionId(payment.subscription());
        }
        user.setSubscriptionStatus(statusFor(payment));
        crudEnterprise.updateEnterprisePlan(enterprise.getId(), PlansEnum.STANDARD.getName());
        log.info("Plano STANDARD ativo/renovado para a empresa {} (cobrança Asaas {})", enterprise.getId(), payment.id());
        return true;
    }

    private boolean applyToMentorship(AsaasPaymentResponse payment) throws IOException {
        if (!notBlank(payment.checkoutSession())) {
            return false;
        }
        Optional<MentorshipAppointment> found = mentorshipAppointmentRepository.findByAsaasCheckoutId(payment.checkoutSession());
        if (found.isEmpty()) {
            return false;
        }

        MentorshipAppointment appointment = found.get();
        if (payment.id().equals(appointment.getAsaasPaymentId())) {
            log.info("Cobrança Asaas {} da mentoria {} já processada.", payment.id(), appointment.getId());
            return true;
        }
        if (appointment.getStatus() != AppointmentStatusEnum.PENDING) {
            log.error("REVISAR: cobrança Asaas {} (PAGA) recebida para a mentoria {} que está em {}. Reembolso manual pode ser necessário.",
                    payment.id(), appointment.getId(), appointment.getStatus());
            return true;
        }

        log.info("Pagamento Asaas confirmado para a mentoria {}", appointment.getId());
        mentorshipAppointmentService.confirmPaymentAsaas(appointment.getId(), payment.id());
        return true;
    }

    /**
     * Renovação recusada ou vencida: só afeta assinaturas já ligadas ao Asaas (pelo id da assinatura).
     * Além de marcar PAST_DUE, vence o plano hoje: o agendador já pode ter prorrogado o mês antes de
     * o cartão ser recusado.
     */
    private void onFailed(JsonNode paymentNode, String type) {
        String subscriptionId = paymentNode.path("subscription").asText(null);
        if (!notBlank(subscriptionId)) {
            log.info("Asaas: {} para cobrança avulsa {}: nada a fazer (o plano só é liberado quando há pagamento).",
                    type, paymentNode.path("id").asText());
            return;
        }

        userCandidateRepository.findByAsaasSubscriptionId(subscriptionId).ifPresent(candidate -> {
            if (candidate.getSubscriptionStatus() == SubscriptionStatusEnum.ACTIVE) {
                candidate.setSubscriptionStatus(SubscriptionStatusEnum.PAST_DUE);
                if (candidate.getPlanUserCandidate() != null) {
                    candidate.getPlanUserCandidate().setEndDate(LocalDate.now());
                }
                log.warn("Asaas {}: candidato {} marcado como PAST_DUE.", type, candidate.getId());
            }
        });

        userEnterpriseRepository.findByAsaasSubscriptionId(subscriptionId).ifPresent(user -> {
            if (user.getSubscriptionStatus() == SubscriptionStatusEnum.ACTIVE) {
                user.setSubscriptionStatus(SubscriptionStatusEnum.PAST_DUE);
                if (user.getEnterprise() != null && user.getEnterprise().getPlanEnterprise() != null) {
                    user.getEnterprise().getPlanEnterprise().setEndDate(LocalDate.now());
                }
                log.warn("Asaas {}: empresa do usuário {} marcada como PAST_DUE.", type, user.getId());
            }
        });
    }

    private static SubscriptionStatusEnum statusFor(AsaasPaymentResponse payment) {
        return payment.isPix() && !notBlank(payment.subscription())
                ? SubscriptionStatusEnum.PENDING : SubscriptionStatusEnum.ACTIVE;
    }

    private static boolean notBlank(String value) {
        return value != null && !value.isBlank();
    }
}
