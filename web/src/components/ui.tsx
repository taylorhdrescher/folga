"use client";

import { AnimatePresence, motion } from "motion/react";
import { createContext, useCallback, useContext, useEffect, useId, useRef, useState, useSyncExternalStore } from "react";
import { createPortal } from "react-dom";

// ---------------------------------------------------------------- Botões

type Variante = "primario" | "tinta" | "secundario" | "fantasma" | "perigo" | "ok";

const VARIANTES: Record<Variante, string> = {
  primario: "bg-folga text-white hover:bg-folga-2 shadow-[0_10px_30px_-12px_rgb(255_79_31/0.7)]",
  tinta: "bg-tinta text-papel hover:bg-tinta-2",
  secundario: "border border-linha-forte bg-cartao text-tinta hover:bg-papel-2",
  fantasma: "text-tinta-2 hover:text-tinta hover:bg-papel-2",
  perigo: "border border-perigo/30 bg-perigo-suave text-perigo hover:bg-perigo/15",
  ok: "bg-ok text-white hover:brightness-110",
};

export function Botao({
  variante = "primario",
  carregando = false,
  className = "",
  children,
  disabled,
  ...props
}: React.ButtonHTMLAttributes<HTMLButtonElement> & { variante?: Variante; carregando?: boolean }) {
  return (
    <button
      {...props}
      disabled={disabled || carregando}
      className={`inline-flex min-h-10 items-center justify-center gap-2 rounded-full px-4 text-sm font-semibold transition active:scale-[0.98] disabled:cursor-not-allowed disabled:opacity-45 ${VARIANTES[variante]} ${className}`}
    >
      {carregando && <Girando />}
      {children}
    </button>
  );
}

export function Girando({ className = "size-4" }: { className?: string }) {
  return (
    <svg className={`animate-spin ${className}`} viewBox="0 0 24 24" fill="none" aria-hidden>
      <circle cx="12" cy="12" r="9" stroke="currentColor" strokeOpacity=".25" strokeWidth="3" />
      <path d="M21 12a9 9 0 0 0-9-9" stroke="currentColor" strokeWidth="3" strokeLinecap="round" />
    </svg>
  );
}

// ---------------------------------------------------------------- Campos

export const estiloCampo =
  "w-full rounded-xl border border-linha-forte bg-cartao px-3 py-2.5 text-sm text-tinta outline-none transition placeholder:text-tinta-3 focus:border-tinta focus:ring-4 focus:ring-tinta/5 aria-[invalid=true]:border-perigo";

export function Campo({
  rotulo,
  erro,
  dica,
  children,
}: {
  rotulo: string;
  erro?: string;
  dica?: string;
  children: (props: { id: string; "aria-invalid": boolean; "aria-describedby"?: string }) => React.ReactNode;
}) {
  const id = useId();
  const descricao = erro || dica ? `${id}-d` : undefined;
  return (
    <div className="space-y-1.5">
      <label htmlFor={id} className="block text-xs font-medium text-tinta-2">
        {rotulo}
      </label>
      {children({ id, "aria-invalid": Boolean(erro), "aria-describedby": descricao })}
      {(erro || dica) && (
        <p id={descricao} className={`text-xs ${erro ? "text-perigo" : "text-tinta-3"}`}>
          {erro ?? dica}
        </p>
      )}
    </div>
  );
}

/** Interruptor (liga/desliga) acessível. */
export function Chave({ ligado, mudar, rotulo, dica }: { ligado: boolean; mudar: (v: boolean) => void; rotulo: string; dica?: string }) {
  return (
    <button
      type="button"
      role="switch"
      aria-checked={ligado}
      onClick={() => mudar(!ligado)}
      className="flex w-full items-start justify-between gap-4 rounded-2xl border border-linha bg-cartao p-4 text-left transition hover:border-linha-forte"
    >
      <span>
        <span className="block text-sm font-medium">{rotulo}</span>
        {dica && <span className="mt-0.5 block text-xs text-tinta-3">{dica}</span>}
      </span>
      <span className={`relative mt-0.5 h-6 w-11 shrink-0 rounded-full transition ${ligado ? "bg-tinta" : "bg-papel-3"}`}>
        <motion.span
          layout
          transition={{ type: "spring", stiffness: 500, damping: 32 }}
          className={`absolute top-1 size-4 rounded-full bg-cartao shadow ${ligado ? "right-1" : "left-1"}`}
        />
      </span>
    </button>
  );
}

