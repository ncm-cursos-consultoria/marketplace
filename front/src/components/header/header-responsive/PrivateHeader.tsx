"use client";

import { Menu } from "lucide-react";
import { LanguageToggle } from "../../toggle-languages";

interface PrivateHeaderProps {
  onMenuOpen?: () => void;
}

export function PrivateHeader({
  onMenuOpen,
}: PrivateHeaderProps) {
  return (
    <header className="sticky top-0 z-30 flex w-full items-center justify-between border-b border-gray-200 bg-white px-4 py-3 md:justify-end md:px-6">

      {onMenuOpen && (
        <button
          type="button"
          onClick={onMenuOpen}
          className="text-blue-900 md:hidden"
          aria-label="Menu"
        >
          <Menu className="h-6 w-6" />
        </button>
      )}

      <LanguageToggle />

    </header>
  );
}