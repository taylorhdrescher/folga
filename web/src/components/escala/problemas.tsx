"use client";

import { useState } from "react";
import { IconeAlerta, IconeCheck } from "@/components/icones";
import { diaCompleto } from "@/lib/format";
import type { EscalaDetalhe, Violacao } from "@/lib/types";
import type { Celula } from "./grade";

/*
 * A lista do que está errado. Primeiro o que impede de publicar (bloqueia),
 * depois os avisos. Os buracos de cobertura vêm com a explicação do porquê
 * (ex.: "as 3 pessoas da cozinha já trabalham nesse dia").
 */

function Item({ v, nome, irPara }: { v: Violacao; nome?: string; irPara: (c: Celula) => void }) {
  const clicavel = v.funcionarioId !== null && v.data !== null;
  return (
    <li>
      <button
        type="button"
        disabled={!clicavel}
        onClick={() => clicavel && irPara({ pessoa: v.funcionarioId!, data: v.data! })}
        className={`w-full rounded-2xl border p-3 text-left text-sm transition ${
          v.gravidade === "BLOQUEIA" ? "border-perigo/25 bg-perigo-suave/50 hover:bg-perigo-suave" : "border-alerta/20 bg-alerta-suave/40 hover:bg-alerta-suave"
        } disabled:cursor-default`}
      >
        <span className={`block text-xs font-semibold ${v.gravidade === "BLOQUEIA" ? "text-perigo" : "text-alerta"}`}>{v.titulo}</span>
        <span className="mt-0.5 block text-tinta">
          {nome && <b>{nome}: </b>}
          {v.mensagem}
        </span>
        <span className="mt-1 block text-[11px] text-tinta-3">{v.baseLegal}</span>
      </button>
    </li>
  );
}

export function Problemas({ detalhe, irPara }: { detalhe: EscalaDetalhe; irPara: (c: Celula) => void }) {
  const [aba, setAba] = useState<"regras" | "buracos">("regras");
  const nomes = new Map(detalhe.pessoas.map((p) => [p.id, p.nome]));
  const funcoes = new Map(detalhe.funcoes.map((f) => [f.id, f]));
  const regras = detalhe.violacoes.filter((v) => v.regra !== "COBERTURA");
  const bloqueios = regras.filter((v) => v.gravidade === "BLOQUEIA");
  const alertas = regras.filter((v) => v.gravidade === "ALERTA");

  return (
    <div className="rounded-3xl border border-linha bg-cartao p-4">
      <div className="mb-3 flex gap-1 rounded-full bg-papel-2 p-1 text-sm">
        {(
          [
            ["regras", `Regras (${regras.length})`],
            ["buracos", `Buracos (${detalhe.diagnosticos.length})`],
          ] as const
        ).map(([id, rotulo]) => (
          <button
            key={id}
            type="button"
            aria-pressed={aba === id}
            onClick={() => setAba(id)}
            className={`flex-1 rounded-full py-1.5 font-medium ${aba === id ? "bg-cartao shadow-sm" : "text-tinta-2"}`}
          >
            {rotulo}
          </button>
        ))}
      </div>

      {aba === "regras" ? (
        regras.length === 0 ? (
          <p className="flex items-center gap-2 rounded-2xl bg-ok-suave/60 p-4 text-sm text-ok">
            <IconeCheck className="size-5" /> Nenhuma regra quebrada.
          </p>
        ) : (
          <div className="max-h-[32rem] space-y-4 overflow-y-auto pr-1">
            {bloqueios.length > 0 && (
              <div>
                <p className="mb-2 flex items-center gap-1.5 text-xs font-semibold uppercase tracking-wider text-perigo">
                  <IconeAlerta className="size-4" /> impedem de publicar ({bloqueios.length})
                </p>
                <ul className="space-y-1.5">
                  {bloqueios.map((v, i) => (
                    <Item key={i} v={v} nome={v.funcionarioId !== null ? nomes.get(v.funcionarioId) : undefined} irPara={irPara} />
                  ))}
                </ul>
              </div>
            )}
            {alertas.length > 0 && (
              <div>
                <p className="mb-2 text-xs font-semibold uppercase tracking-wider text-alerta">avisos ({alertas.length})</p>
                <ul className="space-y-1.5">
                  {alertas.map((v, i) => (
                    <Item key={i} v={v} nome={v.funcionarioId !== null ? nomes.get(v.funcionarioId) : undefined} irPara={irPara} />
                  ))}
                </ul>
              </div>
            )}
          </div>
        )
      ) : detalhe.diagnosticos.length === 0 ? (
        <p className="flex items-center gap-2 rounded-2xl bg-ok-suave/60 p-4 text-sm text-ok">
          <IconeCheck className="size-5" /> Todos os horários cobertos.
        </p>
      ) : (
        <ul className="max-h-[32rem] space-y-1.5 overflow-y-auto pr-1">
          {detalhe.diagnosticos.map((d, i) => {
            const f = funcoes.get(d.funcaoId);
            return (
              <li key={i} className="rounded-2xl border border-linha p-3 text-sm">
                <p className="flex flex-wrap items-center gap-2 text-xs">
                  <span className="size-2 rounded-full" style={{ background: f?.cor }} />
                  <b>{f?.nome}</b>
                  <span className="text-tinta-3">
                    {diaCompleto(d.data)} · {d.inicio}–{d.fim}
                  </span>
                  <span className="ml-auto rounded-full bg-perigo-suave px-2 py-0.5 font-semibold text-perigo">falta {d.faltam}</span>
                </p>
                <p className="mt-1.5 text-tinta-2">{d.resumo}</p>
              </li>
            );
          })}
        </ul>
      )}
    </div>
  );
}
