"use client";

import { useRouter } from "next/navigation";
import { useState } from "react";
import { post } from "@/lib/api";
import type { DemoSaida } from "@/lib/types";
import { Botao, useAviso } from "./ui";

export const CHAVE_LINK_DEMO = "folga:link-demo";

/**
 * Cria uma padaria fictícia só sua (14 pessoas, escala já publicada) e
 * entra nela. Leva alguns segundos: o servidor gera a escala passando por
 * todas as regras de verdade. O link do funcionário de exemplo fica
 * guardado nesta aba para o painel mostrar.
 */
export function BotaoDemo({
  className = "",
  papel = "DONO",
  variante = "primario",
  children = "Abrir a demonstração",
}: {
  className?: string;
  papel?: "DONO" | "GERENTE";
  variante?: "primario" | "tinta" | "secundario";
  children?: React.ReactNode;
}) {
  const router = useRouter();
  const avisar = useAviso();
  const [carregando, setCarregando] = useState(false);

  async function abrir() {
    setCarregando(true);
    try {
      const r = await post<DemoSaida>("/api/demo", { papel });
      sessionStorage.setItem(CHAVE_LINK_DEMO, JSON.stringify({ link: r.linkFuncionario, nome: r.funcionario }));
      router.push("/app");
    } catch (e) {
      avisar(e instanceof Error ? e.message : "Não foi possível abrir a demonstração.", "erro");
      setCarregando(false);
    }
  }

  return (
    <Botao onClick={abrir} carregando={carregando} variante={variante} className={`min-h-12 px-6 text-base ${className}`}>
      {carregando ? "Montando a escala da padaria…" : children}
    </Botao>
  );
}
