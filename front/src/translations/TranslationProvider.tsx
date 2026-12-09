"use client";

import { useState, useEffect, type ReactNode } from "react";
import { usePathname } from "next/navigation";
import { I18nextProvider } from "react-i18next";
import { createTranslationInstance } from "./translation.config";

interface TranslationProviderProps {
  children: ReactNode;
}

const STORAGE_KEY = "marketplace-language";

export function TranslationProvider({
  children,
}: TranslationProviderProps) {
  const [instance] = useState(() => createTranslationInstance());

  const pathname = usePathname();

  useEffect(() => {
    function handleLanguageChanged(language: string) {
      localStorage.setItem(STORAGE_KEY, language);
      document.documentElement.lang = language;
    }

    instance.on("languageChanged", handleLanguageChanged);

    const savedLanguage = localStorage.getItem(STORAGE_KEY);

    const language =
      pathname === "/es"
        ? "es"
        : pathname === "/"
          ? "pt-BR"
          : savedLanguage === "es"
            ? "es"
            : "pt-BR";

    void instance.changeLanguage(language);

    return () => {
      instance.off("languageChanged", handleLanguageChanged);
    };
  }, [instance, pathname]);

  return (
    <I18nextProvider i18n={instance}>
      {children}
    </I18nextProvider>
  );
}