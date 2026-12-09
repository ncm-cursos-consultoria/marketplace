"use client";

import { useState, type ReactNode } from "react";
import { PrivateHeader } from "../header/header-responsive/PrivateHeader";

interface SidebarProps {
  isOpen: boolean;
  onClose: () => void;
}

interface PrivateLayoutShellProps {
  children: ReactNode;
  sidebar: (props: SidebarProps) => ReactNode;
}

export function PrivateLayoutShell({
  children,
  sidebar,
}: PrivateLayoutShellProps) {
  const [isMenuOpen, setIsMenuOpen] = useState(false);

  return (
    <div className="min-h-screen bg-gray-100">
      {sidebar({
        isOpen: isMenuOpen,
        onClose: () => setIsMenuOpen(false),
      })}

      <div className="min-w-0 md:ml-72">
        <PrivateHeader
          onMenuOpen={() => setIsMenuOpen(true)}
        />

        <main className="p-6 lg:p-10">
          {children}
        </main>
      </div>
    </div>
  );
}