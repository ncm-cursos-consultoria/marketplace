/** Resposta de POST /subscription/enterprise e /subscription/user/candidate. */
export interface SubscriptionResult {
  subscriptionId?: string;
  status?: string;
  /** Pagina do gateway: de pagamento para onde o usuario deve ser levado. Ausente quando nao ha o que pagar (ex.: teste gratis). */
  checkoutUrl?: string | null;
}