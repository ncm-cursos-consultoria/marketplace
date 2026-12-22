package com.ncm.marketplace.usecases.services.payment.dlocalgo;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.Optional;
import java.util.UUID;

/**
 * Monta e lê o "order_id" enviado ao dLocal Go. É por ele que o webhook descobre de quem é cada
 * pagamento. Formato: TIPO_idDoUsuarioOuAgendamento_sufixo (ids são UUID, sem underscore).
 *
 * MENT_{agendamento}_{nonce}      mentoria
 * CAND_{usuario}_{nonce}          primeira cobrança da assinatura do candidato
 * ENT_{usuario}_{nonce}           primeira cobrança da assinatura da empresa
 * RENC_{usuario}_{yyyyMMdd}       renovação do candidato
 * RENE_{usuario}_{yyyyMMdd}       renovação da empresa
 */
public final class DLocalGoOrderIds {

    public enum Type {
        MENTORSHIP("MENT"),
        CANDIDATE_SUBSCRIPTION("CAND"),
        ENTERPRISE_SUBSCRIPTION("ENT"),
        CANDIDATE_RENEWAL("RENC"),
        ENTERPRISE_RENEWAL("RENE");

        private final String prefix;

        Type(String prefix) {
            this.prefix = prefix;
        }

        public boolean isRenewal() {
            return this == CANDIDATE_RENEWAL || this == ENTERPRISE_RENEWAL;
        }

        public boolean isCandidate() {
            return this == CANDIDATE_SUBSCRIPTION || this == CANDIDATE_RENEWAL;
        }

        public boolean isEnterprise() {
            return this == ENTERPRISE_SUBSCRIPTION || this == ENTERPRISE_RENEWAL;
        }
    }

    public record Parsed(Type type, String referenceId) {
    }

    private static final DateTimeFormatter DAY = DateTimeFormatter.BASIC_ISO_DATE;

    private DLocalGoOrderIds() {
    }

    public static String mentorship(String appointmentId) {
        return Type.MENTORSHIP.prefix + "_" + appointmentId + "_" + nonce();
    }

    public static String candidateSubscription(String userId) {
        return Type.CANDIDATE_SUBSCRIPTION.prefix + "_" + userId + "_" + nonce();
    }

    public static String enterpriseSubscription(String userId) {
        return Type.ENTERPRISE_SUBSCRIPTION.prefix + "_" + userId + "_" + nonce();
    }

    public static String candidateRenewal(String userId, LocalDate day) {
        return Type.CANDIDATE_RENEWAL.prefix + "_" + userId + "_" + DAY.format(day);
    }

    public static String enterpriseRenewal(String userId, LocalDate day) {
        return Type.ENTERPRISE_RENEWAL.prefix + "_" + userId + "_" + DAY.format(day);
    }

    /** Vazio se o order_id não foi gerado por este sistema. */
    public static Optional<Parsed> parse(String orderId) {
        if (orderId == null) {
            return Optional.empty();
        }
        String[] parts = orderId.split("_", 3);
        if (parts.length < 3 || parts[1].isBlank()) {
            return Optional.empty();
        }
        for (Type type : Type.values()) {
            if (type.prefix.equals(parts[0])) {
                return Optional.of(new Parsed(type, parts[1]));
            }
        }
        return Optional.empty();
    }

    private static String nonce() {
        return UUID.randomUUID().toString().replace("-", "").substring(0, 12);
    }
}

