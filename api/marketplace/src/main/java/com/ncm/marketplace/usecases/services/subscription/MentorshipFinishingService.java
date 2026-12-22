package com.ncm.marketplace.usecases.services.subscription;

import com.ncm.marketplace.domains.enums.PaymentProviderEnum;
import com.ncm.marketplace.domains.mentorship.MentorshipAppointment;
import com.ncm.marketplace.usecases.services.payment.asaas.AsaasApiException;
import com.ncm.marketplace.usecases.services.payment.asaas.AsaasClient;
import com.ncm.marketplace.usecases.services.payment.asaas.dto.AsaasPaymentResponse;
import com.ncm.marketplace.usecases.services.payment.dlocalgo.DLocalGoApiException;
import com.ncm.marketplace.usecases.services.payment.dlocalgo.DLocalGoClient;
import com.ncm.marketplace.usecases.services.payment.dlocalgo.dto.DLocalGoRefundRequest;
import com.ncm.marketplace.usecases.services.payment.dlocalgo.dto.DLocalGoRefundResponse;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
@Slf4j
public class MentorshipFinishingService {

    private final DLocalGoClient dLocalGoClient;
    private final AsaasClient asaasClient;

    /**
     * Reembolsa a mentoria no gateway que recebeu o pagamento. Mentoria gratuita não tem pagamento e
     * não faz nada. Agendamentos antigos pagos no Stripe (sem provedor gravado) não são mais
     * reembolsados automaticamente: ficam no log para reembolso manual pelo painel do Stripe.
     */
    public void refund(MentorshipAppointment appointment) {
        PaymentProviderEnum provider = PaymentProviderEnum.orDefault(appointment.getPaymentProvider());
        if (provider == PaymentProviderEnum.DLOCALGO) {
            refundDLocalGo(appointment);
            return;
        }
        if (provider == PaymentProviderEnum.ASAAS) {
            refundAsaas(appointment);
            return;
        }

        if (appointment.getStripePaymentIntentId() == null) {
            log.info("Agendamento {} sem pagamento registrado: nada a reembolsar.", appointment.getId());
            return;
        }
        log.error("REEMBOLSO MANUAL NECESSÁRIO: o agendamento {} foi pago no Stripe (pagamento {}), que não é mais usado. "
                        + "Reembolse pelo painel do Stripe.",
                appointment.getId(), appointment.getStripePaymentIntentId());
    }

    /**
     * Estorno total da cobrança no Asaas. O estorno só vale quando refunds[].status = DONE; Pix pode
     * ficar pendente por um tempo, então status diferente de DONE vai para o log para conferência.
     * Erros temporários desfazem o cancelamento (o usuário tenta de novo); os definitivos não o
     * impedem e ficam no log para reembolso manual.
     */
    private void refundAsaas(MentorshipAppointment appointment) {
        String paymentId = appointment.getAsaasPaymentId();
        if (paymentId == null || paymentId.isBlank()) {
            log.info("Agendamento {} sem pagamento no Asaas: nada a reembolsar.", appointment.getId());
            return;
        }

        try {
            AsaasPaymentResponse payment = asaasClient.refundPayment(paymentId);
            if (payment.hasRefundDone()) {
                log.info("Reembolso Asaas concluído para a cobrança {} (agendamento {}).", paymentId, appointment.getId());
            } else {
                log.warn("Reembolso Asaas solicitado para a cobrança {} (agendamento {}), status da cobrança {}. Confirmar no painel que ficou DONE.",
                        paymentId, appointment.getId(), payment.status());
            }
        } catch (AsaasApiException e) {
            if (e.isRetryable()) {
                throw e;
            }
            log.error("REEMBOLSO MANUAL NECESSÁRIO: cobrança {} do agendamento {} não pôde ser reembolsada no Asaas ({}).",
                    paymentId, appointment.getId(), e.getMessage());
        }
    }

    /**
     * Erros temporários (API fora do ar, 429/5xx) são relançados: a transação do cancelamento é
     * desfeita e o usuário pode tentar de novo. Erros definitivos (ex.: 5020 prazo excedido,
     * 5012 saldo insuficiente) não impedem o cancelamento; ficam no log para reembolso manual.
     */
    private void refundDLocalGo(MentorshipAppointment appointment) {
        String paymentId = appointment.getDlocalPaymentId();
        if (paymentId == null || paymentId.isBlank()) {
            log.info("Agendamento {} sem pagamento no dLocal Go: nada a reembolsar.", appointment.getId());
            return;
        }

        try {
            DLocalGoRefundResponse refund = dLocalGoClient.createRefund(
                    DLocalGoRefundRequest.builder().paymentId(paymentId).build());

            if (refund.isRejected()) {
                log.error("REEMBOLSO MANUAL NECESSÁRIO: o dLocal Go recusou o reembolso {} do pagamento {} (agendamento {}).",
                        refund.id(), paymentId, appointment.getId());
            } else {
                log.info("Reembolso dLocal Go criado: {} (status {}) para o pagamento {}", refund.id(), refund.status(), paymentId);
            }
        } catch (DLocalGoApiException e) {
            if (e.isRetryable()) {
                throw e;
            }
            log.error("REEMBOLSO MANUAL NECESSÁRIO: pagamento {} do agendamento {} não pôde ser reembolsado ({}).",
                    paymentId, appointment.getId(), e.getMessage());
        }
    }
}