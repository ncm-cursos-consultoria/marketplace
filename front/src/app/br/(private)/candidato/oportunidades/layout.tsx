"use client";

import { Aside } from "@/components/aside/aside";
import { PrivateLayoutShell } from "@/components/layouts/PrivateLayoutShell";

export default function LayoutOportunidades({
  children,
}: {
  children: React.ReactNode;
}) {
  return (
    <PrivateLayoutShell
      sidebar={(props) => <Aside {...props} />}
    >
      {children}
    </PrivateLayoutShell>
  );
}