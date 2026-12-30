"use client";

import { AnimatePresence, motion, useInView } from "motion/react";
import { useEffect, useRef, useState } from "react";

/*
 * A mesma equipe, três momentos da lei. A grade se reorganiza sozinha:
 * 6x1 com 44 h (7h20 por dia, 1 folga) → 5x2 com 42 h (8h24, 2 folgas)
 * → 5x2 com 40 h (8h). Quem mexe no seletor para a animação automática.
 */

const DIAS = ["seg", "ter", "qua", "qui", "sex", "sáb", "dom"];
const PESSOAS = ["Ana", "Bruno", "Carla", "Diego", "Elisa", "Fábio"];

type Etapa = { id: string; quando: string; teto: number; escala: string; porDia: string; folgas: number[][] };

const ETAPAS: Etapa[] = [
  {
    id: "44",
    quando: "até 15/12/2026",
    teto: 44,
    escala: "6x1",
    porDia: "7h20",
    // Uma folga por pessoa; o domingo livre roda a cada 3 semanas.
    folgas: [[6], [0], [1], [2], [3], [4]],
  },
  {
    id: "42",
    quando: "desde 16/12/2026",
    teto: 42,
    escala: "5x2",
    porDia: "8h24",
    folgas: [[5, 6], [6, 0], [1, 2], [2, 3], [3, 4], [4, 5]],
  },
  {
    id: "40",
    quando: "a partir de 16/12/2027",
    teto: 40,
    escala: "5x2",
    porDia: "8h",
    folgas: [[5, 6], [6, 0], [1, 2], [2, 3], [3, 4], [4, 5]],
  },
];

const mola = { type: "spring", stiffness: 380, damping: 30 } as const;

