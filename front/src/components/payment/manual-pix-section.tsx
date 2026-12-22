"use client";

import { Button } from "@/components/ui/button";
import { Copy, Loader2, Upload } from "lucide-react";
import React, { useState } from "react";
import { toast } from "sonner";

type ManualPixPayment = {
  id: string;
  expectedAmount: number;
  status: string;
  txid: string;
  pixPayload: string;
  qrCodeImageUrl: string;
  beneficiaryName: string;
};

interface ManualPixSectionProps {
  /** Rota do back-end que cria o pagamento (ex.: "candidate/123"). Nulo enquanto o usuario nao carregou. */
  createPath: string | null;
  /** Texto do botao, ex.: "Pagar Pix anual R$ 200,00". */
  buttonLabel: string;
  /** Chamado depois que o comprovante e enviado (para atualizar os dados da tela). */
  onReceiptSent?: () => void;
}

/**
 * Pix anual manual (QR Code, comprovante e revisao). Nao depende de nenhum gateway: funciona
 * igual independente do gateway de cartao.
 */
export function ManualPixSection({ createPath, buttonLabel, onReceiptSent }: ManualPixSectionProps) {
  const [pixPayment, setPixPayment] = useState<ManualPixPayment | null>(null);
  const [receiptFile, setReceiptFile] = useState<File | null>(null);
  const [isCreatingPix, setIsCreatingPix] = useState(false);
  const [isUploadingReceipt, setIsUploadingReceipt] = useState(false);

  const handlePixPayment = async () => {
    setIsCreatingPix(true);
    try {
      if (!createPath) {
        throw new Error("Usuario nao encontrado. Tente recarregar a pagina.");
      }
      const res = await fetch(`${process.env.NEXT_PUBLIC_API_URL}/manual-pix/${createPath}`, {
        method: "POST",
        credentials: "include",
      });

      if (!res.ok) {
        const errorData = await res.json().catch(() => ({}));
        throw new Error(errorData.message || `Erro ${res.status}`);
      }

      setPixPayment(await res.json());
    } catch (err: any) {
      toast.error(err.message || "Erro ao gerar pagamento via Pix.");
    } finally {
      setIsCreatingPix(false);
    }
  };

  const handleUploadReceipt = async () => {
    if (!pixPayment || !receiptFile) {
      toast.error("Selecione o comprovante antes de enviar.");
      return;
    }

    setIsUploadingReceipt(true);
    try {
      const formData = new FormData();
      formData.append("file", receiptFile);

      const res = await fetch(`${process.env.NEXT_PUBLIC_API_URL}/manual-pix/${pixPayment.id}/receipt`, {
        method: "POST",
        credentials: "include",
        body: formData,
      });

      if (!res.ok) {
        const errorData = await res.json().catch(() => ({}));
        throw new Error(errorData.message || `Erro ${res.status}`);
      }

      setPixPayment(await res.json());
      toast.success("Comprovante enviado. Seu pagamento ficou pendente de revisao.");
      onReceiptSent?.();
    } catch (err: any) {
      toast.error(err.message || "Erro ao enviar comprovante.");
    } finally {
      setIsUploadingReceipt(false);
    }
  };

  return (
    <>
      <div className="mb-4">
        <Button
          type="button"
          onClick={handlePixPayment}
          disabled={isCreatingPix}
          className="w-full bg-green-600 hover:bg-green-700"
        >
          {isCreatingPix ? <Loader2 className="h-4 w-4 mr-2 animate-spin" /> : null}
          {buttonLabel}
        </Button>
        <p className="text-xs text-center text-neutral-500 mt-1">
          Plano anual, com liberacao apos revisao do comprovante
        </p>
      </div>

      {pixPayment && (
        <div className="mb-4 space-y-3 rounded-md border p-3 text-sm">
          <div className="flex justify-center">
            <img src={pixPayment.qrCodeImageUrl} alt="QR Code Pix" className="h-44 w-44" />
          </div>
          <div className="space-y-1">
            <p><strong>Beneficiario:</strong> {pixPayment.beneficiaryName}</p>
            <p><strong>Valor:</strong> R$ {Number(pixPayment.expectedAmount).toLocaleString("pt-BR", { minimumFractionDigits: 2 })}</p>
            <p><strong>TXID:</strong> {pixPayment.txid}</p>
            <p><strong>Status:</strong> {pixPayment.status}</p>
          </div>
          <Button
            type="button"
            variant="outline"
            className="w-full"
            onClick={() => navigator.clipboard.writeText(pixPayment.pixPayload).then(() => toast.success("Pix copia e cola copiado."))}
          >
            <Copy className="h-4 w-4 mr-2" />
            Copiar Pix copia e cola
          </Button>
          <input
            type="file"
            accept="image/png,image/jpeg,application/pdf"
            onChange={(event) => setReceiptFile(event.target.files?.[0] || null)}
            className="w-full rounded-md border p-2 text-sm"
          />
          <Button
            type="button"
            onClick={handleUploadReceipt}
            disabled={isUploadingReceipt || !receiptFile || pixPayment.status === "PENDING_REVIEW"}
            className="w-full"
          >
            {isUploadingReceipt ? <Loader2 className="h-4 w-4 mr-2 animate-spin" /> : <Upload className="h-4 w-4 mr-2" />}
            Enviar comprovante
          </Button>
        </div>
      )}
    </>
  );
}

