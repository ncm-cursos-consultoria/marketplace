import Image from "next/image";
import { ButtonsMenu } from "./buttons-menu";
import { MenuNav } from "./menu-nav";
import logo from "@/assets/logo-ncm-horizontal.svg";
import logo20Anos from "@/assets/selo-20-anos.png";
import { LanguageToggle } from "../toggle-languages";

export function Header() {
  return (
    <header className="w-full bg-neutral-200 px-4 py-1 md:px-10">
      <nav className="flex w-full flex-wrap items-center justify-between gap-4">
        {/* Logo NCM e selo de 20 anos */}
        <div className="flex items-center gap-4 md:gap-12">
          <Image
            src={logo}
            alt="NCM Sistema e Consultoria"
            width={120}
            className="h-auto w-[100px] md:w-[120px]"
          />

          <Image
            src={logo20Anos}
            alt="NCM 20 anos"
            width={64}
            height={64}
            className="h-auto w-12 md:w-16"
          />
        </div>

        {/* Menu de navegação */}
        <div className="hidden md:block">
          <MenuNav />
        </div>

        {/* Idiomas e botões de acesso */}
        <div className="flex flex-wrap items-center gap-3">
          <LanguageToggle />
          <ButtonsMenu />
        </div>
      </nav>
    </header>
  );
}