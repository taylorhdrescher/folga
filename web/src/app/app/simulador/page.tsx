"use client";

import { AnimatePresence, motion } from "motion/react";
import { useState } from "react";
import { IconeVarinha } from "@/components/icones";
import { Botao, Cartao, Titulo, useAviso, Vazio } from "@/components/ui";
import { ApiError, post } from "@/lib/api";
import { dataBr, horas, horasSemana, pct, reais, reaisInteiros } from "@/lib/format";
import { useEhDono } from "@/lib/sessao";
import type { Cenario, Simulacao } from "@/lib/types";

/*
 * O mesmo time, a mesma cobertura, três leis: 44 h (até 15/12/2026), 42 h
 * (desde 16/12/2026) e 40 h (16/12/2027). O Folga gera a escala de verdade
 * para cada uma e mostra o que muda: buracos, hora extra e quanto custa
 * fechar a conta contratando.
 */

function Barra({ c, maior }: { c: Cenario; maior: number }) {
  const partes = [
    { v: c.folhaMensalCentavos, cor: "bg-tinta", r: "folha" },
    { v: c.adicionaisMensaisCentavos, cor: "bg-alerta", r: "adicionais" },
    { v: c.contratacaoMensalCentavos, cor: "bg-folga", r: "contratar" },
  ];
  return (
    <div className="flex h-4 overflow-hidden rounded-full bg-papel-2">
      {partes.map((p, i) => (
        <motion.span
          key={p.r}
          className={p.cor}
          title={`${p.r}: ${reais(p.v)}`}
          initial={{ width: 0 }}
          animate={{ width: `${(p.v / maior) * 100}%` }}
          transition={{ delay: 0.1 * i, type: "spring", stiffness: 90, damping: 20 }}
        />
      ))}
    </div>
  );
}

function Carregando() {
  return (
    <div className="grid place-items-center gap-5 rounded-3xl border border-linha bg-cartao py-16">
      <div className="grid grid-cols-7 gap-1.5">
        {Array.from({ length: 21 }, (_, i) => (
          <motion.span
            key={i}
            className="size-5 rounded-md bg-tinta"
            animate={{ opacity: [0.15, 1, 0.15], backgroundColor: ["#15171c", i % 7 > 4 ? "#ff4f1f" : "#15171c", "#15171c"] }}
            transition={{ duration: 1.4, repeat: Infinity, delay: (i % 7) * 0.08 + Math.floor(i / 7) * 0.2 }}
          />
        ))}
      </div>
      <p className="text-sm text-tinta-2">Gerando três escalas de 4 semanas (44 h, 42 h e 40 h)…</p>
    </div>
  );
}

