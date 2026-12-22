package com.ncm.marketplace.usecases.services.payment.dlocalgo;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.ncm.marketplace.usecases.services.payment.dlocalgo.DLocalGoOrderIds.Parsed;
import com.ncm.marketplace.usecases.services.payment.dlocalgo.DLocalGoOrderIds.Type;
import com.ncm.marketplace.usecases.services.payment.dlocalgo.dto.DLocalGoRecurringPaymentRequest;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDate;

import static org.junit.jupiter.api.Assertions.*;

class DLocalGoOrderIdsTest {

    private static final String UUID_ID = "6f1c2d3e-1111-4222-8333-444455556666";

    @Test
    void roundTripsEveryType() {
        assertEquals(new Parsed(Type.MENTORSHIP, UUID_ID), DLocalGoOrderIds.parse(DLocalGoOrderIds.mentorship(UUID_ID)).orElseThrow());
        assertEquals(new Parsed(Type.CANDIDATE_SUBSCRIPTION, UUID_ID), DLocalGoOrderIds.parse(DLocalGoOrderIds.candidateSubscription(UUID_ID)).orElseThrow());
        assertEquals(new Parsed(Type.ENTERPRISE_SUBSCRIPTION, UUID_ID), DLocalGoOrderIds.parse(DLocalGoOrderIds.enterpriseSubscription(UUID_ID)).orElseThrow());
        assertEquals(new Parsed(Type.CANDIDATE_RENEWAL, UUID_ID),
                DLocalGoOrderIds.parse(DLocalGoOrderIds.candidateRenewal(UUID_ID, LocalDate.of(2026, 12, 1))).orElseThrow());
        assertEquals(new Parsed(Type.ENTERPRISE_RENEWAL, UUID_ID),
                DLocalGoOrderIds.parse(DLocalGoOrderIds.enterpriseRenewal(UUID_ID, LocalDate.of(2026, 12, 1))).orElseThrow());
    }

    @Test
    void renewalOrderIdIsDeterministicPerDay() {
        assertEquals("RENC_" + UUID_ID + "_20261201", DLocalGoOrderIds.candidateRenewal(UUID_ID, LocalDate.of(2026, 12, 1)));
    }

    @Test
    void checkoutOrderIdsAreUniquePerAttempt() {
        assertNotEquals(DLocalGoOrderIds.mentorship(UUID_ID), DLocalGoOrderIds.mentorship(UUID_ID));
    }

    @Test
    void orderIdsFitTheDLocalGoLimit() {
        assertTrue(DLocalGoOrderIds.enterpriseSubscription(UUID_ID).length() <= 128);
    }

    @Test
    void foreignOrderIdsAreRejected() {
        assertTrue(DLocalGoOrderIds.parse(null).isEmpty());
        assertTrue(DLocalGoOrderIds.parse("").isEmpty());
        assertTrue(DLocalGoOrderIds.parse("83778").isEmpty());
        assertTrue(DLocalGoOrderIds.parse("XYZ_" + UUID_ID + "_abc").isEmpty());
        assertTrue(DLocalGoOrderIds.parse("MENT__abc").isEmpty());
    }

    @Test
    void recurringRequestSendsSnakeCaseOrderId() throws Exception {
        String json = new ObjectMapper().writeValueAsString(DLocalGoRecurringPaymentRequest.builder()
                .amount(new BigDecimal("19.99")).orderId("RENC_x_20261201").build());

        assertTrue(json.contains("\"order_id\":\"RENC_x_20261201\""), json);
        assertFalse(json.contains("orderId"), json);
    }
}