export function SemanaViva() {
  const [etapa, setEtapa] = useState(0);
  const [automatico, setAutomatico] = useState(true);
  const caixa = useRef<HTMLDivElement>(null);
  const visivel = useInView(caixa, { amount: 0.4 });
  const atual = ETAPAS[etapa];

  useEffect(() => {
    if (!automatico || !visivel) return;
    const id = setInterval(() => setEtapa((e) => (e + 1) % ETAPAS.length), 3200);
    return () => clearInterval(id);
  }, [automatico, visivel]);

  const escolher = (i: number) => {
    setAutomatico(false);
    setEtapa(i);
  };

  const trabalhamNoDia = DIAS.map((_, d) => PESSOAS.length - atual.folgas.filter((f) => f.includes(d)).length);

  return (
    <div ref={caixa} className="relative rounded-[2rem] border border-linha bg-cartao p-4 shadow-[0_40px_80px_-40px_rgb(21_23_28/0.35)] sm:p-6">
      {/* Linha do tempo da lei */}
      <div role="radiogroup" aria-label="Momento da lei" className="relative mb-5 grid grid-cols-3 gap-1 rounded-full bg-papel-2 p-1">
        {ETAPAS.map((e, i) => (
          <button
            key={e.id}
            role="radio"
            aria-checked={etapa === i}
            onClick={() => escolher(i)}
            className="relative z-10 rounded-full px-2 py-2 text-center transition"
          >
            {etapa === i && (
              <motion.span layoutId="etapa-ativa" transition={mola} className="absolute inset-0 -z-10 rounded-full bg-tinta shadow" />
            )}
            <span className={`block font-mono text-sm font-semibold ${etapa === i ? "text-papel" : "text-tinta"}`}>{e.teto} h</span>
            <span className={`block text-[10px] ${etapa === i ? "text-papel/70" : "text-tinta-3"}`}>{e.quando}</span>
          </button>
        ))}
      </div>

      <div className="mb-3 flex items-baseline justify-between gap-3">
        <p className="text-sm text-tinta-2">
          Escala{" "}
          <AnimatePresence mode="popLayout" initial={false}>
            <motion.span
              key={atual.escala}
              initial={{ y: 10, opacity: 0 }}
              animate={{ y: 0, opacity: 1 }}
              exit={{ y: -10, opacity: 0 }}
              className="inline-block font-serif text-2xl text-tinta"
            >
              {atual.escala}
            </motion.span>
          </AnimatePresence>
        </p>
        <p className="font-mono text-xs text-tinta-3">
          {atual.porDia} por dia · {atual.folgas[0].length} folga{atual.folgas[0].length > 1 ? "s" : ""}
        </p>
      </div>

      <div className="grid grid-cols-[3.6rem_repeat(7,minmax(0,1fr))] gap-1 text-[11px] sm:grid-cols-[4.5rem_repeat(7,minmax(0,1fr))] sm:gap-1.5">
        <span />
        {DIAS.map((d, i) => (
          <span key={d} className={`pb-1 text-center font-medium uppercase tracking-wider ${i === 6 ? "text-folga" : "text-tinta-3"}`}>
            {d}
          </span>
        ))}
        {PESSOAS.map((p, linha) => (
          <Linha key={p} nome={p} folgas={atual.folgas[linha]} porDia={atual.porDia} linha={linha} />
        ))}
        <span className="pt-2 text-[10px] leading-tight text-tinta-3">no turno</span>
        {trabalhamNoDia.map((n, d) => (
          <span key={d} className="pt-2 text-center font-mono text-xs text-tinta-2">
            <AnimatePresence mode="popLayout" initial={false}>
              <motion.span key={n} initial={{ opacity: 0, y: 6 }} animate={{ opacity: 1, y: 0 }} exit={{ opacity: 0, y: -6 }} className="inline-block">
                {n}
              </motion.span>
            </AnimatePresence>
          </span>
        ))}
      </div>

      <div className="mt-5 flex flex-wrap items-center justify-between gap-3 border-t border-linha pt-4 text-xs text-tinta-2">
        <span className="inline-flex items-center gap-2">
          <span className="hachura size-3 rounded-[4px] border border-folga/40" /> folga
        </span>
        <span className="inline-flex items-center gap-2">
          <span className="size-3 rounded-[4px] bg-tinta" /> turno
        </span>
        <span className="font-mono">
          teto{" "}
          <AnimatePresence mode="popLayout" initial={false}>
            <motion.b key={atual.teto} initial={{ opacity: 0, y: 6 }} animate={{ opacity: 1, y: 0 }} exit={{ opacity: 0, y: -6 }} className="inline-block text-tinta">
              {atual.teto} h
            </motion.b>
          </AnimatePresence>{" "}
          / semana, sem reduzir salário
        </span>
      </div>
    </div>
  );
}

function Linha({ nome, folgas, porDia, linha }: { nome: string; folgas: number[]; porDia: string; linha: number }) {
  return (
    <>
      <span className="flex items-center truncate pr-1 text-xs font-medium text-tinta-2">{nome}</span>
      {DIAS.map((_, d) => {
        const folga = folgas.includes(d);
        return (
          <motion.div
            key={d}
            layout
            initial={false}
            animate={{
              backgroundColor: folga ? "rgba(255,79,31,0.06)" : "#15171c",
              borderColor: folga ? "rgba(255,79,31,0.45)" : "rgba(21,23,28,1)",
              scale: folga ? 0.94 : 1,
            }}
            transition={{ ...mola, delay: (linha * 7 + d) * 0.012 }}
            className={`relative grid h-9 place-items-center overflow-hidden rounded-lg border sm:h-11 ${folga ? "hachura" : ""}`}
          >
            <AnimatePresence mode="popLayout" initial={false}>
              <motion.span
                key={folga ? "f" : porDia}
                initial={{ opacity: 0, y: 8, filter: "blur(4px)" }}
                animate={{ opacity: 1, y: 0, filter: "blur(0px)" }}
                exit={{ opacity: 0, y: -8, filter: "blur(4px)" }}
                transition={{ duration: 0.28, delay: (linha * 7 + d) * 0.012 }}
                className={`font-mono text-[10px] sm:text-xs ${folga ? "font-semibold text-folga" : "text-papel/85"}`}
              >
                {folga ? "folga" : porDia}
              </motion.span>
            </AnimatePresence>
          </motion.div>
        );
      })}
    </>
  );
}
