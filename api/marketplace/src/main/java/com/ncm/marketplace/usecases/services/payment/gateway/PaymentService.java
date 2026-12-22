package com.ncm.marketplace.usecases.services.payment.gateway;

import com.ncm.marketplace.domains.enterprise.Enterprise;
import com.ncm.marketplace.domains.enums.PaymentCountryEnum;
import com.ncm.marketplace.domains.enums.PaymentMethodEnum;
import com.ncm.marketplace.domains.enums.PaymentProviderEnum;
import com.ncm.marketplace.domains.enums.SubscriptionStatusEnum;
import com.ncm.marketplace.domains.user.UserEnterprise;
import com.ncm.marketplace.exceptions.BadRequestException;
import com.ncm.marketplace.exceptions.NotFoundException;
import com.ncm.marketplace.gateways.dtos.requests.services.subscription.CreateSubscriptionRequest;
import com.ncm.marketplace.gateways.dtos.responses.services.subscription.SubscriptionResponse;
import com.ncm.marketplace.usecases.services.query.enterprises.EnterpriseQueryService;
import com.ncm.marketplace.usecases.services.query.user.candidate.UserCandidateQueryService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Arrays;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Ponto de entrada de cobranças: escolhe o gateway de pagamento.
 *
 * - Novas cobranças usam o gateway do país escolhido pelo cliente: BR = Asaas, PY = dLocal Go.
 * - Operações sobre algo que já existe (ex.: cancelar assinatura) usam o gateway que criou
 *   aquela assinatura.
 * - Assinaturas antigas do Stripe (provedor nulo ou STRIPE) não têm mais gateway: o cancelamento
 *   só marca o status no nosso banco (ver cancelLegacyStripeSubscription).
 */
@Slf4j
@Service
public class PaymentService {

    private final Map<PaymentProviderEnum, PaymentGateway> gateways = new EnumMap<>(PaymentProviderEnum.class);
    private final Set<PaymentCountryEnum> enabledCountries = EnumSet.noneOf(PaymentCountryEnum.class);
    private final EnterpriseQueryService enterpriseQueryService;
    private final UserCandidateQueryService userCandidateQueryService;

    public PaymentService(
            List<PaymentGateway> availableGateways,
            EnterpriseQueryService enterpriseQueryService,
            UserCandidateQueryService userCandidateQueryService,
            @Value("${payment.enabled-countries:BR,PY}") String enabledCountriesConfig
    ) {
        this.enterpriseQueryService = enterpriseQueryService;
        this.userCandidateQueryService = userCandidateQueryService;

        availableGateways.forEach(gateway -> gateways.put(gateway.provider(), gateway));

        Arrays.stream(enabledCountriesConfig.split(","))
                .map(String::trim)
                .filter(code -> !code.isEmpty())
                .forEach(code -> enabledCountries.add(PaymentCountryEnum.fromCode(code)));

        // Falha na subida (e não no primeiro pagamento) se o gateway de um país ativo não existir
        for (PaymentCountryEnum country : enabledCountries) {
            if (!gateways.containsKey(country.provider())) {
                throw new IllegalStateException("Gateway " + country.provider() + " (país " + country
                        + ") não está disponível. Gateways encontrados: " + gateways.keySet());
            }
        }

        log.info("Países de pagamento ativos: {}", enabledCountries);
    }

    /**
     * Gateway de um país para novas cobranças. Sem país = Brasil. País desligado em
     * payment.enabled-countries (interruptor de emergência) = erro 400.
     */
    public PaymentGateway forCountry(String countryCode) {
        PaymentCountryEnum country = PaymentCountryEnum.fromCode(countryCode);
        if (!enabledCountries.contains(country)) {
            throw new BadRequestException("Pagamentos pelo país " + country + " estão indisponíveis no momento.");
        }
        return forProvider(country.provider());
    }

    /** Gateway que criou uma cobrança antiga. */
    public PaymentGateway forProvider(PaymentProviderEnum provider) {
        PaymentGateway gateway = gateways.get(PaymentProviderEnum.orDefault(provider));
        if (gateway == null) {
            throw new IllegalStateException("Gateway de pagamento indisponível: " + PaymentProviderEnum.orDefault(provider));
        }
        return gateway;
    }

    public SubscriptionResponse createEnterpriseSubscription(CreateSubscriptionRequest request) {
        return gatewayFor(request).createEnterpriseSubscription(request);
    }

    public SubscriptionResponse createUserCandidateSubscription(CreateSubscriptionRequest request) {
        return gatewayFor(request).createUserCandidateSubscription(request);
    }

    /** Escolhe o gateway pelo país e valida a forma de pagamento (Pix só no Brasil). */
    private PaymentGateway gatewayFor(CreateSubscriptionRequest request) {
        PaymentGateway gateway = forCountry(request.getPaymentCountry());
        if (PaymentMethodEnum.fromCode(request.getPaymentMethod()) == PaymentMethodEnum.PIX
                && gateway.provider() != PaymentProviderEnum.ASAAS) {
            throw new BadRequestException("Pix só está disponível para pagamentos no Brasil.");
        }
        return gateway;
    }

    @Transactional
    public void cancelSubscription(String id) {
        PaymentProviderEnum provider = PaymentProviderEnum.orDefault(providerOfSubscriber(id));
        if (provider == PaymentProviderEnum.STRIPE) {
            cancelLegacyStripeSubscription(id);
            return;
        }
        forProvider(provider).cancelSubscription(id);
    }

    public Map<String, String> createMentorshipPayment(String appointmentId, String paymentCountry) {
        return forCountry(paymentCountry).createMentorshipPayment(appointmentId);
    }

    /**
     * Assinante antigo do Stripe: não há mais o que cancelar no gateway. Só marcamos como cancelada
     * para que o plano siga até o fim do período e o agendador diário o rebaixe depois.
     */
    private void cancelLegacyStripeSubscription(String id) {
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
        log.info("Assinatura antiga (Stripe) marcada como cancelada para o id {}", id);
    }

    /** Provedor da assinatura de uma empresa ou candidato; nulo se o id não existir ou for legado. */
    private PaymentProviderEnum providerOfSubscriber(String id) {
        if (enterpriseQueryService.existsById(id)) {
            Enterprise enterprise = enterpriseQueryService.findByIdOrThrow(id);
            UserEnterprise userEnterprise = enterprise.getUserEnterprise();
            return userEnterprise != null ? userEnterprise.getPaymentProvider() : null;
        }
        if (userCandidateQueryService.existsById(id)) {
            return userCandidateQueryService.findByIdOrThrow(id).getPaymentProvider();
        }
        return null;
    }
}
