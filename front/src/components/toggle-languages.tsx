"use client";

import { usePathname, useRouter } from "next/navigation";
import { useTranslation } from "react-i18next";
import {
  BR as FlagBR,
  ES as FlagES,
} from "country-flag-icons/react/3x2";

type Language = "pt-BR" | "es";

export function LanguageToggle() {
  const pathname = usePathname();
  const router = useRouter();
  const { i18n } = useTranslation();

  const isHomePage = pathname === "/" || pathname === "/es";

  const isES = isHomePage
    ? pathname === "/es"
    : i18n.resolvedLanguage === "es";

  const isBR = !isES;

  async function handleChangeLanguage(language: Language) {
    await i18n.changeLanguage(language);

    if (isHomePage) {
      router.push(language === "es" ? "/es" : "/");
    }
  }

  return (
    <div
      className="inline-flex items-center gap-1 rounded-full border border-neutral-300 bg-white px-1 py-1 shadow-sm"
      aria-label={isES ? "Cambiar idioma" : "Trocar idioma"}
    >
      <button
        type="button"
        aria-label="Português"
        aria-pressed={isBR}
        onClick={() => handleChangeLanguage("pt-BR")}
        className={`flex items-center gap-2 rounded-full px-3 py-1 text-sm transition ${
          isBR
            ? "bg-neutral-200 font-semibold"
            : "hover:bg-neutral-100"
        }`}
      >
        <FlagBR className="h-4 w-6 rounded-[2px]" />
        <span className="hidden sm:inline">PT-BR</span>
      </button>

      <button
        type="button"
        aria-label="Español"
        aria-pressed={isES}
        onClick={() => handleChangeLanguage("es")}
        className={`flex items-center gap-2 rounded-full px-3 py-1 text-sm transition ${
          isES
            ? "bg-neutral-200 font-semibold"
            : "hover:bg-neutral-100"
        }`}
      >
        <FlagES className="h-4 w-6 rounded-[2px]" />
        <span className="hidden sm:inline">ES</span>
      </button>
    </div>
  );
}