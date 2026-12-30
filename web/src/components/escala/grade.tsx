"use client";

import { AnimatePresence, motion } from "motion/react";
import { useEffect, useRef, useState } from "react";
import { IconeLua } from "@/components/icones";
import { diaMes, ehDomingo, horas, iniciais, semanaCurta } from "@/lib/format";
import type { AlteracaoSimulada, EscalaDetalhe, Mudanca, Turno, Violacao } from "@/lib/types";

/*
 * A grade da escala: uma linha por pessoa, uma coluna por dia da semana.
 * Arrastar e soltar usa eventos de ponteiro (funciona com mouse e dedo):
 *  - soltar num dia vazio  → move o turno;
 *  - soltar em outro turno → troca os dois.
 * Enquanto arrasta, a API confere a mudança (simular) e a célula de destino
 * fica verde (pode) ou vermelha (quebraria uma regra), antes de soltar.
 */

export type Celula = { pessoa: number; data: string };

export const chave = (pessoa: number, data: string) => `${pessoa}|${data}`;

export function paraEntrada(t: Turno) {
  return { funcaoId: t.funcaoId, inicio: t.inicio, fim: t.fim, intervaloInicio: t.intervaloInicio, intervaloMin: t.intervaloMin };
}

/** As mudanças que um arrasto produz (mover ou trocar). */
export function mudancasDoArrasto(origem: Celula, destino: Celula, turnos: Map<string, Turno>): Mudanca[] {
  const t = turnos.get(chave(origem.pessoa, origem.data));
  if (!t) return [];
  const outro = turnos.get(chave(destino.pessoa, destino.data));
  return [
    { funcionarioId: origem.pessoa, data: origem.data, turno: outro ? paraEntrada(outro) : null },
    { funcionarioId: destino.pessoa, data: destino.data, turno: paraEntrada(t) },
  ];
}

type Arrasto = { origem: Celula; turno: Turno; x: number; y: number; inicioX: number; inicioY: number; ativo: boolean };

