"use client";

import { AnimatePresence, motion } from "motion/react";
import { useSyncExternalStore } from "react";

/** 16/12/2027, 00:00 em Brasília: começa o teto de 40 h (EC 141/2026). */
export const ALVO_40H = new Date("2027-12-16T00:00:00-03:00").getTime();

// Um "relógio" que avisa a cada segundo. No servidor não há hora: mostra traços.
function assinar(avisar: () => void) {
  const id = setInterval(avisar, 1000);
  return () => clearInterval(id);
}
const agoraEmSegundos = () => Math.floor(Date.now() / 1000);

export function useAgora() {
  return useSyncExternalStore(assinar, agoraEmSegundos, () => null);
}

function Digito({ valor }: { valor: string }) {
  return (
    <span className="relative inline-block h-[1em] w-[0.62em] overflow-hidden align-bottom">
      <AnimatePresence initial={false} mode="popLayout">
        <motion.span
          key={valor}
          initial={{ y: "100%" }}
          animate={{ y: "0%" }}
          exit={{ y: "-100%" }}
          transition={{ type: "spring", stiffness: 260, damping: 26 }}
          className="absolute inset-0 text-center"
        >
          {valor}
        </motion.span>
      </AnimatePresence>
    </span>
  );
}

function Bloco({ numero, rotulo, casas = 2 }: { numero: number | null; rotulo: string; casas?: number }) {
  const texto = numero === null ? "–".repeat(casas) : String(numero).padStart(casas, "0");
  return (
    <div className="flex flex-col items-center">
      <span className="font-mono text-5xl font-semibold leading-none tracking-tight text-papel tabular-nums sm:text-7xl lg:text-8xl">
        {texto.split("").map((c, i) => (
          <Digito key={`${i}-${texto.length}`} valor={c} />
        ))}
      </span>
      <span className="mt-3 text-[11px] uppercase tracking-[0.25em] text-papel/50">{rotulo}</span>
    </div>
  );
}

export function Contagem() {
  const agora = useAgora();
  const faltam = agora === null ? null : Math.max(0, Math.floor(ALVO_40H / 1000) - agora);
  if (faltam === 0) {
    return <p className="font-serif text-5xl text-papel">O teto de 40 h já está valendo.</p>;
  }
  const dias = faltam === null ? null : Math.floor(faltam / 86400);
  const h = faltam === null ? null : Math.floor((faltam % 86400) / 3600);
  const m = faltam === null ? null : Math.floor((faltam % 3600) / 60);
  const s = faltam === null ? null : faltam % 60;
  return (
    <div className="flex flex-wrap items-end justify-center gap-6 sm:gap-10" aria-live="off">
      <Bloco numero={dias} rotulo="dias" casas={3} />
      <span className="pb-8 font-mono text-4xl text-papel/25 sm:text-6xl">:</span>
      <Bloco numero={h} rotulo="horas" />
      <span className="pb-8 font-mono text-4xl text-papel/25 sm:text-6xl">:</span>
      <Bloco numero={m} rotulo="min" />
      <span className="hidden pb-8 font-mono text-4xl text-papel/25 sm:inline sm:text-6xl">:</span>
      <div className="hidden sm:block">
        <Bloco numero={s} rotulo="seg" />
      </div>
    </div>
  );
}
