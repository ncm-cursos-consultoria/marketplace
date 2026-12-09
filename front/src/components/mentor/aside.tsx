"use client";

import {
  Home,
  Calendar,
  User,
  LogOut,
  X,
  BookOpen,
  Settings,
  Clock,
} from "lucide-react";

import Link from "next/link";
import { usePathname } from "next/navigation";
import { UseUserMentor } from "@/context/user-mentor.context";
import { NotificationBell } from "../notification/NotificationBell";
import { useTranslation } from "react-i18next";

interface AsideMentorProps {
  isOpen?: boolean;
  onClose?: () => void;
}

type NavItem = {
  labelKey: string;
  href: string;
  icon: React.ReactNode;
  slug: string;
};

export function AsideMentor({
  isOpen,
  onClose,
}: AsideMentorProps) {
  const { t } = useTranslation();

  const { userMentor, logout, isLoggingOut } =
    UseUserMentor();

  const pathname = usePathname() || "";
  const mentorId = userMentor?.id;

  const base = `/br/mentor/${mentorId}`;

  const NAV_ITEMS: NavItem[] = [
    {
      labelKey: "menu.home",
      href: `${base}`,
      icon: <Home className="h-5 w-5" />,
      slug: "home",
    },
    {
      labelKey: "menu.mySchedule",
      href: `${base}/appointment`,
      icon: <Calendar className="h-5 w-5" />,
      slug: "agenda",
    },
    {
      labelKey: "menu.availability",
      href: `${base}/availability`,
      icon: <Clock className="h-5 w-5" />,
      slug: "availability",
    },
    {
      labelKey: "menu.myModules",
      href: `${base}/module`,
      icon: <BookOpen className="h-5 w-5" />,
      slug: "modules",
    },
    {
      labelKey: "menu.profile",
      href: `${base}/profile`,
      icon: <User className="h-5 w-5" />,
      slug: "profile",
    },
  ];

  const isActive = (href: string) =>
    pathname === href;

  const itemCls = (active: boolean) =>
    `flex items-center gap-3 rounded-lg px-3 py-2 transition-colors text-lg ${
      active
        ? "bg-gray-100 text-blue-900 font-semibold shadow-sm"
        : "text-gray-200 hover:bg-blue-800 hover:text-white"
    }`;

  return (
    <>
      {/* Overlay do menu mobile */}
      {isOpen && (
        <div
          className="fixed inset-0 z-40 bg-black/50 md:hidden animate-in fade-in duration-300"
          onClick={onClose}
        />
      )}

      {/* Menu lateral */}
      <aside
        className={`
          fixed inset-y-0 left-0 z-50 flex w-72 flex-col
          bg-blue-900 text-white transition-transform
          duration-300 ease-in-out
          ${isOpen ? "translate-x-0" : "-translate-x-full"}
          md:translate-x-0
        `}
      >
        {/* Cabeçalho do Aside */}
        <div className="shrink-0 px-6 py-6 border-b border-white/10 flex items-center justify-between">
          <div className="flex items-center gap-3 min-w-0">
            <div className="flex h-10 w-10 shrink-0 items-center justify-center rounded-lg bg-white/10 font-bold text-white">
              <User />
            </div>

            <div className="leading-tight min-w-0">
              <p className="font-semibold truncate">
                {userMentor?.firstName || t("menu.mentor")}
              </p>

              <p className="text-xs text-white/70 truncate">
                {t("menu.mentoringArea")}
              </p>
            </div>
          </div>

          <div className="flex shrink-0 items-center gap-2">
            <NotificationBell />

            <button
              type="button"
              onClick={onClose}
              className="md:hidden text-white p-1 hover:bg-white/10 rounded"
              aria-label={t("menu.closeMenu")}
            >
              <X className="h-6 w-6" />
            </button>
          </div>
        </div>

        {/* Navegação principal */}
        <nav className="flex-1 min-h-0 px-4 py-6 overflow-y-auto">
          <ul className="space-y-2">
            {NAV_ITEMS.map((item) => (
              <li key={item.slug}>
                <Link
                  href={item.href}
                  onClick={onClose}
                  aria-current={
                    isActive(item.href) ? "page" : undefined
                  }
                  className={itemCls(isActive(item.href))}
                >
                  {item.icon}

                  <span>{t(item.labelKey)}</span>
                </Link>
              </li>
            ))}
          </ul>
        </nav>

        {/* Rodapé: Botão de sair */}
        <div className="mt-auto shrink-0 border-t border-white/10 p-4">
          <button
            type="button"
            onClick={() => logout?.("/br/auth/sign-in")}
            disabled={isLoggingOut}
            className="inline-flex w-full items-center justify-center gap-2 rounded-lg bg-white/10 px-3 py-3 text-sm font-medium hover:bg-white/20 transition-colors disabled:opacity-60"
          >
            {isLoggingOut ? (
              <>
                <Settings className="h-4 w-4 animate-spin" />
                {t("menu.loggingOut")}
              </>
            ) : (
              <>
                <LogOut className="h-4 w-4" />
                {t("menu.endSession")}
              </>
            )}
          </button>
        </div>
      </aside>
    </>
  );
}