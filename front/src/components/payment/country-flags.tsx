import type { SVGProps } from "react";

/**
 * Bandeiras em SVG (e nao emoji): o Windows nao desenha emoji de bandeira, so as letras "BR"/"PY".
 * Versoes simplificadas, suficientes para o tamanho pequeno do seletor.
 */

export function BrazilFlag(props: SVGProps<SVGSVGElement>) {
  return (
    <svg viewBox="0 0 28 20" role="img" aria-label="Bandeira do Brasil" {...props}>
      <rect width="28" height="20" fill="#009b3a" />
      <polygon points="14,2.2 25.2,10 14,17.8 2.8,10" fill="#fedf00" />
      <circle cx="14" cy="10" r="4.4" fill="#002776" />
      <path d="M9.8 9.2 Q14 7.8 18.3 11.2" stroke="#ffffff" strokeWidth="0.9" fill="none" />
    </svg>
  );
}

export function ParaguayFlag(props: SVGProps<SVGSVGElement>) {
  return (
    <svg viewBox="0 0 28 20" role="img" aria-label="Bandeira do Paraguai" {...props}>
      <rect width="28" height="20" fill="#ffffff" />
      <rect width="28" height="6.67" fill="#d52b1e" />
      <rect y="13.33" width="28" height="6.67" fill="#0038a8" />
      <circle cx="14" cy="10" r="2.4" fill="none" stroke="#6b7280" strokeWidth="0.7" />
      <circle cx="14" cy="10" r="0.7" fill="#f2c200" />
    </svg>
  );
}