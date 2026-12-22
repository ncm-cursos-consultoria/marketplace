import { api } from "../api";
import type { PaymentCountry } from "@/components/payment/country-selector";

export const createCheckoutSession = async (appointmentId: string, paymentCountry: PaymentCountry = "BR") => {
  // Envia o ID do agendamento e o pais do pagamento; o backend escolhe o gateway e gera o Checkout
  const res = await api.post(`/mentorship/appointment/${appointmentId}/pay`, null, { params: { paymentCountry } });
  return res.data; // Esperamos { checkoutUrl: string }
};