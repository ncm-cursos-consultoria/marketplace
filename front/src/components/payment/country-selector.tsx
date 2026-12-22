"use client";

import { cn } from "@/lib/utils";
import { BrazilFlag, ParaguayFlag } from "./country-flags";

/** Pais em que o cliente paga. Define o gateway no back-end: BR = Asaas, PY = dLocal Go. */
export type PaymentCountry = "BR" | "PY";

const OPTIONS: { code: PaymentCountry; name: string; detail: string; Flag: typeof BrazilFlag }[] = [
  { code: "BR", name: "Brasil", detail: "Pix ou cartao, em reais", Flag: BrazilFlag },
  { code: "PY", name: "Paraguai", detail: "Cartao, valor em guaranies", Flag: ParaguayFlag },
];

interface CountrySelectorProps {
  value: PaymentCountry;
  onChange: (country: PaymentCountry) => void;
  disabled?: boolean;
  /** Versao menor, sem a linha de detalhe. */
  compact?: boolean;
  className?: string;
}

/** Caixa de opcoes com a bandeira do pais onde o cliente vai pagar. */
export function CountrySelector({ value, onChange, disabled, compact, className }: CountrySelectorProps) {
  return (
    <div role="radiogroup" aria-label="Pais do pagamento" className={cn("grid grid-cols-2 gap-2", className)}>
      {OPTIONS.map(({ code, name, detail, Flag }) => {
        const selected = value === code;
        return (
          <button
            key={code}
            type="button"
            role="radio"
            aria-checked={selected}
            disabled={disabled}
            onClick={() => onChange(code)}
            className={cn(
              "flex items-center gap-2 rounded-lg border p-2 text-left transition-colors disabled:opacity-50",
              selected ? "border-green-600 bg-green-50 ring-1 ring-green-600" : "border-neutral-200 hover:bg-neutral-50"
            )}
          >
            <Flag className="h-5 w-7 shrink-0 rounded-sm border border-neutral-200" />
            <span className="min-w-0">
              <span className="block text-sm font-medium leading-tight">{name}</span>
              {!compact && <span className="block text-[11px] leading-tight text-neutral-500">{detail}</span>}
            </span>
          </button>
        );
      })}
    </div>
  );
}
