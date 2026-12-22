import { api } from "../api";
import type { PaymentCountry } from "@/components/payment/country-selector";
import { SubscriptionResult } from "./subscription-result";

export interface postSubscriptionEnterpriseProps {
  id: string;
  /** BR = Asaas (padrao), PY = dLocal Go. */
  paymentCountry?: PaymentCountry;
  /** CARD (assinatura mensal, padrao) ou PIX (1 mes avulso, so no Brasil). */
  paymentMethod?: "CARD" | "PIX";
}

export const postSubscriptionEnterprise = async (data: postSubscriptionEnterpriseProps): Promise<SubscriptionResult> => {
  const res = await api.post(`/subscription/enterprise`, data);
  return res.data;
};