// ---------------------------------------------------------------- Selos e estados

export function Selo({ cor = "bg-tinta-3", children, className = "" }: { cor?: string; children: React.ReactNode; className?: string }) {
  return (
    <span className={`inline-flex items-center gap-1.5 rounded-full border border-linha bg-cartao px-2 py-0.5 text-[11px] font-medium text-tinta-2 ${className}`}>
      <span className={`size-1.5 rounded-full ${cor}`} aria-hidden />
      {children}
    </span>
  );
}

export function Cartao({ className = "", children, ...props }: React.HTMLAttributes<HTMLDivElement>) {
  return (
    <div {...props} className={`rounded-3xl border border-linha bg-cartao shadow-[0_1px_0_rgb(21_23_28/0.04),0_12px_32px_-24px_rgb(21_23_28/0.25)] ${className}`}>
      {children}
    </div>
  );
}

export function Vazio({ titulo, children }: { titulo: string; children?: React.ReactNode }) {
  return (
    <div className="pauta rounded-3xl border border-dashed border-linha-forte p-10 text-center">
      <p className="font-serif text-3xl">{titulo}</p>
      {children && <div className="mx-auto mt-2 max-w-md text-sm text-tinta-2">{children}</div>}
    </div>
  );
}

export function Esqueleto({ className = "" }: { className?: string }) {
  return <div className={`animate-pulse rounded-2xl bg-papel-2 ${className}`} />;
}

export function Erro({ mensagem, tentar }: { mensagem: string; tentar?: () => void }) {
  return (
    <div className="rounded-3xl border border-perigo/25 bg-perigo-suave/60 p-5 text-sm">
      <p className="font-semibold text-perigo">Não deu para carregar</p>
      <p className="mt-1 text-tinta-2">{mensagem}</p>
      {tentar && (
        <Botao variante="secundario" className="mt-3" onClick={tentar}>
          Tentar de novo
        </Botao>
      )}
    </div>
  );
}

export function Titulo({ sobre, titulo, children }: { sobre?: string; titulo: string; children?: React.ReactNode }) {
  return (
    <header className="mb-6 flex flex-wrap items-end justify-between gap-4">
      <div>
        {sobre && <p className="text-xs font-medium uppercase tracking-[0.18em] text-tinta-3">{sobre}</p>}
        <h1 className="font-serif text-4xl leading-none tracking-tight sm:text-5xl">{titulo}</h1>
      </div>
      {children && <div className="flex flex-wrap items-center gap-2">{children}</div>}
    </header>
  );
}

// ---------------------------------------------------------------- Modal / gaveta

const semAssinatura = () => () => {};

/**
 * Modal no computador, gaveta que sobe de baixo no celular. Fecha com Esc
 * ou clicando fora; o foco vai para dentro ao abrir e volta ao fechar.
 */
