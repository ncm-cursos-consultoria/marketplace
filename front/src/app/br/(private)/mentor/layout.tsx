"use client";

import { UseUserMentor } from "@/context/user-mentor.context";
import { AsideMentor } from "@/components/mentor/aside";
import { PrivateLayoutShell } from "@/components/layouts/PrivateLayoutShell";
import { useTranslation } from "react-i18next";

export default function LayoutMentor({
  children,
}: {
  children: React.ReactNode;
}) {
  const { t } = useTranslation();
  const { userMentor } = UseUserMentor();
  const typeUser = userMentor?.type;

  if (typeUser && typeUser !== "MENTOR") {
    return (
      <div className="flex items-center justify-center min-h-screen text-center p-6 bg-gray-50">
        <div className="max-w-md p-8 bg-white rounded-2xl shadow-sm border">
          <h2 className="text-xl font-bold text-red-600 mb-2">
            {t("auth.restrictedAccess")}
          </h2>

          <p className="text-gray-600">
            {t("auth.notMentor")}
          </p>
        </div>
      </div>
    );
  }

  return (
    <PrivateLayoutShell
      sidebar={(props) => <AsideMentor {...props} />}
    >
      <div className="w-full max-w-[1400px] mx-auto">
        {children}
      </div>
    </PrivateLayoutShell>
  );
}