export function Grade({
  detalhe,
  dias,
  turnos,
  violacoesPorCelula,
  destaque,
  simular,
  aplicar,
  abrir,
}: {
  detalhe: EscalaDetalhe;
  dias: EscalaDetalhe["dias"];
  turnos: Map<string, Turno>;
  violacoesPorCelula: Map<string, Violacao[]>;
  destaque: Celula | null;
  simular: (m: Mudanca[]) => Promise<AlteracaoSimulada | null>;
  aplicar: (m: Mudanca[]) => Promise<void>;
  abrir: (c: Celula) => void;
}) {
  const [arrasto, setArrasto] = useState<Arrasto | null>(null);
  const [alvo, setAlvo] = useState<Celula | null>(null);
  const [previa, setPrevia] = useState<{ alvo: string; r: AlteracaoSimulada | null } | null>(null);
  const timer = useRef<ReturnType<typeof setTimeout> | null>(null);
  const alvoRef = useRef<Celula | null>(null);
  const ativoRef = useRef(false);
  const editavel = detalhe.editavel;
  const cores = new Map(detalhe.funcoes.map((f) => [f.id, f.cor]));
  const nomesFuncao = new Map(detalhe.funcoes.map((f) => [f.id, f.nome]));
  const semana = Math.floor(detalhe.dias.findIndex((d) => d.data === dias[0]?.data) / 7);

  // Enquanto arrasta, ouve o ponteiro na janela toda.
  useEffect(() => {
    if (!arrasto) return;
    const mover = (e: PointerEvent) => {
      if (!ativoRef.current && Math.hypot(e.clientX - arrasto.inicioX, e.clientY - arrasto.inicioY) > 6) ativoRef.current = true;
      const ativo = ativoRef.current;
      setArrasto((a) => (a ? { ...a, x: e.clientX, y: e.clientY, ativo } : a));
      const el = document.elementFromPoint(e.clientX, e.clientY)?.closest<HTMLElement>("[data-celula]");
      const novo = el ? { pessoa: Number(el.dataset.pessoa), data: el.dataset.data! } : null;
      const antigo = alvoRef.current;
      if (antigo?.pessoa === novo?.pessoa && antigo?.data === novo?.data) return;
      alvoRef.current = novo;
      setAlvo(novo);
      if (timer.current) clearTimeout(timer.current);
      if (novo && !(novo.pessoa === arrasto.origem.pessoa && novo.data === arrasto.origem.data)) {
        const k = chave(novo.pessoa, novo.data);
        timer.current = setTimeout(() => {
          simular(mudancasDoArrasto(arrasto.origem, novo, turnos)).then((r) => setPrevia({ alvo: k, r }));
        }, 120);
      }
    };
    const soltar = () => {
      if (timer.current) clearTimeout(timer.current);
      const a = arrasto;
      const destino = alvoRef.current;
      alvoRef.current = null;
      setArrasto(null);
      setPrevia(null);
      setAlvo(null);
      if (!ativoRef.current) {
        abrir(a.origem);
      } else if (destino && !(destino.pessoa === a.origem.pessoa && destino.data === a.origem.data)) {
        aplicar(mudancasDoArrasto(a.origem, destino, turnos));
      }
    };
    const cancelar = (e: KeyboardEvent) => {
      if (e.key !== "Escape") return;
      alvoRef.current = null;
      setArrasto(null);
      setAlvo(null);
      setPrevia(null);
    };
    window.addEventListener("pointermove", mover);
    window.addEventListener("pointerup", soltar, { once: true });
    window.addEventListener("keydown", cancelar);
    return () => {
      window.removeEventListener("pointermove", mover);
      window.removeEventListener("pointerup", soltar);
      window.removeEventListener("keydown", cancelar);
    };
    // O arrasto começa e termina aqui; as outras dependências são estáveis durante ele.
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [arrasto?.origem.pessoa, arrasto?.origem.data]);

  const previaDoAlvo = alvo && previa?.alvo === chave(alvo.pessoa, alvo.data) ? previa.r : null;
  const quebraria = previaDoAlvo?.novas.some((v) => v.gravidade === "BLOQUEIA");

  return (
    <div className="relative">
      <div className="rolagem-fina overflow-x-auto rounded-3xl border border-linha bg-cartao">
        <div className="grid min-w-[50rem] [--nome:8.5rem] sm:min-w-[60rem] sm:[--nome:14rem]" style={{ gridTemplateColumns: `var(--nome) repeat(${dias.length}, minmax(6.2rem, 1fr))` }}>
          {/* Cabeçalho dos dias */}
          <div className="sticky left-0 z-20 border-b border-linha bg-cartao p-3 text-xs text-tinta-3">pessoa · semana</div>
          {dias.map((d) => (
            <div
              key={d.data}
              className={`border-b border-l border-linha p-3 ${d.feriado ? "bg-alerta-suave/50" : ehDomingo(d.data) ? "bg-folga-suave/35" : ""}`}
            >
              <p className={`text-[11px] font-semibold uppercase tracking-wider ${ehDomingo(d.data) ? "text-folga" : "text-tinta-3"}`}>{semanaCurta(d.data)}</p>
              <p className="font-serif text-2xl leading-none">{diaMes(d.data)}</p>
              {d.feriado && <p className="mt-1 truncate text-[10px] font-medium text-alerta" title={d.feriado}>feriado · {d.feriado}</p>}
            </div>
          ))}

          {detalhe.pessoas.map((p) => {
            const minutos = p.minutosPorSemana[semana] ?? 0;
            const cheio = Math.min(1, minutos / Math.max(1, p.cargaEfetivaMin));
            return (
              <div key={p.id} className="contents">
                <div className="sticky left-0 z-10 flex items-center gap-3 border-b border-linha bg-cartao px-2.5 py-2 sm:px-3">
                  <span className="hidden size-8 shrink-0 place-items-center rounded-full bg-papel-2 text-[11px] font-semibold text-tinta-2 sm:grid">{iniciais(p.nome)}</span>
                  <div className="min-w-0 flex-1">
                    <p className="truncate text-sm font-medium" title={p.nome}>
                      {p.nome}
                    </p>
                    <div className="mt-1 flex items-center gap-2">
                      <div className="h-1 flex-1 overflow-hidden rounded-full bg-papel-2" title={`${horas(minutos)} de ${horas(p.cargaEfetivaMin)} nesta semana`}>
                        <motion.div
                          className={`h-full rounded-full ${minutos > p.cargaEfetivaMin ? "bg-perigo" : "bg-tinta"}`}
                          animate={{ width: `${cheio * 100}%` }}
                          transition={{ type: "spring", stiffness: 200, damping: 26 }}
                        />
                      </div>
                      <span className="font-mono text-[10px] text-tinta-3">
                        {horas(minutos)}/{horas(p.cargaEfetivaMin)}
                      </span>
                    </div>
                    <div className="mt-0.5 flex gap-1 text-[10px] text-tinta-3">
                      {p.aprendiz && <span className="rounded bg-azul/10 px-1 text-azul">aprendiz</span>}
                      {p.menorDeIdade && <span className="rounded bg-azul/10 px-1 text-azul">menor</span>}
                      <span>{p.domingos} dom.</span>
                    </div>
                  </div>
                </div>
                {dias.map((d) => {
                  const k = chave(p.id, d.data);
                  const t = turnos.get(k);
                  const vs = violacoesPorCelula.get(k) ?? [];
                  const bloqueio = vs.some((v) => v.gravidade === "BLOQUEIA");
                  const ausencia = p.ausencias.find((a) => a.inicio <= d.data && a.fim >= d.data);
                  const ehAlvo = alvo?.pessoa === p.id && alvo?.data === d.data && arrasto?.ativo;
                  const ehOrigem = arrasto?.ativo && arrasto.origem.pessoa === p.id && arrasto.origem.data === d.data;
                  const destacada = destaque?.pessoa === p.id && destaque?.data === d.data;
                  return (
                    <div
                      key={k}
                      data-celula
                      data-pessoa={p.id}
                      data-data={d.data}
                      className={`relative border-b border-l border-linha p-1.5 transition-colors ${ehAlvo ? (previaDoAlvo ? (quebraria ? "bg-perigo-suave" : "bg-ok-suave") : "bg-papel-2") : ""}`}
                    >
                      {destacada && (
                        <motion.span
                          className="pointer-events-none absolute inset-1 rounded-xl ring-4 ring-folga"
                          initial={{ opacity: 1 }}
                          animate={{ opacity: [1, 0.2, 1, 0.2, 1, 0] }}
                          transition={{ duration: 2.2 }}
                        />
                      )}
                      {t ? (
                        <motion.button
                          type="button"
                          onPointerDown={(e) => {
                            if (!editavel) return;
                            e.preventDefault();
                            ativoRef.current = false;
                            setArrasto({ origem: { pessoa: p.id, data: d.data }, turno: t, x: e.clientX, y: e.clientY, inicioX: e.clientX, inicioY: e.clientY, ativo: false });
                          }}
                          onClick={() => !editavel && abrir({ pessoa: p.id, data: d.data })}
                          onKeyDown={(e) => e.key === "Enter" && editavel && abrir({ pessoa: p.id, data: d.data })}
                          style={{ borderLeftColor: cores.get(t.funcaoId) ?? "#15171c", touchAction: editavel ? "none" : undefined }}
                          className={`group relative flex h-full min-h-14 w-full flex-col justify-center rounded-xl border-l-4 bg-tinta px-2.5 py-1.5 text-left text-papel shadow-sm transition ${
                            editavel ? "cursor-grab active:cursor-grabbing hover:-translate-y-px hover:shadow-md" : "cursor-pointer"
                          } ${ehOrigem ? "opacity-30" : ""} ${bloqueio ? "ring-2 ring-perigo ring-offset-1 ring-offset-cartao" : ""}`}
                          title={vs.map((v) => v.mensagem).join("\n") || undefined}
                        >
                          <span className="whitespace-nowrap font-mono text-[11px] font-medium leading-tight tracking-tight">
                            {t.inicio}–{t.fim}
                          </span>
                          <span className="mt-0.5 flex items-center gap-1 text-[10px] text-papel/60">
                            <span className="truncate">{nomesFuncao.get(t.funcaoId)}</span>
                            {t.noturnoMin > 0 && <IconeLua className="size-3 shrink-0 text-folga-2" />}
                          </span>
                          {vs.length > 0 && (
                            <span className={`absolute right-1.5 top-1.5 size-2 rounded-full ${bloqueio ? "bg-perigo" : "bg-alerta"}`} aria-label={`${vs.length} aviso(s)`} />
                          )}
                        </motion.button>
                      ) : ausencia ? (
                        <div className="hachura-cinza grid h-full min-h-14 place-items-center rounded-xl text-[10px] font-medium text-tinta-3">{ausencia.rotulo}</div>
                      ) : (
                        <button
                          type="button"
                          onClick={() => editavel && abrir({ pessoa: p.id, data: d.data })}
                          disabled={!editavel}
                          className={`hachura group grid h-full min-h-14 w-full place-items-center rounded-xl text-[11px] font-semibold text-folga/80 transition ${editavel ? "hover:text-folga hover:ring-1 hover:ring-folga/40" : ""} ${bloqueio ? "ring-2 ring-perigo" : ""}`}
                          title={vs.map((v) => v.mensagem).join("\n") || undefined}
                        >
                          <span className={editavel ? "group-hover:hidden" : ""}>folga</span>
                          {editavel && <span className="hidden text-tinta-2 group-hover:inline">+ turno</span>}
                        </button>
                      )}
                    </div>
                  );
                })}
              </div>
            );
          })}
        </div>
      </div>

      {/* O turno "na mão" enquanto arrasta, e o resumo do que aconteceria */}
      <AnimatePresence>
        {arrasto?.ativo && (
          <motion.div
            className="pointer-events-none fixed z-[60]"
            style={{ left: arrasto.x, top: arrasto.y }}
            initial={{ scale: 0.9, opacity: 0 }}
            animate={{ scale: 1, opacity: 1 }}
            exit={{ scale: 0.9, opacity: 0 }}
          >
            <div
              className="-translate-x-1/2 -translate-y-1/2 rotate-[-3deg] rounded-xl border-l-4 bg-tinta px-3 py-2 text-papel shadow-2xl"
              style={{ borderLeftColor: cores.get(arrasto.turno.funcaoId) }}
            >
              <p className="font-mono text-sm">
                {arrasto.turno.inicio}–{arrasto.turno.fim}
              </p>
            </div>
            {previaDoAlvo && (
              <div className="mt-3 w-72 -translate-x-1/2 rounded-2xl border border-linha bg-cartao p-3 text-xs text-tinta shadow-2xl">
                {previaDoAlvo.novas.length === 0 ? (
                  <p className="font-semibold text-ok">✓ Pode soltar: nenhuma regra nova quebrada.</p>
                ) : (
                  <ul className="space-y-1">
                    {previaDoAlvo.novas.slice(0, 4).map((v, i) => (
                      <li key={i} className={v.gravidade === "BLOQUEIA" ? "text-perigo" : "text-alerta"}>
                        <b>{v.titulo}:</b> {v.mensagem}
                      </li>
                    ))}
                  </ul>
                )}
                <p className="mt-2 font-mono text-[11px] text-tinta-3">
                  cobertura {previaDoAlvo.coberturaAntes.toFixed(1)}% → <b className="text-tinta">{previaDoAlvo.coberturaDepois.toFixed(1)}%</b>
                  {previaDoAlvo.resolvidas > 0 && ` · resolve ${previaDoAlvo.resolvidas}`}
                </p>
              </div>
            )}
          </motion.div>
        )}
      </AnimatePresence>
    </div>
  );
}
