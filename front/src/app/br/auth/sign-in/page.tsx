
"use client";

import { JSX, useState } from "react";
import { CandidateLogin } from "./candidate-login";
import { EnterpriseLogin } from "./enterprise-login";
import PartnerLogin from "./partner-login";
import { MentorLogin } from "./mentor-login";
import { TranslationTest } from "@/translations/TranslationTest";

type SelectType = "candidato" | "empresa" | "parceiro" | "mentor" | "Tradutor";

export default function SignIn() {
  const [selectType, setSelectType] =
    useState<SelectType>("candidato");

  const btn = (active: boolean) =>
    [
      "w-full min-w-0 px-2 sm:px-4 py-2 rounded-md",
      "transition-colors flex items-center justify-center",
      "cursor-pointer text-sm sm:text-base",
      "focus-visible:outline-2 focus-visible:outline-offset-2",
      "focus-visible:outline-green-700",
      active
        ? "bg-green-600 text-white shadow-sm border border-green-600"
        : "bg-white text-gray-800 border border-neutral-300 hover:bg-gray-50",
    ].join(" ");

  const forms: Record<SelectType, JSX.Element> = {
    candidato: <CandidateLogin />,
    empresa: <EnterpriseLogin />,
    parceiro: <PartnerLogin />,
    mentor: <MentorLogin />,
    Tradutor: <TranslationTest />,
  };

  return (
    <div className="w-full max-w-md min-w-0 flex flex-col gap-6 items-center">
      <div className="flex flex-col items-center text-center gap-2">
        <h1 className="font-bold text-2xl md:text-3xl text-gray-900">
          Continue sua jornada!
        </h1>

        <h2 className="font-medium text-lg md:text-xl text-gray-600">
          Seja bem-vindo novamente
        </h2>

        <div className="text-center text-gray-500">
          Escolha uma das opções abaixo para acessar sua conta
        </div>
      </div>

      <div className="grid grid-cols-2 sm:grid-cols-4 gap-2 w-full border shadow-md p-2 border-neutral-300 rounded-md">
        <button
          type="button"
          aria-pressed={selectType === "candidato"}
          onClick={() => setSelectType("candidato")}
          className={btn(selectType === "candidato")}
        >
          Candidato
        </button>

        <button
          type="button"
          aria-pressed={selectType === "parceiro"}
          onClick={() => setSelectType("parceiro")}
          className={btn(selectType === "parceiro")}
        >
          Prefeitura
        </button>

        <button
          type="button"
          aria-pressed={selectType === "empresa"}
          onClick={() => setSelectType("empresa")}
          className={btn(selectType === "empresa")}
        >
          Empresa
        </button>

        <button
          type="button"
          aria-pressed={selectType === "mentor"}
          onClick={() => setSelectType("mentor")}
          className={btn(selectType === "mentor")}
        >
          Mentor
        </button>
      </div>

      <div className="w-full min-w-0">
        {forms[selectType]}
      </div>
    </div>
  );
}
