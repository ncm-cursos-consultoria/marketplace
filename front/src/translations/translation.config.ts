import { createInstance } from "i18next";
import ptBR from "./locales/pt-BR.json";
import es from "./locales/es.json";

export function createTranslationInstance() {
  const instance = createInstance();

  void instance.init({
    resources: {
      "pt-BR": {
        translation: ptBR,
      },
      es: {
        translation: es,
      },
    },

    lng: "pt-BR",
    fallbackLng: "pt-BR",

    supportedLngs: ["pt-BR", "es"],

    initAsync: false,

    interpolation: {
      escapeValue: false,
    },

    react: {
      useSuspense: false,
    },
  });

  return instance;
}