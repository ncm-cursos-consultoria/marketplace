import { api } from "../api";
import type { PaymentCountry } from "@/components/payment/country-selector";
import { SubscriptionResult } from "./subscription-result";

export interface postSubscriptionUserCandidateProps {
  id: string;
  /** BR = Asaas (padrao), PY = dLocal Go. */
  paymentCountry?: PaymentCountry;
  /** CARD (assinatura mensal, padrao) ou PIX (1 mes avulso, so no Brasil). */
  paymentMethod?: "CARD" | "PIX";
}

export const postSubscriptionUserCandidate = async (data: postSubscriptionUserCandidateProps): Promise<SubscriptionResult> => {
  const res = await api.post(`/subscription/user/candidate`, data);
  return res.data;
};