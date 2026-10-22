import type { ReactNode } from "react";
import { Capacitor } from "@capacitor/core";
import ScreenLayout from "@/components/ScreenLayout";

// Shared legal content keeps its native shell inside the app and the public site layout on web.
export default function DocumentLayout({ children }: { children: ReactNode }) {
  return Capacitor.isNativePlatform()
    ? <ScreenLayout>{children}</ScreenLayout>
    : <div id="conteudo" tabIndex={-1} className="marketing-document marketing-wrap">{children}</div>;
}
