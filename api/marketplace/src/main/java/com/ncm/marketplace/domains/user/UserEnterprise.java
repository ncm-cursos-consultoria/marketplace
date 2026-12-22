package com.ncm.marketplace.domains.user;

import com.fasterxml.jackson.annotation.JsonManagedReference;
import com.ncm.marketplace.domains.enterprise.Enterprise;
import com.ncm.marketplace.domains.enums.PaymentProviderEnum;
import com.ncm.marketplace.domains.enums.SubscriptionStatusEnum;
import com.ncm.marketplace.domains.enums.UserTypeEnum;
import jakarta.persistence.*;
import lombok.*;
import lombok.experimental.SuperBuilder;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@SuperBuilder
@Entity
@DiscriminatorValue("ENTERPRISE")
public class UserEnterprise extends User {
    @Column(unique = true)
    private String stripeCustomerId;
    @Column(unique = true)
    private String stripeSubscriptionId;
    // Gateway que processa a assinatura (nulo = STRIPE, registros anteriores à migração)
    @Enumerated(EnumType.STRING)
    private PaymentProviderEnum paymentProvider;
    // merchant_checkout_token do dLocal Go: usado para cobrar o cartão nas renovações (allow_recurring)
    @Column(unique = true)
    private String dlocalCheckoutToken;
    // Último pagamento do dLocal Go já processado (evita processar a mesma notificação duas vezes)
    private String dlocalLastPaymentId;
    // Dia da última tentativa de renovação (evita cobrar duas vezes no mesmo dia)
    private java.time.LocalDate dlocalLastRenewalAttempt;
    // Asaas (Brasil): checkout em andamento, assinatura mensal (cartão) e última cobrança já processada
    private String asaasCheckoutId;
    @Column(unique = true)
    private String asaasSubscriptionId;
    private String asaasLastPaymentId;
    // Dia em que o teste grátis (sem cartão) começou; nulo = ainda não usou
    private java.time.LocalDate dlocalTrialStartedAt;
    @Enumerated(EnumType.STRING)
    private SubscriptionStatusEnum subscriptionStatus;
    @Builder.Default
    private Boolean admin = Boolean.FALSE;

    @OneToOne
    @JoinColumn(name = "enterpriseId", referencedColumnName = "id")
    @JsonManagedReference("user_enterprise-enterprise")
    private Enterprise enterprise;

    @Override
    public UserTypeEnum getType() {
        return UserTypeEnum.ENTERPRISE;
    }

    @PrePersist
    public void prePersist() {
        admin = Boolean.FALSE;
    }
}
