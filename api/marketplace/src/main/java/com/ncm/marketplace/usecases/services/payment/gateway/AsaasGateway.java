package com.ncm.marketplace.usecases.services.payment.gateway;

import com.ncm.marketplace.domains.catalog.Module;
import com.ncm.marketplace.domains.enterprise.Enterprise;
import com.ncm.marketplace.domains.enums.AppointmentStatusEnum;
import com.ncm.marketplace.domains.enums.PaymentMethodEnum;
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
import com.ncm.marketplace.usecases.services.payment.asaas.AsaasApiException;
import com.ncm.marketplace.usecases.services.payment.asaas.AsaasClient;
import com.ncm.marketplace.usecases.services.payment.asaas.dto.AsaasCheckoutRequest;
import com.ncm.marketplace.usecases.services.payment.asaas.dto.AsaasCheckoutResponse;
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
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Gateway Asaas (Brasil, em reais): checkout hospedado, onde o cliente informa CPF/CNPJ e paga.
 *
 * - Cartão: checkout RECURRENT. Depois do pagamento o Asaas cria a assinatura e cobra todo mês
 *   sozinho (não há agendador de renovação nosso para o Asaas).
 * - Pix: checkout DETACHED de um mês de plano; a renovação é um novo pagamento.
 * - Mentoria: checkout DETACHED com Pix e cartão.
 * - A liberação do plano/mentoria acontece só pelo webhook (AsaasPaymentProcessor), nunca aqui.
 */
@Slf4j
@Component
public class AsaasGateway implements PaymentGateway {

    /** 16% de taxa + 30% administrativa sobre o valor por hora do mentor. */
    static final BigDecimal MENTORSHIP_FEE_MULTIPLIER = new BigDecimal("1.46");

    /** PNG 1x1 transparente: o campo imageBase64 do item é obrigatório na API. Troque pela logo em ASAAS_ITEM_IMAGE_BASE64. */
    static final String DEFAULT_ITEM_IMAGE =
            "iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAYAAAAfFcSJAAAADUlEQVR42mNkYPhfDwAChwGA60e6kgAAAABJRU5ErkJggg==";

    private final AsaasClient client;
    private final UserCandidateQueryService userCandidateQueryService;
    private final UserEnterpriseQueryService userEnterpriseQueryService;
    private final EnterpriseQueryService enterpriseQueryService;
    private final CrudEnterprise crudEnterprise;
    private final MentorshipAppointmentService mentorshipAppointmentService;
    private final MentorshipAppointmentQueryService mentorshipAppointmentQueryService;
    private final ModuleQueryService moduleQueryService;

    private final String frontendUrl;
    private final BigDecimal candidateAmount;
    private final BigDecimal enterpriseAmount;
    private final int enterpriseTrialDays;
    private final int minutesToExpire;
    private final boolean prefillCustomerData;
    private final String itemImageBase64;

    public AsaasGateway(
            AsaasClient client,
            UserCandidateQueryService userCandidateQueryService,
            UserEnterpriseQueryService userEnterpriseQueryService,
            EnterpriseQueryService enterpriseQueryService,
            CrudEnterprise crudEnterprise,
            MentorshipAppointmentService mentorshipAppointmentService,
            MentorshipAppointmentQueryService mentorshipAppointmentQueryService,
            ModuleQueryService moduleQueryService,
            @Value("${myapp.frontend-url:https://marketplace.ncmconsultoria.com.br}") String frontendUrl,
            @Value("${asaas.candidate-amount:19.99}") BigDecimal candidateAmount,
            @Value("${asaas.enterprise-amount:549.00}") BigDecimal enterpriseAmount,
            @Value("${asaas.enterprise-trial-days:30}") int enterpriseTrialDays,
            @Value("${asaas.minutes-to-expire:60}") int minutesToExpire,
            @Value("${asaas.prefill-customer-data:false}") boolean prefillCustomerData,
            @Value("${asaas.item-image-base64:}") String itemImageBase64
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
        this.candidateAmount = candidateAmount;
        this.enterpriseAmount = enterpriseAmount;
        this.enterpriseTrialDays = enterpriseTrialDays;
        this.minutesToExpire = minutesToExpire;
        this.prefillCustomerData = prefillCustomerData;
        this.itemImageBase64 = itemImageBase64 == null || itemImageBase64.isBlank() ? DEFAULT_ITEM_IMAGE : itemImageBase64;
    }

    @Override
    public PaymentProviderEnum provider() {
        return PaymentProviderEnum.ASAAS;
    }

