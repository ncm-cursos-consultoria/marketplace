package com.ncm.marketplace.usecases.services.payment.dlocalgo;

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
import com.ncm.marketplace.usecases.services.payment.dlocalgo.DLocalGoOrderIds.Parsed;
import com.ncm.marketplace.usecases.services.payment.dlocalgo.dto.DLocalGoPaymentResponse;
import com.ncm.marketplace.usecases.services.query.mentorship.MentorshipAppointmentQueryService;
import com.ncm.marketplace.usecases.services.query.user.UserEnterpriseQueryService;
import com.ncm.marketplace.usecases.services.query.user.candidate.UserCandidateQueryService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.io.IOException;
import java.util.Optional;

/**
 * Aplica no sistema o resultado de um pagamento do dLocal Go (ativar plano, confirmar mentoria,
 * marcar renovação recusada). Usado pelo webhook e pelas renovações.
 *
 * O status e o order_id vêm sempre da API do dLocal Go (GET /v1/payments/:id), nunca do corpo da
 * notificação. Tudo é idempotente: a mesma notificação pode chegar mais de uma vez.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class DLocalGoPaymentProcessor {

    private final DLocalGoClient client;
    private final UserCandidateQueryService userCandidateQueryService;
    private final UserEnterpriseQueryService userEnterpriseQueryService;
    private final CrudUserCandidate crudUserCandidate;
    private final CrudEnterprise crudEnterprise;
    private final MentorshipAppointmentService mentorshipAppointmentService;
    private final MentorshipAppointmentQueryService mentorshipAppointmentQueryService;

    /** Chamado pelo webhook: consulta o pagamento na API e aplica o resultado. */
    @Transactional
    public void processNotification(String paymentId) throws IOException {
        apply(client.getPayment(paymentId), null);
    }

    /**
     * @param orderIdFallback usado só se a resposta da API vier sem order_id (ex.: renovação, em que
     *                        nós mesmos geramos o order_id)
     */
    @Transactional
    public void apply(DLocalGoPaymentResponse payment, String orderIdFallback) throws IOException {
        String orderId = payment.orderId() != null ? payment.orderId() : orderIdFallback;

        Optional<Parsed> parsed = DLocalGoOrderIds.parse(orderId);
        if (parsed.isEmpty()) {
            log.warn("Pagamento dLocal Go {} com order_id desconhecido ({}): ignorado.", payment.id(), orderId);
            return;
        }

        if (!payment.isPaid() && !payment.isFailed()) {
            log.info("Pagamento dLocal Go {} ({}) ainda em status {}: aguardando.", payment.id(), orderId, payment.status());
            return;
        }

        Parsed order = parsed.get();
        try {
            switch (order.type()) {
                case MENTORSHIP -> applyMentorship(payment, order.referenceId());
                case CANDIDATE_SUBSCRIPTION, CANDIDATE_RENEWAL -> applyCandidate(payment, order);
                case ENTERPRISE_SUBSCRIPTION, ENTERPRISE_RENEWAL -> applyEnterprise(payment, order);
            }
        } catch (NotFoundException e) {
            // Erro definitivo: repetir a notificação não resolve. Fica no log e responde 200.
            log.error("Pagamento dLocal Go {} ({}) aponta para registro inexistente: {}", payment.id(), orderId, e.getMessage());
        }
    }

    /** Renovação recusada na chamada à API (erro HTTP): marca atraso para o agendador rebaixar o plano. */
    @Transactional
    public void markRenewalFailed(DLocalGoOrderIds.Type type, String userId) {
        if (type.isCandidate()) {
            markPastDue(userCandidateQueryService.findByIdOrThrow(userId));
        } else if (type.isEnterprise()) {
            markPastDue(userEnterpriseQueryService.findByIdOrThrow(userId));
        }
    }

    // ---------------------------------------------------------------------------------------------

    private void applyMentorship(DLocalGoPaymentResponse payment, String appointmentId) throws IOException {
        if (!payment.isPaid()) {
            log.info("Pagamento da mentoria {} não concluído (status {}); o agendamento segue aguardando pagamento.",
                    appointmentId, payment.status());
            return;
        }

        MentorshipAppointment appointment = mentorshipAppointmentQueryService.findByIdOrThrow(appointmentId);

        if (payment.id().equals(appointment.getDlocalPaymentId())) {
            log.info("Pagamento {} da mentoria {} já processado.", payment.id(), appointmentId);
            return;
        }
        if (appointment.getStatus() != AppointmentStatusEnum.PENDING) {
            log.error("REVISAR: pagamento {} (PAGO) recebido para a mentoria {} que está em {}. Reembolso manual pode ser necessário.",
                    payment.id(), appointmentId, appointment.getStatus());
            return;
        }

        log.info("Pagamento dLocal Go confirmado para a mentoria {}", appointmentId);
        mentorshipAppointmentService.confirmPaymentDLocalGo(appointmentId, payment.id());
    }

    private void applyCandidate(DLocalGoPaymentResponse payment, Parsed order) {
        UserCandidate candidate = userCandidateQueryService.findByIdOrThrow(order.referenceId());

        if (payment.isFailed()) {
            if (order.type().isRenewal()) {
                markPastDue(candidate);
            }
            return;
        }
        if (payment.id().equals(candidate.getDlocalLastPaymentId())) {
            log.info("Pagamento {} do candidato {} já processado.", payment.id(), candidate.getId());
            return;
        }

        warnIfLeavingStripe(candidate.getPaymentProvider(), candidate.getStripeSubscriptionId(), candidate.getId());
        candidate.setPaymentProvider(PaymentProviderEnum.DLOCALGO);
        candidate.setDlocalLastPaymentId(payment.id());
        if (!order.type().isRenewal()) {
            candidate.setDlocalCheckoutToken(resolveToken(payment, candidate.getDlocalCheckoutToken(), candidate.getId()));
        }
        candidate.setSubscriptionStatus(SubscriptionStatusEnum.ACTIVE);
        // Reaproveita o fluxo existente: grava STANDARD e estende o vencimento em 1 mês
        crudUserCandidate.updateUserCandidatePlan(candidate.getId(), PlansEnum.STANDARD.getName());
        log.info("Plano STANDARD ativo/renovado para o candidato {} (pagamento {})", candidate.getId(), payment.id());
    }

    private void applyEnterprise(DLocalGoPaymentResponse payment, Parsed order) {
        UserEnterprise userEnterprise = userEnterpriseQueryService.findByIdOrThrow(order.referenceId());

        if (payment.isFailed()) {
            if (order.type().isRenewal()) {
                markPastDue(userEnterprise);
            }
            return;
        }
        if (payment.id().equals(userEnterprise.getDlocalLastPaymentId())) {
            log.info("Pagamento {} da empresa {} já processado.", payment.id(), userEnterprise.getId());
            return;
        }
        if (userEnterprise.getEnterprise() == null) {
            throw new NotFoundException("Enterprise not found on user enterprise " + userEnterprise.getId());
        }

        warnIfLeavingStripe(userEnterprise.getPaymentProvider(), userEnterprise.getStripeSubscriptionId(), userEnterprise.getId());
        userEnterprise.setPaymentProvider(PaymentProviderEnum.DLOCALGO);
        userEnterprise.setDlocalLastPaymentId(payment.id());
        if (!order.type().isRenewal()) {
            userEnterprise.setDlocalCheckoutToken(resolveToken(payment, userEnterprise.getDlocalCheckoutToken(), userEnterprise.getId()));
        }
        userEnterprise.setSubscriptionStatus(SubscriptionStatusEnum.ACTIVE);
        crudEnterprise.updateEnterprisePlan(userEnterprise.getEnterprise().getId(), PlansEnum.STANDARD.getName());
        log.info("Plano STANDARD ativo/renovado para a empresa {} (pagamento {})", userEnterprise.getEnterprise().getId(), payment.id());
    }

    private void markPastDue(UserCandidate candidate) {
        if (candidate.getPaymentProvider() == PaymentProviderEnum.DLOCALGO
                && candidate.getSubscriptionStatus() == SubscriptionStatusEnum.ACTIVE) {
            candidate.setSubscriptionStatus(SubscriptionStatusEnum.PAST_DUE);
            log.warn("Renovação recusada: candidato {} marcado como PAST_DUE.", candidate.getId());
        }
    }

    private void markPastDue(UserEnterprise userEnterprise) {
        if (userEnterprise.getPaymentProvider() == PaymentProviderEnum.DLOCALGO
                && userEnterprise.getSubscriptionStatus() == SubscriptionStatusEnum.ACTIVE) {
            userEnterprise.setSubscriptionStatus(SubscriptionStatusEnum.PAST_DUE);
            log.warn("Renovação recusada: empresa {} marcada como PAST_DUE.", userEnterprise.getId());
        }
    }

    /** Prefere o token da consulta; senão mantém o gravado na criação do checkout. */
    private String resolveToken(DLocalGoPaymentResponse payment, String storedToken, String userId) {
        if (payment.merchantCheckoutToken() != null && !payment.merchantCheckoutToken().isBlank()) {
            return payment.merchantCheckoutToken();
        }
        if (storedToken == null || storedToken.isBlank()) {
            log.error("Pagamento {} do usuário {} sem merchant_checkout_token: as renovações automáticas NÃO vão funcionar para ele.",
                    payment.id(), userId);
        }
        return storedToken;
    }

    private void warnIfLeavingStripe(PaymentProviderEnum current, String stripeSubscriptionId, String userId) {
        if (PaymentProviderEnum.orDefault(current) == PaymentProviderEnum.STRIPE && stripeSubscriptionId != null) {
            log.warn("Usuário {} pagou pelo dLocal Go mas ainda tem a assinatura {} no Stripe: cancele-a para não cobrar duas vezes.",
                    userId, stripeSubscriptionId);
        }
    }
}

