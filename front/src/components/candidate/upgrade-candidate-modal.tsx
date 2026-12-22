"use client";

import { PaymentCheckout } from "@/components/payment/payment-checkout";
import { ManualPixSection } from "@/components/payment/manual-pix-section";
import { scheduleRefreshes } from "@/lib/checkout-window";
import { postSubscriptionUserCandidate } from "@/service/subscription/post-subscription-user-candidate";
import { useQueryClient } from "@tanstack/react-query";
import { CheckCircle2 } from "lucide-react";
import { toast } from "sonner";
import {
    Dialog,
    DialogContent,
    DialogDescription,
    DialogHeader,
    DialogTitle,
} from "@/components/ui/dialog";

const PIX_BUTTON_LABEL = "Pagar Pix anual R$ 200,00";

const CardDivider = () => (
    <div className="flex items-center gap-2 mb-4">
        <div className="flex-1 h-px bg-neutral-200" />
        <span className="text-xs text-neutral-400">ou pague online (confirmacao automatica)</span>
        <div className="flex-1 h-px bg-neutral-200" />
    </div>
);

interface CandidateCheckoutFormProps {
    userId: string;
    onSuccess: () => void;
}

/** Pagamento online no checkout do gateway do pais escolhido (redirecionamento). */
function CandidateCheckoutForm({ userId, onSuccess }: CandidateCheckoutFormProps) {
    const queryClient = useQueryClient();
    const refreshUser = () => queryClient.invalidateQueries({ queryKey: ["authUser"] });

    return (
        <>
            <ManualPixSection
                createPath={`candidate/${userId}`}
                buttonLabel={PIX_BUTTON_LABEL}
                onReceiptSent={refreshUser}
            />

            <CardDivider />

            <PaymentCheckout
                price="R$ 19,99"
                createSubscription={(options) => postSubscriptionUserCandidate({ id: userId, ...options })}
                onRedirected={() => {
                    toast.info("Conclua o pagamento na aba que abriu. Seu plano e liberado assim que o pagamento for confirmado.", { duration: 10000 });
                    scheduleRefreshes(refreshUser);
                    onSuccess();
                }}
                onActivated={() => {
                    toast.success("Upgrade para Plano Standard realizado!");
                    refreshUser();
                    setTimeout(() => onSuccess(), 2000);
                }}
            />
        </>
    );
}

interface UpgradeCandidateModalProps {
    isOpen: boolean;
    setIsOpen: (open: boolean) => void;
    userId: string;
}

export function UpgradeCandidateModal({ isOpen, setIsOpen, userId }: UpgradeCandidateModalProps) {
    return (
        <Dialog open={isOpen} onOpenChange={setIsOpen}>
            <DialogContent className="sm:max-w-sm">
                <DialogHeader>
                    <DialogTitle>Upgrade para Plano Standard</DialogTitle>
                    <DialogDescription>
                        Escolha entre Pix anual ou cartao mensal para desbloquear todos os recursos.
                    </DialogDescription>
                </DialogHeader>

                <div className="space-y-6 p-4 text-center">
                    <div>
                        <p className="text-3xl font-extrabold text-green-700">R$ 19,99</p>
                        <p className="text-sm text-neutral-500">por mes (cartao ou Pix), ou R$ 200,00 por ano no Pix com comprovante</p>
                    </div>

                    <ul className="list-disc list-inside space-y-2 text-sm text-gray-700 text-left mx-auto max-w-xs">
                        <li className="flex items-center gap-2">
                            <CheckCircle2 className="h-4 w-4 text-blue-600 flex-shrink-0" />
                            Acesso Ilimitado ao Portfolio de Cursos.
                        </li>
                        <li className="flex items-center gap-2">
                            <CheckCircle2 className="h-4 w-4 text-blue-600 flex-shrink-0" />
                            Visualizacao liberada de todos os Modulos.
                        </li>
                    </ul>
                </div>

                <div className="py-4">
                    <CandidateCheckoutForm
                        userId={userId}
                        onSuccess={() => setIsOpen(false)}
                    />
                </div>
            </DialogContent>
        </Dialog>
    );
}