export function Modal({
  aberto,
  fechar,
  titulo,
  children,
  largura = "max-w-lg",
}: {
  aberto: boolean;
  fechar: () => void;
  titulo: string;
  children: React.ReactNode;
  largura?: string;
}) {
  const caixa = useRef<HTMLDivElement>(null);
  // O portal só existe no navegador (document.body); no servidor, nada.
  const montado = useSyncExternalStore(semAssinatura, () => true, () => false);

  useEffect(() => {
    if (!aberto) return;
    const anterior = document.activeElement as HTMLElement | null;
    const tecla = (e: KeyboardEvent) => e.key === "Escape" && fechar();
    document.addEventListener("keydown", tecla);
    document.body.style.overflow = "hidden";
    requestAnimationFrame(() => {
      const alvo = caixa.current?.querySelector<HTMLElement>("input, select, textarea, button:not([data-fechar])");
      alvo?.focus();
    });
    return () => {
      document.removeEventListener("keydown", tecla);
      document.body.style.overflow = "";
      anterior?.focus();
    };
  }, [aberto, fechar]);

  if (!montado) return null;
  return createPortal(
    <AnimatePresence>
      {aberto && (
        <div className="fixed inset-0 z-50 flex items-end justify-center sm:items-center sm:p-6">
          <motion.button
            type="button"
            aria-label="Fechar"
            data-fechar
            className="absolute inset-0 bg-tinta/40 backdrop-blur-[3px]"
            onClick={fechar}
            initial={{ opacity: 0 }}
            animate={{ opacity: 1 }}
            exit={{ opacity: 0 }}
          />
          <motion.div
            ref={caixa}
            role="dialog"
            aria-modal="true"
            aria-label={titulo}
            className={`relative max-h-[92dvh] w-full overflow-y-auto rounded-t-[2rem] border border-linha bg-cartao p-5 pb-[max(1.25rem,env(safe-area-inset-bottom))] shadow-2xl sm:rounded-[2rem] sm:p-7 ${largura}`}
            initial={{ y: 40, opacity: 0 }}
            animate={{ y: 0, opacity: 1 }}
            exit={{ y: 40, opacity: 0 }}
            transition={{ type: "spring", damping: 28, stiffness: 320 }}
          >
            <div className="mx-auto mb-4 h-1 w-10 rounded-full bg-papel-3 sm:hidden" aria-hidden />
            <div className="mb-5 flex items-start justify-between gap-4">
              <h2 className="font-serif text-3xl leading-tight">{titulo}</h2>
              <button
                type="button"
                data-fechar
                onClick={fechar}
                className="grid size-9 shrink-0 place-items-center rounded-full text-tinta-3 hover:bg-papel-2 hover:text-tinta"
                aria-label="Fechar"
              >
                <svg viewBox="0 0 24 24" className="size-5" fill="none" stroke="currentColor" strokeWidth="2">
                  <path d="M6 6l12 12M18 6 6 18" strokeLinecap="round" />
                </svg>
              </button>
            </div>
            {children}
          </motion.div>
        </div>
      )}
    </AnimatePresence>,
    document.body,
  );
}

// ---------------------------------------------------------------- Avisos (toast)

type Aviso = { id: number; texto: string; tipo: "ok" | "erro" };
const AvisoContexto = createContext<(texto: string, tipo?: Aviso["tipo"]) => void>(() => {});

export function useAviso() {
  return useContext(AvisoContexto);
}

export function Avisos({ children }: { children: React.ReactNode }) {
  const [avisos, setAvisos] = useState<Aviso[]>([]);
  const avisar = useCallback((texto: string, tipo: Aviso["tipo"] = "ok") => {
    const id = Date.now() + Math.random();
    setAvisos((a) => [...a, { id, texto, tipo }]);
    setTimeout(() => setAvisos((a) => a.filter((x) => x.id !== id)), 4500);
  }, []);

  return (
    <AvisoContexto.Provider value={avisar}>
      {children}
      <div className="pointer-events-none fixed inset-x-0 bottom-20 z-[70] flex flex-col items-center gap-2 px-4 lg:bottom-6" aria-live="polite">
        <AnimatePresence>
          {avisos.map((a) => (
            <motion.div
              key={a.id}
              initial={{ y: 16, opacity: 0, scale: 0.96 }}
              animate={{ y: 0, opacity: 1, scale: 1 }}
              exit={{ y: 8, opacity: 0 }}
              className="pointer-events-auto flex max-w-md items-center gap-3 rounded-full bg-tinta px-5 py-3 text-sm text-papel shadow-xl"
              role={a.tipo === "erro" ? "alert" : "status"}
            >
              <span className={`size-2 shrink-0 rounded-full ${a.tipo === "ok" ? "bg-ok" : "bg-folga"}`} />
              {a.texto}
            </motion.div>
          ))}
        </AnimatePresence>
      </div>
    </AvisoContexto.Provider>
  );
}
