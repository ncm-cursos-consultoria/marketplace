"use client";

import { toast } from "sonner";
import {
  Dialog,
  DialogContent,
  DialogHeader,
  DialogTitle,
  DialogDescription,
} from "@/components/ui/dialog";
import { useQueryClient } from "@tanstack/react-query";
import { postSubscriptionEnterprise } from "@/service/subscription/post-subscription-enterprise";
import { UseUserEnteprise } from "@/context/user-enterprise.context";
import { PaymentCheckout } from "@/components/payment/payment-checkout";
import { ManualPixSection } from "@/components/payment/manual-pix-section";
import { scheduleRefreshes } from "@/lib/checkout-window";

const PIX_BUTTON_LABEL = "Pagar Pix anual R$ 5.000,00";

const CardDivider = () => (
  <div className="flex items-center gap-2 mb-4">
    <div className="flex-1 h-px bg-neutral-200" />
    <span className="text-xs text-neutral-400">ou pague online (confirmacao automatica)</span>
    <div className="flex-1 h-px bg-neutral-200" />
  </div>
);

interface CheckoutFormProps {
  enterpriseId: string;
  onSuccess: () => void;
}

/** Pagamento online no checkout do gateway do pais escolhido (redirecionamento). */
function EnterpriseCheckoutForm({ enterpriseId, onSuccess }: CheckoutFormProps) {
  const { userEnterprise } = UseUserEnteprise();
  const queryClient = useQueryClient();

  const refreshEnterprise = () => {
    queryClient.invalidateQueries({ queryKey: ["enterprise-profile", enterpriseId] });
    queryClient.invalidateQueries({ queryKey: ["authEnterprise"] });
  };

  return (
    <>
      <ManualPixSection
        createPath={userEnterprise?.id ? `enterprise/${userEnterprise.id}` : null}
        buttonLabel={PIX_BUTTON_LABEL}
        onReceiptSent={refreshEnterprise}
      />

      <CardDivider />

      <PaymentCheckout
        price="R$ 549,00"
        createSubscription={(options) => {
          if (!userEnterprise?.id) {
            return Promise.reject(new Error("Usuario da empresa nao encontrado. Tente recarregar a pagina."));
          }
          return postSubscriptionEnterprise({ id: userEnterprise.id, ...options });
        }}
        onRedirected={() => {
          toast.info("Conclua o pagamento na aba que abriu. Seu plano e liberado assim que o pagamento for confirmado.", { duration: 10000 });
          scheduleRefreshes(refreshEnterprise);
          onSuccess();
        }}
        onActivated={() => {
          // Sem cobranca agora: o back-end iniciou o teste gratis da empresa
          toast.success("Plano Standard ativado! Seu periodo de teste gratis comecou.");
          refreshEnterprise();
          setTimeout(() => onSuccess(), 2000);
        }}
      />
    </>
  );
}

interface UpgradeModalProps {
  isOpen: boolean;
  setIsOpen: (isOpen: boolean) => void;
  enterpriseId: string;
}

export function UpgradeModal({ isOpen, setIsOpen, enterpriseId }: UpgradeModalProps) {
  return (
    <Dialog open={isOpen} onOpenChange={setIsOpen}>
      <DialogContent className="sm:max-w-[425px]">
        <DialogHeader>
          <DialogTitle>Upgrade para o Plano Standard</DialogTitle>
          <DialogDescription>
            Escolha entre Pix anual ou cartao mensal para desbloquear todos os recursos.
          </DialogDescription>
        </DialogHeader>

        <div className="py-4">
          <EnterpriseCheckoutForm
            enterpriseId={enterpriseId}
            onSuccess={() => setIsOpen(false)}
          />
        </div>
      </DialogContent>
    </Dialog>
  );
}