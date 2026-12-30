import type { Metadata } from "next";

// O link pessoal não deve aparecer em buscadores (o next.config também manda noindex).
export const metadata: Metadata = { title: "Sua escala", robots: { index: false, follow: false } };

export default function Layout({ children }: { children: React.ReactNode }) {
  return children;
}
