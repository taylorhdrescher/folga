"use client";

import Link from "next/link";
import { usePathname, useRouter } from "next/navigation";
import { useCallback, useEffect, useState, useSyncExternalStore } from "react";
import { api, ApiError, post } from "@/lib/api";
import { SessaoContexto } from "@/lib/sessao";
import type { Eu } from "@/lib/types";
import { CHAVE_LINK_DEMO } from "./botao-demo";
import { IconeAjustes, IconeEquipe, IconeGrade, IconeMoeda, IconePainel, IconeRelogio, IconeSair, IconeTroca } from "./icones";
import { Logo } from "./logo";
import { Girando } from "./ui";

type ItemMenu = { href: string; nome: string; icone: React.FC<{ className?: string }>; soDono?: boolean; celular?: boolean };

const MENU: ItemMenu[] = [
  { href: "/app", nome: "Painel", icone: IconePainel, celular: true },
  { href: "/app/escalas", nome: "Escalas", icone: IconeGrade, celular: true },
  { href: "/app/equipe", nome: "Equipe", icone: IconeEquipe, celular: true },
  { href: "/app/operacao", nome: "Operação", icone: IconeRelogio },
  { href: "/app/trocas", nome: "Trocas", icone: IconeTroca, celular: true },
  { href: "/app/simulador", nome: "Custos e 40 h", icone: IconeMoeda, soDono: true },
  { href: "/app/ajustes", nome: "Ajustes", icone: IconeAjustes, celular: true },
];

function ativo(caminho: string, href: string) {
  return href === "/app" ? caminho === "/app" : caminho.startsWith(href);
}

// O link do funcionário da demo fica guardado na aba (sessionStorage).
const semAssinatura = () => () => {};
function lerLinkDemo() {
  return sessionStorage.getItem(CHAVE_LINK_DEMO);
}

