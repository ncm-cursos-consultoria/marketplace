"use client";

import { Button } from "@/components/ui/button";
import { discardCheckoutWindow, isSafeCheckoutUrl, openCheckoutWindow, redirectToCheckout } from "@/lib/checkout-window";
import { SubscriptionResult } from "@/service/subscription/subscription-result";
import { CreditCard, Loader2, QrCode } from "lucide-react";
import { useState } from "react";
import { toast } from "sonner";
import { CountrySelector, PaymentCountry } from "./country-selector";

export type PaymentMethod = "CARD" | "PIX";

interface PaymentCheckoutProps {
  /** Preco mensal para os textos dos botoes, ex.: "R$ 19,99". */
  price: string;
  /** Pede ao back-end para iniciar a cobranca no pais/forma escolhidos. */
  createSubscription: (options: { paymentCountry: PaymentCountry; paymentMethod: PaymentMethod }) => Promise<SubscriptionResult>;
  /** O usuario foi levado ao checkout do gateway. */
  onRedirected: () => void;
  /** O back-end ativou o plano sem pagamento (ex.: teste gratis da empresa). */
  onActivated: () => void;
}

/**
 * Pagamento online com escolha do pais. Brasil: Asaas (cartao mensal ou Pix de 1 mes). Paraguai:
 * dLocal Go (cartao). Os dados de pagamento sao digitados no checkout do gateway; nenhum dado de
 * cartao passa por este site.
 */
export function PaymentCheckout({ price, createSubscription, onRedirected, onActivated }: PaymentCheckoutProps) {
  const [country, setCountry] = useState<PaymentCountry>("BR");
  const [pendingMethod, setPendingMethod] = useState<PaymentMethod | null>(null);

  const start = async (paymentMethod: PaymentMethod) => {
    setPendingMethod(paymentMethod);
    // Abre a aba agora, dentro do clique, para o navegador nao bloquear
    const checkoutWindow = openCheckoutWindow();

    try {
      const result = await createSubscription({ paymentCountry: country, paymentMethod });

      if (result.checkoutUrl) {
        if (!isSafeCheckoutUrl(result.checkoutUrl)) {
          throw new Error("Link de pagamento invalido. Tente novamente.");
        }
        redirectToCheckout(checkoutWindow, result.checkoutUrl);
        onRedirected();
      } else {
        discardCheckoutWindow(checkoutWindow);
        onActivated();
      }
    } catch (error: any) {
      discardCheckoutWindow(checkoutWindow);
      toast.error(
        error?.response?.data?.message ||
          error?.message ||
          "Nao foi possivel iniciar o pagamento. Tente novamente."
      );
    } finally {
      setPendingMethod(null);
    }
  };

  const busy = pendingMethod !== null;

  return (
    <div className="space-y-3">
      <div className="space-y-1.5">
        <p className="text-xs font-medium text-neutral-600">Onde voce esta pagando?</p>
        <CountrySelector value={country} onChange={setCountry} disabled={busy} />
      </div>

      <Button
        type="button"
        onClick={() => start("CARD")}
        disabled={busy}
        className="w-full bg-green-600 hover:bg-green-700"
      >
        {pendingMethod === "CARD" ? (
          <Loader2 className="h-4 w-4 mr-2 animate-spin" />
        ) : (
          <>
            <CreditCard className="h-4 w-4 mr-2" />
            Assinar no cartao {price}/mes
          </>
        )}
      </Button>

      {country === "BR" && (
        <Button
          type="button"
          variant="outline"
          onClick={() => start("PIX")}
          disabled={busy}
          className="w-full"
        >
          {pendingMethod === "PIX" ? (
            <Loader2 className="h-4 w-4 mr-2 animate-spin" />
          ) : (
            <>
              <QrCode className="h-4 w-4 mr-2" />
              Pagar 1 mes no Pix {price}
            </>
          )}
        </Button>
      )}

      <p className="text-xs text-center text-neutral-500">
        {country === "BR"
          ? "Voce sera levado ao ambiente seguro do Asaas, onde informa o CPF/CNPJ e paga. O Pix vale por 1 mes; para renovar, pague de novo."
          : "Voce sera levado ao ambiente seguro do dLocal Go. O valor e convertido para guaranies no checkout. Opcao para pagamentos feitos no Paraguai."}
      </p>
    </div>
  );
}