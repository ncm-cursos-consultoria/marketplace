package com.ncm.marketplace.usecases.services.payment.dlocalgo;

import com.ncm.marketplace.domains.enums.PaymentProviderEnum;
import com.ncm.marketplace.domains.mentorship.MentorshipAppointment;
import com.ncm.marketplace.usecases.services.payment.asaas.AsaasApiException;
import com.ncm.marketplace.usecases.services.payment.asaas.AsaasClient;
import com.ncm.marketplace.usecases.services.payment.asaas.dto.AsaasPaymentResponse;
import com.ncm.marketplace.usecases.services.payment.dlocalgo.dto.DLocalGoRefundRequest;
import com.ncm.marketplace.usecases.services.payment.dlocalgo.dto.DLocalGoRefundResponse;
import com.ncm.marketplace.usecases.services.subscription.MentorshipFinishingService;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class MentorshipRefundTest {

    private final DLocalGoClient client = mock(DLocalGoClient.class);
    private final AsaasClient asaasClient = mock(AsaasClient.class);
    private final MentorshipFinishingService service = new MentorshipFinishingService(client, asaasClient);

    private static MentorshipAppointment asaasAppointment(String paymentId) {
        MentorshipAppointment appointment = new MentorshipAppointment();
        appointment.setPaymentProvider(PaymentProviderEnum.ASAAS);
        appointment.setAsaasPaymentId(paymentId);
        return appointment;
    }

    @Test
    void asaasPaymentIsRefundedThroughAsaasOnly() {
        when(asaasClient.refundPayment("pay_1")).thenReturn(new AsaasPaymentResponse(
                "pay_1", null, null, null, "PIX", "REFUNDED", null, java.util.List.of(new AsaasPaymentResponse.Refund("DONE"))));

        service.refund(asaasAppointment("pay_1"));

        verify(asaasClient).refundPayment("pay_1");
        verifyNoInteractions(client);
    }

    @Test
    void asaasAppointmentWithoutPaymentDoesNothing() {
        service.refund(asaasAppointment(null));

        verifyNoInteractions(asaasClient, client);
    }

    @Test
    void asaasTemporaryErrorIsRethrownSoTheCancellationCanBeRetried() {
        when(asaasClient.refundPayment("pay_2")).thenThrow(new AsaasApiException(503, null, "fora do ar"));

        assertThrows(AsaasApiException.class, () -> service.refund(asaasAppointment("pay_2")));
    }

    @Test
    void asaasDefinitiveErrorDoesNotBlockTheCancellation() {
        when(asaasClient.refundPayment("pay_3")).thenThrow(new AsaasApiException(400, "invalid_action", "não pode estornar"));

        assertDoesNotThrow(() -> service.refund(asaasAppointment("pay_3")));
    }

    private static MentorshipAppointment dlocalAppointment(String paymentId) {
        MentorshipAppointment appointment = new MentorshipAppointment();
        appointment.setPaymentProvider(PaymentProviderEnum.DLOCALGO);
        appointment.setDlocalPaymentId(paymentId);
        return appointment;
    }

    @Test
    void dLocalGoPaymentIsRefundedInFull() throws Exception {
        when(client.createRefund(any())).thenReturn(new DLocalGoRefundResponse("REF-1", "DP-1", null, "BRL", "PENDING"));

        service.refund(dlocalAppointment("DP-1"));

        ArgumentCaptor<DLocalGoRefundRequest> captor = ArgumentCaptor.forClass(DLocalGoRefundRequest.class);
        verify(client).createRefund(captor.capture());
        assertEquals("DP-1", captor.getValue().paymentId());
        assertEquals(null, captor.getValue().amount());
    }

    @Test
    void freeMentorshipHasNothingToRefund() throws Exception {
        service.refund(dlocalAppointment(null));

        verifyNoInteractions(client);
    }

    @Test
    void appointmentWithoutAnyPaymentIsIgnored() {
        assertDoesNotThrow(() -> service.refund(new MentorshipAppointment()));
        verifyNoInteractions(client);
    }

    @Test
    void oldStripePaymentIsNotRefundedAutomaticallyAndDoesNotBlockTheCancellation() {
        MentorshipAppointment legacy = new MentorshipAppointment(); // sem provedor = Stripe (legado)
        legacy.setStripePaymentIntentId("pi_123");

        assertDoesNotThrow(() -> service.refund(legacy));
        verifyNoInteractions(client);
    }

    @Test
    void refundPastTheDeadlineDoesNotBlockTheCancellation() {
        when(client.createRefund(any())).thenThrow(new DLocalGoApiException(400, 5020, "Refund period exceeded", null));

        assertDoesNotThrow(() -> service.refund(dlocalAppointment("DP-1")));
    }

    @Test
    void rejectedRefundDoesNotBlockTheCancellation() {
        when(client.createRefund(any())).thenReturn(new DLocalGoRefundResponse("REF-2", "DP-1", null, "BRL", "REJECTED"));

        assertDoesNotThrow(() -> service.refund(dlocalAppointment("DP-1")));
    }

    @Test
    void temporaryErrorIsRethrownSoTheCancellationCanBeRetried() {
        when(client.createRefund(any())).thenThrow(new DLocalGoApiException(503, null, "down", null));

        assertThrows(DLocalGoApiException.class, () -> service.refund(dlocalAppointment("DP-1")));
    }
}


