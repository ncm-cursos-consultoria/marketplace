"use client";
import { useEffect, useState } from "react";
import { useRouter } from "next/navigation";
import { Button } from "@/components/ui/button";
import { resolveHomePath } from "@/lib/payment-return";

export default function PaymentSuccessPage() {
  const router = useRouter();
  const [canReturn, setCanReturn] = useState(false);

  useEffect(() => {
    // Aba aberta pelo sistema: fecha sozinha, como sempre foi
    const closeTimer = setTimeout(() => {
      window.close();
    }, 2000);
    // Checkout aberto na mesma aba: o navegador nao deixa fechar, entao oferece o caminho de volta
    const returnTimer = setTimeout(() => setCanReturn(true), 2600);

    return () => {
      clearTimeout(closeTimer);
      clearTimeout(returnTimer);
    };
  }, []);

  const handleReturn = async () => {
    router.push(await resolveHomePath());
  };

  return (
    <div className="h-screen grid place-items-center">
      <div className="text-center space-y-3 px-6">
        <h1 className="text-2xl font-bold text-emerald-600">Pagamento Confirmado!</h1>
        <p className="text-slate-500">Esta janela fechará automaticamente...</p>
        {canReturn && (
          <div className="space-y-3 pt-2">
            <p className="text-sm text-slate-500">
              Se esta janela não fechou, volte para a plataforma. A liberação do plano pode levar alguns instantes.
            </p>
            <Button onClick={handleReturn} className="bg-emerald-600 hover:bg-emerald-700">
              Voltar para a plataforma
            </Button>
          </div>
        )}
      </div>
    </div>
  );
}