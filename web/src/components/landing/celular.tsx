"use client";

import { AnimatePresence, motion, useInView } from "motion/react";
import { useEffect, useRef, useState } from "react";

/*
 * O celular do funcionário: abre pelo link, sem senha nem app. A animação
 * mostra um pedido de troca chegando, sendo aceito e indo para a gerência.
 */

const SEMANA = [
  { d: "seg 11", t: "06:00 – 15:24", f: "Balcão" },
  { d: "ter 12", t: "06:00 – 15:24", f: "Balcão" },
  { d: "qua 13", folga: true },
  { d: "qui 14", t: "09:00 – 18:24", f: "Caixa" },
  { d: "sex 15", t: "06:00 – 15:24", f: "Balcão" },
  { d: "sáb 16", t: "07:00 – 13:15", f: "Balcão" },
  { d: "dom 17", folga: true },
];

export function Celular() {
  const [passo, setPasso] = useState(0);
  const caixa = useRef<HTMLDivElement>(null);
  const visivel = useInView(caixa, { amount: 0.5 });

  useEffect(() => {
    if (!visivel) return;
    const tempos = [1600, 1700, 1300, 2600];
    const id = setTimeout(() => setPasso((p) => (p + 1) % 4), tempos[passo]);
    return () => clearTimeout(id);
  }, [passo, visivel]);

  return (
    <div ref={caixa} className="relative mx-auto w-[18.5rem]">
      <div className="rounded-[3rem] bg-tinta p-2.5 shadow-[0_50px_100px_-40px_rgb(21_23_28/0.6)]">
        <div className="relative h-[36rem] overflow-hidden rounded-[2.5rem] bg-papel">
          <div className="absolute left-1/2 top-2.5 z-20 h-6 w-24 -translate-x-1/2 rounded-full bg-tinta" />
          <div className="px-5 pt-12">
            <p className="text-[11px] uppercase tracking-[0.2em] text-tinta-3">Padaria Trigo Bom</p>
            <p className="mt-1 font-serif text-3xl leading-none">Oi, Carla</p>
            <div className="mt-4 flex gap-2">
              <div className="flex-1 rounded-2xl bg-folga p-3 text-white">
                <p className="text-[10px] uppercase tracking-wider text-white/75">próxima folga</p>
                <p className="font-serif text-xl leading-tight">qua 13</p>
              </div>
              <div className="flex-1 rounded-2xl bg-cartao p-3 ring-1 ring-linha">
                <p className="text-[10px] uppercase tracking-wider text-tinta-3">semana</p>
                <p className="font-mono text-lg font-semibold leading-tight">38h36</p>
              </div>
            </div>
            <ul className="mt-4 space-y-1.5">
              {SEMANA.map((s) => (
                <li
                  key={s.d}
                  className={`flex items-center justify-between rounded-xl px-3 py-2 text-xs ${s.folga ? "hachura text-folga ring-1 ring-folga/30" : "bg-cartao ring-1 ring-linha"}`}
                >
                  <span className="font-medium">{s.d}</span>
                  {s.folga ? <span className="font-semibold">folga</span> : <span className="font-mono text-tinta-2">{s.t}</span>}
                </li>
              ))}
            </ul>
          </div>

          <AnimatePresence>
            {passo >= 1 && (
              <motion.div
                initial={{ y: "110%" }}
                animate={{ y: 0 }}
                exit={{ y: "110%" }}
                transition={{ type: "spring", stiffness: 260, damping: 28 }}
                className="absolute inset-x-2 bottom-2 rounded-[2rem] bg-cartao p-4 shadow-2xl ring-1 ring-linha"
              >
                <AnimatePresence mode="wait">
                  {passo < 3 ? (
                    <motion.div key="pedido" exit={{ opacity: 0, scale: 0.96 }}>
                      <p className="text-[10px] uppercase tracking-wider text-tinta-3">pedido de troca</p>
                      <p className="mt-1 text-sm leading-snug">
                        <b>Bruno</b> pede para você cobrir o <b>sáb 16</b>. Ele faz a sua quinta.
                      </p>
                      <p className="mt-2 rounded-xl bg-ok-suave px-3 py-2 text-[11px] text-ok">✓ Sem quebrar nenhuma regra para os dois</p>
                      <div className="mt-3 grid grid-cols-2 gap-2">
                        <span className="rounded-full py-2.5 text-center text-xs font-semibold ring-1 ring-linha-forte">Recusar</span>
                        <motion.span
                          animate={passo === 2 ? { scale: [1, 0.92, 1] } : {}}
                          transition={{ duration: 0.35 }}
                          className="relative rounded-full bg-tinta py-2.5 text-center text-xs font-semibold text-papel"
                        >
                          Aceitar
                          {passo === 2 && (
                            <motion.span
                              initial={{ scale: 0, opacity: 0.6 }}
                              animate={{ scale: 2.4, opacity: 0 }}
                              transition={{ duration: 0.6 }}
                              className="absolute left-1/2 top-1/2 size-8 -translate-x-1/2 -translate-y-1/2 rounded-full bg-tinta/40"
                            />
                          )}
                        </motion.span>
                      </div>
                    </motion.div>
                  ) : (
                    <motion.div key="ok" initial={{ opacity: 0, scale: 0.96 }} animate={{ opacity: 1, scale: 1 }} className="flex items-center gap-3 py-2">
                      <span className="grid size-10 place-items-center rounded-full bg-ok text-white">✓</span>
                      <span className="text-sm leading-snug">
                        Aceito! Agora a <b>gerência</b> aprova e a escala nova aparece aqui.
                      </span>
                    </motion.div>
                  )}
                </AnimatePresence>
              </motion.div>
            )}
          </AnimatePresence>
        </div>
      </div>
    </div>
  );
}