    @Override
    @Transactional
    public SubscriptionResponse createUserCandidateSubscription(CreateSubscriptionRequest request) {
        UserCandidate candidate = userCandidateQueryService.findByIdOrThrow(request.getId());
        PaymentMethodEnum method = PaymentMethodEnum.fromCode(request.getPaymentMethod());

        AsaasCheckoutResponse checkout = client.createCheckout(subscriptionCheckout(
                "CAND", candidate.getId(), method, candidateAmount,
                "Plano Standard", "Plano Standard - NCM Marketplace",
                candidate.getFullName(), candidate.getEmail()));

        candidate.setAsaasCheckoutId(checkout.id());
        return pendingCheckout(checkout);
    }

    @Override
    @Transactional
    public SubscriptionResponse createEnterpriseSubscription(CreateSubscriptionRequest request) {
        UserEnterprise userEnterprise = userEnterpriseQueryService.findByIdOrThrow(request.getId());
        Enterprise enterprise = userEnterprise.getEnterprise();

        if (enterprise == null) {
            throw new IllegalStateException("Enterprise cannot be null on user enterprise");
        }

        PaymentMethodEnum method = PaymentMethodEnum.fromCode(request.getPaymentMethod());

        if (isEligibleForTrial(userEnterprise, enterprise)) {
            return startTrial(userEnterprise, enterprise);
        }

        AsaasCheckoutResponse checkout = client.createCheckout(subscriptionCheckout(
                "ENT", userEnterprise.getId(), method, enterpriseAmount,
                "Plano Standard Empresas", "Plano Standard Empresas - NCM Marketplace",
                enterprise.getLegalName(), userEnterprise.getEmail()));

        userEnterprise.setAsaasCheckoutId(checkout.id());
        return pendingCheckout(checkout);
    }

    /**
     * Cancela as próximas cobranças. O plano continua até o fim do período já pago; o agendador diário
     * rebaixa quando vence, pois o status passa a CANCELED.
     */
    @Override
    @Transactional
    public void cancelSubscription(String id) {
        String subscriptionId;
        if (enterpriseQueryService.existsById(id)) {
            UserEnterprise userEnterprise = enterpriseQueryService.findByIdOrThrow(id).getUserEnterprise();
            if (userEnterprise == null) {
                throw new NotFoundException("User not found with id " + id);
            }
            subscriptionId = userEnterprise.getAsaasSubscriptionId();
            cancelAtAsaas(subscriptionId);
            userEnterprise.setSubscriptionStatus(SubscriptionStatusEnum.CANCELED);
        } else if (userCandidateQueryService.existsById(id)) {
            UserCandidate candidate = userCandidateQueryService.findByIdOrThrow(id);
            subscriptionId = candidate.getAsaasSubscriptionId();
            cancelAtAsaas(subscriptionId);
            candidate.setSubscriptionStatus(SubscriptionStatusEnum.CANCELED);
        } else {
            throw new NotFoundException("User not found with id " + id);
        }
        log.info("Assinatura Asaas {} cancelada (sem novas cobranças) para o id {}", subscriptionId, id);
    }

    @Override
    @Transactional
    public Map<String, String> createMentorshipPayment(String appointmentId) {
        MentorshipAppointment appointment = mentorshipAppointmentQueryService.findByIdOrThrow(appointmentId);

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

        AsaasCheckoutResponse checkout = client.createCheckout(AsaasCheckoutRequest.builder()
                .billingTypes(List.of(AsaasCheckoutRequest.PIX, AsaasCheckoutRequest.CREDIT_CARD))
                .chargeTypes(List.of(AsaasCheckoutRequest.DETACHED))
                .minutesToExpire(minutesToExpire)
                .externalReference(reference("MENT", appointmentId))
                .callback(callback())
                .items(List.of(item("Mentoria", "Mentoria: " + module.getTitle(), mentorshipAmount(valuePerHour))))
                .customerData(customerData(candidate.getFullName(), candidate.getEmail()))
                .build());

        appointment.setAsaasCheckoutId(checkout.id());
        return Map.of("checkoutUrl", checkoutUrl(checkout));
    }

    // ---------------------------------------------------------------------------------------------

