"use client";

import { AsidePartner } from "@/components/partner/aside-partnert";
import { UseUserPartner } from "@/context/user-partner.context";
import { PrivateLayoutShell } from "@/components/layouts/PrivateLayoutShell";
import { useTranslation } from "react-i18next";

export default function LayoutPartner({
  children,
}: {
  children: React.ReactNode;
}) {
  const { userPartner } = UseUserPartner();
  const typeUser = userPartner?.type;

  if (!typeUser) return null;

  if (typeUser !== "PARTNER") {
    return (
      <div className="flex items-center justify-center min-h-screen text-center">
        seu usuário não é parceiro
      </div>
    );
  }

  return (
    <PrivateLayoutShell
      sidebar={(props) => <AsidePartner {...props} />}
    >
      {children}
    </PrivateLayoutShell>
  );
}