import type { Metadata } from "next";
import { Casca } from "@/components/casca";

export const metadata: Metadata = { title: { default: "Painel", template: "%s · Folga" } };

export default function LayoutApp({ children }: LayoutProps<"/app">) {
  return <Casca>{children}</Casca>;
}