export default function SimuladorPagina() {
  const dono = useEhDono();
  const avisar = useAviso();
  const [r, setR] = useState<Simulacao | null>(null);
  const [rodando, setRodando] = useState(false);

  async function rodar() {
    setRodando(true);
    try {
      setR(await post<Simulacao>("/api/simulacoes/transicao", {}));
    } catch (e) {
      avisar(e instanceof ApiError ? e.message : "Não deu para simular.", "erro");
    } finally {
      setRodando(false);
    }
  }

  if (!dono) return <Vazio titulo="Só o dono vê custos">O simulador mostra a folha de pagamento; por isso só o dono da conta tem acesso.</Vazio>;

  const base = r?.cenarios[0];
  const maior = r ? Math.max(...r.cenarios.map((c) => c.totalMensalCentavos)) : 1;

  return (
    <div>
      <Titulo sobre="EC 141/2026" titulo="Custos e a jornada de 40 h">
        <Botao variante="tinta" onClick={rodar} carregando={rodando}>
          <IconeVarinha className="size-4" /> {r ? "Simular de novo" : "Simular agora"}
        </Botao>
      </Titulo>
      <p className="-mt-3 mb-6 max-w-2xl text-sm text-tinta-2">
        Mesma equipe, mesmos salários, mesma necessidade de gente. O Folga monta a escala de 4 semanas três vezes, uma para cada teto da lei, e mostra o que muda. Salário não pode
        ser reduzido: o que falta vira hora extra ou contratação.
      </p>

      <AnimatePresence mode="wait">
        {rodando ? (
          <motion.div key="c" initial={{ opacity: 0 }} animate={{ opacity: 1 }} exit={{ opacity: 0 }}>
            <Carregando />
          </motion.div>
        ) : !r ? (
          <motion.div key="v" initial={{ opacity: 0 }} animate={{ opacity: 1 }} exit={{ opacity: 0 }}>
            <Cartao className="pauta p-10 text-center">
              <p className="font-serif text-4xl">44 → 42 → 40</p>
              <p className="mx-auto mt-2 max-w-md text-sm text-tinta-2">Leva alguns segundos. Usa a equipe ativa, os turnos e a cobertura que você cadastrou.</p>
              <Botao variante="primario" className="mt-6" onClick={rodar}>
                Simular agora
              </Botao>
            </Cartao>
          </motion.div>
        ) : (
          <motion.div key="r" initial={{ opacity: 0, y: 8 }} animate={{ opacity: 1, y: 0 }} className="space-y-4">
            <div className="grid gap-3 lg:grid-cols-3">
              {r.cenarios.map((c, i) => {
                const delta = base ? c.totalMensalCentavos - base.totalMensalCentavos : 0;
                return (
                  <motion.div key={c.regime.tetoHoras} initial={{ opacity: 0, y: 12 }} animate={{ opacity: 1, y: 0 }} transition={{ delay: i * 0.08 }}>
                    <Cartao className={`h-full p-5 ${i === 2 ? "bg-noite text-papel" : ""}`}>
                      <p className={`text-xs uppercase tracking-[0.18em] ${i === 2 ? "text-papel/50" : "text-tinta-3"}`}>desde {dataBr(c.regime.desde)}</p>
                      <p className="mt-1 font-serif text-6xl leading-none">
                        {c.regime.tetoHoras} <span className={i === 2 ? "text-folga" : "text-tinta-3"}>h</span>
                      </p>
                      <p className={`text-xs ${i === 2 ? "text-papel/60" : "text-tinta-3"}`}>
                        {c.regime.folgasSemanais} folga(s) por semana · divisor {c.regime.tetoHoras * 5}
                      </p>

                      <dl className="mt-5 space-y-2.5 text-sm">
                        {[
                          ["Cobertura", pct(c.coberturaPercentual, 1)],
                          ["Buraco por semana", c.buracoSemanalMin ? horas(c.buracoSemanalMin) : "nenhum"],
                          ["Hora extra no período", c.horasExtrasMin ? horas(c.horasExtrasMin) : "nenhuma"],
                          ["Horas da equipe × necessárias", `${horasSemana(c.capacidadeSemanalMin)} × ${horasSemana(c.necessidadeSemanalMin)}`],
                          ["Valor-hora médio", reais(c.valorHoraMedioCentavos)],
                        ].map(([k, v]) => (
                          <div key={k} className={`flex justify-between gap-3 border-b pb-2 ${i === 2 ? "border-papel/10" : "border-linha"}`}>
                            <dt className={i === 2 ? "text-papel/60" : "text-tinta-2"}>{k}</dt>
                            <dd className="whitespace-nowrap text-right font-mono">{v}</dd>
                          </div>
                        ))}
                      </dl>

                      <p className={`mt-5 text-xs ${i === 2 ? "text-papel/60" : "text-tinta-3"}`}>custo mensal estimado</p>
                      <p className="font-mono text-3xl font-semibold">{reaisInteiros(c.totalMensalCentavos)}</p>
                      {i > 0 && (
                        <p className={`font-mono text-sm ${delta > 0 ? "text-folga" : "text-ok"}`}>
                          {delta >= 0 ? "+" : "−"}
                          {reaisInteiros(Math.abs(delta))} vs 44 h
                        </p>
                      )}
                      {c.bloqueios > 0 && <p className="mt-2 text-xs text-perigo">{c.bloqueios} problema(s) que a lei não permite nessa escala.</p>}
                    </Cartao>
                  </motion.div>
                );
              })}
            </div>

            <Cartao className="p-5">
              <div className="mb-4 flex flex-wrap items-center justify-between gap-3">
                <p className="font-serif text-2xl">Para onde vai o dinheiro</p>
                <div className="flex gap-4 text-[11px] text-tinta-3">
                  <span className="inline-flex items-center gap-1.5">
                    <span className="size-2.5 rounded-sm bg-tinta" /> folha
                  </span>
                  <span className="inline-flex items-center gap-1.5">
                    <span className="size-2.5 rounded-sm bg-alerta" /> extra, noturno, feriado
                  </span>
                  <span className="inline-flex items-center gap-1.5">
                    <span className="size-2.5 rounded-sm bg-folga" /> contratar
                  </span>
                </div>
              </div>
              <div className="space-y-3">
                {r.cenarios.map((c) => (
                  <div key={c.regime.tetoHoras} className="grid grid-cols-[3rem_1fr_7rem] items-center gap-3">
                    <span className="font-mono text-sm">{c.regime.tetoHoras} h</span>
                    <Barra c={c} maior={maior} />
                    <span className="text-right font-mono text-sm">{reaisInteiros(c.totalMensalCentavos)}</span>
                  </div>
                ))}
              </div>
            </Cartao>

            {r.cenarios.some((c) => c.sugestoes.length) && (
              <Cartao className="p-5">
                <p className="mb-3 font-serif text-2xl">Quem contratar em cada cenário</p>
                <div className="grid gap-3 md:grid-cols-3">
                  {r.cenarios.map((c) => (
                    <div key={c.regime.tetoHoras}>
                      <p className="mb-2 font-mono text-xs text-tinta-3">{c.regime.tetoHoras} h</p>
                      {c.sugestoes.length === 0 ? (
                        <p className="text-sm text-tinta-2">Ninguém: a equipe dá conta.</p>
                      ) : (
                        <ul className="space-y-1.5">
                          {c.sugestoes.map((s, i) => (
                            <li key={i} className="rounded-2xl bg-papel-2 p-3 text-sm">
                              <b>{horasSemana(s.cargaSemanalMin)}</b> no(a) {s.funcao}
                              <span className="block text-xs text-tinta-3">
                                fecha {s.percentual}% do buraco · {reais(s.salarioEstimadoCentavos)}/mês
                              </span>
                            </li>
                          ))}
                        </ul>
                      )}
                    </div>
                  ))}
                </div>
              </Cartao>
            )}

            <p className="text-xs text-tinta-3">{r.aviso}</p>
          </motion.div>
        )}
      </AnimatePresence>
    </div>
  );
}
