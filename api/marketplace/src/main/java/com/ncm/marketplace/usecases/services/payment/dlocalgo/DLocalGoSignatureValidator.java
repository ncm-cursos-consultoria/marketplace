package com.ncm.marketplace.usecases.services.payment.dlocalgo;

import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Valida a assinatura das notificações do dLocal Go.
 *
 * Header: Authorization: V2-HMAC-SHA256, Signature: &lt;hex&gt;
 * Assinatura esperada: HMAC-SHA256(chave = SecretKey, mensagem = ApiKey + corpoBruto), em hexadecimal.
 *
 * O corpo precisa ser o texto EXATO recebido (sem reserializar o JSON).
 */
@Slf4j
@Component
public class DLocalGoSignatureValidator {

    private static final Pattern HEADER_PATTERN =
            Pattern.compile("^\\s*V2-HMAC-SHA256\\s*,\\s*Signature:\\s*([0-9a-fA-F]{64})\\s*$");

    private final String apiKey;
    private final String secretKey;

    public DLocalGoSignatureValidator(
            @Value("${dlocalgo.api-key:}") String apiKey,
            @Value("${dlocalgo.secret-key:}") String secretKey
    ) {
        this.apiKey = apiKey;
        this.secretKey = secretKey;
    }

    /** true somente se as chaves estão configuradas e a assinatura do header confere com o corpo. */
    public boolean isValid(String rawBody, String authorizationHeader) {
        if (isBlank(apiKey) || isBlank(secretKey)) {
            log.error("Chaves do dLocal Go não configuradas: notificação rejeitada.");
            return false;
        }
        if (rawBody == null || authorizationHeader == null) {
            return false;
        }

        Matcher matcher = HEADER_PATTERN.matcher(authorizationHeader);
        if (!matcher.matches()) {
            return false;
        }

        String received = matcher.group(1).toLowerCase();
        String expected = computeSignature(apiKey, secretKey, rawBody);

        // Comparação em tempo constante (evita ataque por tempo de resposta)
        return MessageDigest.isEqual(
                expected.getBytes(StandardCharsets.UTF_8),
                received.getBytes(StandardCharsets.UTF_8)
        );
    }

    public static String computeSignature(String apiKey, String secretKey, String rawBody) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(secretKey.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
            byte[] hash = mac.doFinal((apiKey + rawBody).getBytes(StandardCharsets.UTF_8));

            StringBuilder hex = new StringBuilder(hash.length * 2);
            for (byte b : hash) {
                hex.append(String.format("%02x", b));
            }
            return hex.toString();
        } catch (Exception e) {
            throw new IllegalStateException("Falha ao calcular a assinatura HMAC do dLocal Go", e);
        }
    }

    private static boolean isBlank(String value) {
        return value == null || value.isBlank();
    }
}

