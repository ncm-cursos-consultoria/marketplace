"use client";

import { AsideEnterprise } from "@/components/enterprise/aside";
import { UseUserEnteprise } from "@/context/user-enterprise.context";
import { PrivateLayoutShell } from "@/components/layouts/PrivateLayoutShell";

export default function LayoutEnterprise({
  children,
}: {
  children: React.ReactNode;
}) {
  const { userEnterprise } = UseUserEnteprise();
  const typeUser = userEnterprise?.type;

  if (typeUser === "CANDIDATE") {
    return (
      <div className="flex items-center justify-center min-h-screen">
        seu usuário não é uma empresa
      </div>
    );
  }

  return (
    <PrivateLayoutShell
      sidebar={(props) => <AsideEnterprise {...props} />}
    >
      {children}
    </PrivateLayoutShell>
  );
}