    private AsaasCheckoutRequest subscriptionCheckout(String prefix, String userId, PaymentMethodEnum method,
                                                      BigDecimal amount, String itemName, String itemDescription,
                                                      String payerName, String payerEmail) {
        AsaasCheckoutRequest.AsaasCheckoutRequestBuilder builder = AsaasCheckoutRequest.builder()
                .minutesToExpire(minutesToExpire)
                .externalReference(reference(prefix, userId))
                .callback(callback())
                .items(List.of(item(itemName, itemDescription, amount)))
                .customerData(customerData(payerName, payerEmail));

        if (method == PaymentMethodEnum.PIX) {
            // Pix avulso de um mês de plano
            builder.billingTypes(List.of(AsaasCheckoutRequest.PIX))
                    .chargeTypes(List.of(AsaasCheckoutRequest.DETACHED));
        } else {
            // Cartão: o Asaas cria a assinatura mensal depois que o cliente paga (1ª cobrança = hoje)
            builder.billingTypes(List.of(AsaasCheckoutRequest.CREDIT_CARD))
                    .chargeTypes(List.of(AsaasCheckoutRequest.RECURRENT))
                    .subscription(new AsaasCheckoutRequest.Subscription("MONTHLY", LocalDate.now().toString(), null));
        }
        return builder.build();
    }

    private boolean isEligibleForTrial(UserEnterprise userEnterprise, Enterprise enterprise) {
        return enterpriseTrialDays > 0
                && userEnterprise.getDlocalTrialStartedAt() == null
                && userEnterprise.getStripeCustomerId() == null
                && userEnterprise.getStripeSubscriptionId() == null
                && !PlansEnum.STANDARD.getName().equals(enterprise.getPlan());
    }

    /** Teste grátis controlado por nós, sem cartão (igual ao do dLocal Go; usa o mesmo marcador de uso único). */
    private SubscriptionResponse startTrial(UserEnterprise userEnterprise, Enterprise enterprise) {
        userEnterprise.setPaymentProvider(PaymentProviderEnum.ASAAS);
        userEnterprise.setDlocalTrialStartedAt(LocalDate.now());
        userEnterprise.setSubscriptionStatus(SubscriptionStatusEnum.PENDING);

        crudEnterprise.updateEnterprisePlan(enterprise.getId(), PlansEnum.STANDARD.getName());
        enterprise.getPlanEnterprise().setEndDate(LocalDate.now().plusDays(enterpriseTrialDays));

        log.info("Teste grátis de {} dias iniciado para a empresa {}", enterpriseTrialDays, enterprise.getId());

        return SubscriptionResponse.builder()
                .subscriptionId(userEnterprise.getId())
                .status("trialing")
                .build();
    }

    /** DELETE na assinatura; 404 = já não existe lá, segue o cancelamento local. */
    private void cancelAtAsaas(String subscriptionId) {
        if (subscriptionId == null || subscriptionId.isBlank()) {
            return;
        }
        try {
            client.cancelSubscription(subscriptionId);
        } catch (AsaasApiException e) {
            if (!e.isNotFound()) {
                throw e;
            }
            log.warn("Assinatura Asaas {} não encontrada ao cancelar: seguindo com o cancelamento local.", subscriptionId);
        }
    }

    private SubscriptionResponse pendingCheckout(AsaasCheckoutResponse checkout) {
        return SubscriptionResponse.builder()
                .subscriptionId(checkout.id())
                .status("pending")
                .checkoutUrl(checkoutUrl(checkout))
                .build();
    }

    private static String checkoutUrl(AsaasCheckoutResponse checkout) {
        if (checkout.link() == null || checkout.link().isBlank()) {
            throw new java.lang.IllegalStateException("O Asaas não devolveu o link do checkout (id " + checkout.id() + ").");
        }
        return checkout.link();
    }

    private AsaasCheckoutRequest.Item item(String name, String description, BigDecimal value) {
        return new AsaasCheckoutRequest.Item(truncate(name, 30), truncate(description, 150), 1, value, itemImageBase64);
    }

    private AsaasCheckoutRequest.Callback callback() {
        return new AsaasCheckoutRequest.Callback(
                frontendUrl + "/br/payment/success",
                frontendUrl + "/br/payment/failed",
                frontendUrl + "/br/payment/failed");
    }

    private AsaasCheckoutRequest.CustomerData customerData(String name, String email) {
        return prefillCustomerData ? new AsaasCheckoutRequest.CustomerData(name, email) : null;
    }

    /** Referência livre (até 200 caracteres) só para localizar o checkout no painel do Asaas. */
    private static String reference(String prefix, String id) {
        return prefix + "_" + id + "_" + UUID.randomUUID().toString().substring(0, 8);
    }

    /** Valor por hora do mentor + taxas, em reais com 2 casas. */
    static BigDecimal mentorshipAmount(double valuePerHour) {
        return BigDecimal.valueOf(valuePerHour)
                .multiply(MENTORSHIP_FEE_MULTIPLIER)
                .setScale(2, RoundingMode.HALF_UP);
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

