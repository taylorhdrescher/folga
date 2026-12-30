"use client";

import { motion } from "motion/react";
import { semanaCurta } from "@/lib/format";
import type { EscalaDetalhe } from "@/lib/types";

/*
 * Mapa de calor da cobertura: para cada função e dia, uma tira com as
 * horas do dia. Vermelho = falta gente; verde = coberto; cinza = não
 * precisa de ninguém. Passe o mouse para ver "tem 1 de 2".
 */

const PRIMEIRA = 4;
const ULTIMA = 24;

function cor(tem: number, precisa: number) {
  if (precisa === 0) return tem > 0 ? "rgb(21 23 28 / 0.12)" : "rgb(21 23 28 / 0.04)";
  if (tem >= precisa) return tem > precisa ? "#4fb58c" : "#138a5e";
  const falta = (precisa - tem) / precisa;
  return `rgb(212 47 37 / ${0.35 + falta * 0.65})`;
}

export function MapaCobertura({ detalhe, dias }: { detalhe: EscalaDetalhe; dias: EscalaDetalhe["dias"] }) {
  const porChave = new Map(detalhe.cobertura.map((c) => [`${c.funcaoId}|${c.data}`, c.horas]));
  const funcoes = detalhe.funcoes.filter((f) => detalhe.cobertura.some((c) => c.funcaoId === f.id && c.horas.some(([, p]) => p > 0)));
  if (funcoes.length === 0) return null;

  return (
    <div className="rounded-3xl border border-linha bg-cartao p-4 sm:p-5">
      <div className="mb-4 flex flex-wrap items-center justify-between gap-3">
        <p className="font-serif text-2xl">Cobertura hora a hora</p>
        <div className="flex items-center gap-3 text-[11px] text-tinta-3">
          <span className="inline-flex items-center gap-1.5">
            <span className="size-2.5 rounded-sm bg-[#138a5e]" /> coberto
          </span>
          <span className="inline-flex items-center gap-1.5">
            <span className="size-2.5 rounded-sm bg-perigo" /> falta gente
          </span>
          <span className="inline-flex items-center gap-1.5">
            <span className="size-2.5 rounded-sm bg-tinta/10" /> fechado
          </span>
        </div>
      </div>
      <div className="rolagem-fina overflow-x-auto">
        <div className="grid min-w-[52rem] gap-x-2 gap-y-2" style={{ gridTemplateColumns: `7rem repeat(${dias.length}, minmax(0, 1fr))` }}>
          <span />
          {dias.map((d) => (
            <span key={d.data} className="text-center text-[10px] font-semibold uppercase tracking-wider text-tinta-3">
              {semanaCurta(d.data)}
            </span>
          ))}
          {funcoes.map((f) => (
            <div key={f.id} className="contents">
              <span className="flex items-center gap-2 truncate text-xs font-medium">
                <span className="size-2.5 shrink-0 rounded-full" style={{ background: f.cor }} />
                {f.nome}
              </span>
              {dias.map((d) => {
                const horas = porChave.get(`${f.id}|${d.data}`) ?? [];
                return (
                  <div key={d.data} className="flex h-8 gap-px overflow-hidden rounded-lg">
                    {horas.slice(PRIMEIRA, ULTIMA).map(([tem, precisa], i) => (
                      <motion.span
                        key={i}
                        className="flex-1"
                        initial={false}
                        animate={{ backgroundColor: cor(tem, precisa) }}
                        transition={{ duration: 0.4 }}
                        title={`${String(i + PRIMEIRA).padStart(2, "0")}h: ${tem} de ${precisa}`}
                      />
                    ))}
                  </div>
                );
              })}
            </div>
          ))}
          <span />
          {dias.map((d) => (
            <span key={d.data} className="flex justify-between px-0.5 font-mono text-[9px] text-tinta-3">
              <span>{PRIMEIRA}h</span>
              <span>14h</span>
              <span>24h</span>
            </span>
          ))}
        </div>
      </div>
    </div>
  );
}