/** A moldura da área logada: carrega quem está logado e desenha o menu. */
export function Casca({ children }: { children: React.ReactNode }) {
  const caminho = usePathname();
  const router = useRouter();
  const [eu, setEu] = useState<Eu | null>(null);
  const linkDemo = useSyncExternalStore(semAssinatura, lerLinkDemo, () => null);

  const carregar = useCallback(
    () =>
      api<Eu>("/api/auth/eu").then(setEu, (e) => {
        if (e instanceof ApiError && e.status === 401) router.replace(`/entrar?volta=${encodeURIComponent(caminho)}`);
      }),
    [router, caminho],
  );

  useEffect(() => {
    carregar();
    // só na primeira carga; trocas de página não precisam buscar de novo
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, []);

  async function sair() {
    try {
      await post("/api/auth/sair");
    } finally {
      sessionStorage.removeItem(CHAVE_LINK_DEMO);
      router.replace("/");
    }
  }

  if (!eu) {
    return (
      <div className="grid min-h-dvh place-items-center text-tinta-3">
        <Girando className="size-6" />
      </div>
    );
  }

  const dono = eu.usuario.papel === "DONO";
  const itens = MENU.filter((i) => dono || !i.soDono);
  const demo = linkDemo ? (JSON.parse(linkDemo) as { link: string; nome: string }) : null;

  return (
    <SessaoContexto.Provider value={{ eu, recarregar: carregar }}>
      {eu.empresa.demo && (
        <div className="sticky top-0 z-40 flex flex-wrap items-center justify-center gap-x-4 gap-y-1 bg-tinta px-4 py-2 text-center text-xs text-papel">
          <span>
            <b className="text-folga-2">Demonstração.</b> Padaria e pessoas fictícias; tudo some em 48 h. Você está como{" "}
            <b>{dono ? "dona" : "gerente"}</b>.
          </span>
          {demo && (
            <a href={demo.link} target="_blank" rel="noreferrer" className="rounded-full bg-papel/10 px-3 py-1 font-semibold hover:bg-papel/20">
              Abrir o celular de {demo.nome.split(" ")[0]} ↗
            </a>
          )}
        </div>
      )}
      <div className="lg:grid lg:min-h-dvh lg:grid-cols-[15.5rem_1fr]">
        {/* Menu lateral (computador) */}
        <aside className="hidden border-r border-linha bg-papel lg:block">
          <div className={`sticky ${eu.empresa.demo ? "top-9 h-[calc(100dvh-2.25rem)]" : "top-0 h-dvh"} flex flex-col p-5`}>
            <Logo href="/app" />
            <p className="mt-6 truncate text-xs text-tinta-3">{eu.empresa.nome}</p>
            <nav className="mt-3 space-y-0.5">
              {itens.map((i) => {
                const a = ativo(caminho, i.href);
                return (
                  <Link
                    key={i.href}
                    href={i.href}
                    className={`flex items-center gap-3 rounded-xl px-3 py-2.5 text-sm font-medium transition ${a ? "bg-tinta text-papel" : "text-tinta-2 hover:bg-papel-2 hover:text-tinta"}`}
                  >
                    <i.icone className="size-[18px]" />
                    {i.nome}
                  </Link>
                );
              })}
            </nav>
            <div className="mt-auto rounded-2xl border border-linha bg-cartao p-4">
              <p className="text-[11px] uppercase tracking-wider text-tinta-3">jornada em vigor</p>
              <p className="mt-1 font-serif text-3xl leading-none">{eu.regimeAtual.tetoHoras} h</p>
              <p className="mt-1 text-xs text-tinta-2">
                {eu.regimeAtual.folgasSemanais} folgas por semana
                {eu.proximoRegime && (
                  <>
                    {" "}· {eu.proximoRegime.tetoHoras} h em {eu.proximoRegime.desde.slice(8, 10)}/{eu.proximoRegime.desde.slice(5, 7)}/{eu.proximoRegime.desde.slice(0, 4)}
                  </>
                )}
              </p>
            </div>
            <div className="mt-4 flex items-center justify-between gap-2">
              <div className="min-w-0">
                <p className="truncate text-sm font-medium">{eu.usuario.nome}</p>
                <p className="text-xs text-tinta-3">{dono ? "Dono(a)" : "Gerente"}</p>
              </div>
              <button onClick={sair} className="grid size-9 place-items-center rounded-full text-tinta-3 hover:bg-papel-2 hover:text-tinta" aria-label="Sair">
                <IconeSair className="size-[18px]" />
              </button>
            </div>
          </div>
        </aside>

        <div className="min-w-0">
          {/* Topo (celular) */}
          <header className="flex items-center justify-between border-b border-linha px-4 py-3 lg:hidden">
            <Logo href="/app" />
            <button onClick={sair} className="grid size-9 place-items-center rounded-full text-tinta-3" aria-label="Sair">
              <IconeSair className="size-5" />
            </button>
          </header>
          <main className="mx-auto max-w-[1400px] px-4 pb-28 pt-6 sm:px-6 lg:px-10 lg:pb-12 lg:pt-10">{children}</main>
        </div>
      </div>

      {/* Barra de baixo (celular) */}
      <nav className="fixed inset-x-0 bottom-0 z-40 border-t border-linha bg-cartao/95 pb-[env(safe-area-inset-bottom)] backdrop-blur lg:hidden">
        <div className="grid grid-cols-5">
          {itens
            .filter((i) => i.celular)
            .slice(0, 5)
            .map((i) => {
              const a = ativo(caminho, i.href);
              return (
                <Link key={i.href} href={i.href} className={`flex flex-col items-center gap-1 py-2.5 text-[10px] font-medium ${a ? "text-folga" : "text-tinta-3"}`}>
                  <i.icone className="size-5" />
                  {i.nome}
                </Link>
              );
            })}
        </div>
      </nav>
    </SessaoContexto.Provider>
  );
}
