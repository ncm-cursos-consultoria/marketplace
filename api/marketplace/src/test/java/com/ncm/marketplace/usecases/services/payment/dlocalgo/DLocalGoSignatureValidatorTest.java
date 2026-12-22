package com.ncm.marketplace.usecases.services.payment.dlocalgo;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class DLocalGoSignatureValidatorTest {

    private static final String API_KEY = "MyMerchantApiKey";
    private static final String SECRET_KEY = "MyMerchantSecretKey";
    private static final String BODY = "{\"payment_id\":\"DP-283\"}";

    // Calculado de forma independente (Python hmac) com a regra da documentação:
    // HMAC-SHA256(chave = SecretKey, mensagem = ApiKey + corpo)
    private static final String EXPECTED = "67ba82a93deddefd9dfb8cfb36b3248d336ae1924a79dd07bb69c7e238a5aae7";

    private final DLocalGoSignatureValidator validator = new DLocalGoSignatureValidator(API_KEY, SECRET_KEY);

    private static String header(String signature) {
        return "V2-HMAC-SHA256, Signature: " + signature;
    }

    @Test
    void computesTheSignatureDefinedByTheDocumentation() {
        assertEquals(EXPECTED, DLocalGoSignatureValidator.computeSignature(API_KEY, SECRET_KEY, BODY));
    }

    @Test
    void acceptsValidSignature() {
        assertTrue(validator.isValid(BODY, header(EXPECTED)));
    }

    @Test
    void acceptsUppercaseHexSignature() {
        assertTrue(validator.isValid(BODY, header(EXPECTED.toUpperCase())));
    }

    @Test
    void rejectsTamperedBody() {
        assertFalse(validator.isValid("{\"payment_id\":\"DP-999\"}", header(EXPECTED)));
    }

    @Test
    void rejectsWrongSignature() {
        assertFalse(validator.isValid(BODY, header("0".repeat(64))));
    }

    @Test
    void rejectsMissingOrMalformedHeader() {
        assertFalse(validator.isValid(BODY, null));
        assertFalse(validator.isValid(BODY, ""));
        assertFalse(validator.isValid(BODY, "Bearer " + EXPECTED));
        assertFalse(validator.isValid(BODY, "V2-HMAC-SHA256, Signature: abc"));
        assertFalse(validator.isValid(null, header(EXPECTED)));
    }

    @Test
    void rejectsEverythingWhenKeysAreNotConfigured() {
        DLocalGoSignatureValidator unconfigured = new DLocalGoSignatureValidator("", "");
        assertFalse(unconfigured.isValid(BODY, header(EXPECTED)));
    }
}

