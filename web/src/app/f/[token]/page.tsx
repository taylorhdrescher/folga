"use client";

import { AnimatePresence, motion } from "motion/react";
import { useParams } from "next/navigation";
import { useEffect, useRef, useState } from "react";
import { AntesDepois } from "@/components/antes-depois";
import { IconeCalendario, IconeLua, IconeTroca } from "@/components/icones";
import { Marca } from "@/components/logo";
import { Botao, Esqueleto, estiloCampo, Modal, useAviso } from "@/components/ui";
import { ApiError, post } from "@/lib/api";
import { diaCompleto, diaMes, ehDomingo, horas, horasSemana, primeiroNome, quando, semanaCurta, somarDias } from "@/lib/format";
import { STATUS_TROCA } from "@/lib/rotulos";
import type { AnaliseTroca, Portal, Troca } from "@/lib/types";
import { useApi } from "@/lib/use-api";

/*
 * O que o funcionário vê pelo link pessoal: sem login, sem salário.
 * Pensado para o celular: a próxima folga em destaque, a escala dia a dia,
 * pedir troca com um colega e pôr os turnos na agenda do telefone.
 */

const msg = (e: unknown) => (e instanceof ApiError ? e.message : "Algo deu errado.");

const minDe = (t: string) => Number(t.slice(0, 2)) * 60 + Number(t.slice(3));

/** Colegas cujo turno cruza com o meu nesse dia (não todo mundo que trabalha). */
function juntos(d: Portal["dias"][number]) {
  if (!d.turno) return [];
  const [ini, fim] = [minDe(d.turno.inicio), minDe(d.turno.fim) || 1440];
  return d.colegas.filter((c) => minDe(c.inicio) < fim && (minDe(c.fim) || 1440) > ini).map((c) => c.nome);
}

function diasAte(hoje: string, alvo: string) {
  return Math.round((Date.parse(`${alvo}T12:00:00`) - Date.parse(`${hoje}T12:00:00`)) / 86_400_000);
}

function PedirTroca({ portal, token, meuId, enviado }: { portal: Portal; token: string; meuId: number; enviado: () => void }) {
  const [passo, setPasso] = useState<1 | 2 | 3>(1);
  const [datas, setDatas] = useState<string[]>([]);
  const [colega, setColega] = useState<number | null>(null);
  const [mensagem, setMensagem] = useState("");
  const [analise, setAnalise] = useState<AnaliseTroca | null>(null);
  const [erro, setErro] = useState<string | null>(null);
  const [ocupado, setOcupado] = useState(false);
  const futuros = portal.dias.filter((d) => d.data > portal.hoje);
  const proposta = () => ({ colegaId: colega, datas: [...datas].sort(), mensagem: mensagem.trim() || null });

  async function conferir(id: number) {
    setColega(id);
    setPasso(3);
    setAnalise(null);
    setErro(null);
    try {
      setAnalise(await post<AnaliseTroca>(`/api/publico/f/${token}/trocas/simular`, { ...proposta(), colegaId: id }));
    } catch (e) {
      setErro(msg(e));
    }
  }

  async function enviar() {
    setOcupado(true);
    try {
      await post<Troca>(`/api/publico/f/${token}/trocas`, proposta());
      enviado();
    } catch (e) {
      setErro(msg(e));
    } finally {
      setOcupado(false);
    }
  }

  return (
    <div>
      <ol className="mb-5 flex gap-1.5" aria-label="Passos">
        {[1, 2, 3].map((n) => (
          <li key={n} className={`h-1 flex-1 rounded-full transition-colors ${n <= passo ? "bg-folga" : "bg-papel-2"}`} />
        ))}
      </ol>
      <AnimatePresence mode="wait" initial={false}>
        {passo === 1 && (
          <motion.div key="1" initial={{ opacity: 0, x: 20 }} animate={{ opacity: 1, x: 0 }} exit={{ opacity: 0, x: -20 }}>
            <p className="mb-3 text-sm text-tinta-2">Quais dias? (até 2, ex.: trocar um turno por uma folga)</p>
            <div className="grid grid-cols-4 gap-1.5 sm:grid-cols-7">
              {futuros.map((d) => {
                const sim = datas.includes(d.data);
                return (
                  <button
                    key={d.data}
                    type="button"
                    aria-pressed={sim}
                    disabled={!sim && datas.length >= 2}
                    onClick={() => setDatas((l) => (sim ? l.filter((x) => x !== d.data) : [...l, d.data]))}
                    className={`rounded-2xl border p-2 text-left transition disabled:opacity-35 ${sim ? "border-folga bg-folga text-white" : d.turno ? "border-linha bg-cartao" : "hachura border-folga/30"}`}
                  >
                    <span className={`block text-[10px] font-semibold uppercase ${sim ? "text-white/80" : ehDomingo(d.data) ? "text-folga" : "text-tinta-3"}`}>{semanaCurta(d.data)}</span>
                    <span className="block font-serif text-xl leading-none">{diaMes(d.data)}</span>
                    <span className={`mt-1 block truncate font-mono text-[10px] ${sim ? "text-white/90" : d.turno ? "text-tinta-2" : "text-folga"}`}>{d.turno ? d.turno.inicio : "folga"}</span>
                  </button>
                );
              })}
            </div>
            <div className="mt-5 flex justify-end">
              <Botao variante="tinta" disabled={datas.length === 0} onClick={() => setPasso(2)}>
                Escolher colega
              </Botao>
            </div>
          </motion.div>
        )}
        {passo === 2 && (
          <motion.div key="2" initial={{ opacity: 0, x: 20 }} animate={{ opacity: 1, x: 0 }} exit={{ opacity: 0, x: -20 }}>
            <p className="mb-3 text-sm text-tinta-2">Com quem? Só aparece quem faz uma função igual à sua.</p>
            <ul className="space-y-1.5">
              {[...portal.colegas]
                // Primeiro quem está de folga nos dias escolhidos: é quem pode cobrir.
                .map((c) => ({ c, nesses: datas.map((d) => portal.dias.find((x) => x.data === d)?.colegas.find((k) => k.id === c.id)) }))
                .sort((a, b) => a.nesses.filter(Boolean).length - b.nesses.filter(Boolean).length)
                .map(({ c, nesses }) => {
                return (
                  <li key={c.id}>
                    <button type="button" onClick={() => conferir(c.id)} className="flex w-full items-center gap-3 rounded-2xl border border-linha bg-cartao p-3 text-left hover:bg-papel-2">
                      <span className="grid size-9 place-items-center rounded-full bg-papel-2 text-xs font-semibold">{c.nome.slice(0, 2).toUpperCase()}</span>
                      <span className="min-w-0 flex-1">
                        <span className="block font-medium">{c.nome}</span>
                        <span className="block truncate text-xs text-tinta-3">
                          {datas.map((d, i) => `${diaMes(d)}: ${nesses[i] ? `${nesses[i]!.inicio}–${nesses[i]!.fim}` : "folga"}`).join(" · ")}
                        </span>
                      </span>
                    </button>
                  </li>
                );
              })}
            </ul>
            <div className="mt-5 flex justify-start">
              <Botao variante="fantasma" onClick={() => setPasso(1)}>
                Voltar
              </Botao>
            </div>
          </motion.div>
        )}
        {passo === 3 && (
          <motion.div key="3" initial={{ opacity: 0, x: 20 }} animate={{ opacity: 1, x: 0 }} exit={{ opacity: 0, x: -20 }} className="space-y-4">
            {erro ? (
              <p className="rounded-2xl bg-perigo-suave p-3 text-sm text-perigo">{erro}</p>
            ) : !analise ? (
              <div className="space-y-2">
                <Esqueleto className="h-24" />
                <p className="text-center text-xs text-tinta-3">Conferindo as regras da CLT para vocês dois…</p>
              </div>
            ) : (
              <>
                <AntesDepois
                  datas={[...datas].sort()}
                  pessoas={[{ id: meuId, nome: portal.nome }, portal.colegas.find((c) => c.id === colega)!]}
                  antes={analise.antes}
                  depois={analise.depois}
                />
                {analise.possivel ? (
                  <>
                    <p className="rounded-2xl bg-ok-suave p-3 text-sm font-medium text-ok">✓ A troca não quebra nenhuma regra.</p>
                    <input className={estiloCampo} maxLength={200} value={mensagem} onChange={(e) => setMensagem(e.target.value)} placeholder="Mensagem para o colega (opcional)" />
                  </>
                ) : (
                  <ul className="space-y-1 rounded-2xl bg-perigo-suave p-3 text-sm text-perigo">
                    {analise.problemas.map((p) => (
                      <li key={p}>{p}</li>
                    ))}
                  </ul>
                )}
              </>
            )}
            <div className="flex justify-between gap-2">
              <Botao variante="fantasma" onClick={() => setPasso(2)}>
                Voltar
              </Botao>
              {analise?.possivel && (
                <Botao variante="primario" onClick={enviar} carregando={ocupado}>
                  Pedir troca
                </Botao>
              )}
            </div>
          </motion.div>
        )}
      </AnimatePresence>
    </div>
  );
}

export default function PortalPagina() {
  const { token } = useParams<{ token: string }>();
  const avisar = useAviso();
  const { dados: p, erro, recarregar } = useApi<Portal>(`/api/publico/f/${token}`, 60_000);
  const [pedindo, setPedindo] = useState(false);
  const [ocupado, setOcupado] = useState<number | null>(null);
  const hojeRef = useRef<HTMLLIElement>(null);
  const rolou = useRef(false);

  useEffect(() => {
    if (p && !rolou.current) {
      rolou.current = true;
      hojeRef.current?.scrollIntoView({ block: "center" });
    }
  }, [p]);

  async function responder(t: Troca, acao: "aceitar" | "recusar" | "cancelar") {
    setOcupado(t.id);
    try {
      await post(`/api/publico/f/${token}/trocas/${t.id}/${acao}`);
      avisar(acao === "aceitar" ? "Aceita! Agora falta a gerência aprovar." : acao === "recusar" ? "Recusada." : "Pedido cancelado.");
      recarregar();
    } catch (e) {
      avisar(msg(e), "erro");
    } finally {
      setOcupado(null);
    }
  }

  if (erro) {
    return (
      <main className="grid min-h-dvh place-items-center p-6 text-center">
        <div>
          <Marca className="mx-auto h-4" />
          <p className="mt-6 font-serif text-4xl">Link inválido</p>
          <p className="mx-auto mt-2 max-w-xs text-sm text-tinta-2">
            {erro.status === 404 ? "Este link não existe mais. Peça um novo para a gerência." : erro.message}
          </p>
        </div>
      </main>
    );
  }

  if (!p) {
    return (
      <main className="mx-auto max-w-md space-y-3 p-4">
        <Esqueleto className="h-48" />
        <Esqueleto className="h-20" />
        <Esqueleto className="h-80" />
      </main>
    );
  }

  const hoje = p.dias.find((d) => d.data === p.hoje);
  const ate = p.proximaFolga ? diasAte(p.hoje, p.proximaFolga) : null;
  const meuId = p.id;
  const paraMim = p.trocas.filter((t) => t.status === "PENDENTE_COLEGA" && t.colega.id === meuId);
  const meus = p.trocas.filter((t) => !paraMim.includes(t));
  const segunda = (() => {
    const d = new Date(`${p.hoje}T12:00:00`);
    return somarDias(p.hoje, -((d.getDay() + 6) % 7));
  })();

  return (
    <main className="mx-auto min-h-dvh max-w-md px-4 pb-28 pt-5">
      <header className="mb-4 flex items-center justify-between">
        <div>
          <p className="text-xs text-tinta-3">{p.empresa}</p>
          <p className="font-serif text-3xl leading-none">Oi, {primeiroNome(p.nome)}.</p>
        </div>
        <Marca className="h-3" />
      </header>

      {/* Destaque: a próxima folga */}
      <motion.section
        initial={{ opacity: 0, y: 12 }}
        animate={{ opacity: 1, y: 0 }}
        className="relative overflow-hidden rounded-[2rem] bg-noite p-6 text-papel"
      >
        <div className="hachura pointer-events-none absolute -right-10 -top-10 size-40 rotate-12 rounded-3xl opacity-30" aria-hidden />
        <p className="text-xs uppercase tracking-[0.18em] text-papel/50">{hoje?.turno ? "hoje você trabalha" : "hoje"}</p>
        {hoje?.turno ? (
          <p className="mt-1 font-mono text-3xl">
            {hoje.turno.inicio}–{hoje.turno.fim}
            <span className="ml-2 text-sm text-papel/50">{hoje.funcao}</span>
          </p>
        ) : (
          <p className="mt-1 font-serif text-4xl text-folga">é folga!</p>
        )}
        <div className="mt-6 border-t border-papel/10 pt-4">
          <p className="text-xs text-papel/50">próxima folga</p>
          {p.proximaFolga && ate !== null ? (
            <p className="font-serif text-5xl leading-none">
              {ate === 0 ? "hoje" : ate === 1 ? "amanhã" : `em ${ate} dias`}
              <span className="mt-1 block font-sans text-sm text-papel/60">{diaCompleto(p.proximaFolga)}</span>
            </p>
          ) : (
            <p className="text-sm text-papel/70">Ainda não há escala publicada para os próximos dias.</p>
          )}
        </div>
      </motion.section>

      <section className="mt-3 grid grid-cols-2 gap-3">
        <div className="rounded-3xl border border-linha bg-cartao p-4">
          <p className="text-xs text-tinta-3">nesta semana</p>
          <p className="font-mono text-xl font-semibold">{horas(p.minutosNaSemana)}</p>
          <div className="mt-2 h-1.5 overflow-hidden rounded-full bg-papel-2">
            <motion.div className="h-full rounded-full bg-tinta" initial={{ width: 0 }} animate={{ width: `${Math.min(100, (p.minutosNaSemana / p.cargaSemanalMin) * 100)}%` }} />
          </div>
          <p className="mt-1 text-[11px] text-tinta-3">de {horasSemana(p.cargaSemanalMin)} do contrato</p>
        </div>
        <div className="rounded-3xl border border-linha bg-cartao p-4">
          <p className="text-xs text-tinta-3">domingos livres</p>
          <p className="font-serif text-4xl leading-none text-folga">{p.domingosLivres}</p>
          <p className="mt-1 text-[11px] text-tinta-3">na escala publicada</p>
        </div>
      </section>

      {/* Trocas que precisam da minha resposta */}
      {paraMim.map((t) => (
        <motion.section key={t.id} initial={{ opacity: 0, scale: 0.97 }} animate={{ opacity: 1, scale: 1 }} className="mt-3 rounded-3xl border-2 border-folga bg-cartao p-5">
          <p className="text-xs font-semibold uppercase tracking-wider text-folga">pedido de troca</p>
          <p className="mt-1 font-medium">{t.solicitante.nome} quer trocar com você</p>
          {t.mensagem && <p className="mt-2 rounded-2xl rounded-tl-sm bg-papel-2 px-3 py-2 text-sm italic">“{t.mensagem}”</p>}
          <div className="mt-4">
            <AntesDepois datas={t.datas} pessoas={[t.solicitante, t.colega]} antes={t.antes} depois={t.depois} />
          </div>
          <div className="mt-4 grid grid-cols-2 gap-2">
            <Botao variante="secundario" disabled={ocupado === t.id} onClick={() => responder(t, "recusar")}>
              Recusar
            </Botao>
            <Botao variante="primario" carregando={ocupado === t.id} onClick={() => responder(t, "aceitar")}>
              Aceitar
            </Botao>
          </div>
        </motion.section>
      ))}

      {/* A escala, dia a dia */}
      <section className="mt-6">
        <div className="mb-2 flex items-end justify-between">
          <p className="font-serif text-3xl">Sua escala</p>
          {p.versaoPublicada && <p className="text-[11px] text-tinta-3">atualizada {quando(p.versaoPublicada)}</p>}
        </div>
        {p.dias.length === 0 ? (
          <p className="rounded-3xl border border-dashed border-linha-forte p-6 text-center text-sm text-tinta-2">A gerência ainda não publicou a escala.</p>
        ) : (
          <ul className="space-y-1.5">
            {p.dias
              .filter((d) => d.data >= segunda)
              .map((d) => {
                const passado = d.data < p.hoje;
                const ehHoje = d.data === p.hoje;
                return (
                  <li
                    key={d.data}
                    ref={ehHoje ? hojeRef : undefined}
                    className={`flex items-center gap-3 rounded-2xl p-2.5 pr-3 ${ehHoje ? "bg-cartao ring-2 ring-tinta" : "bg-cartao/70"} ${passado ? "opacity-45" : ""} ${
                      d.data !== segunda && new Date(`${d.data}T12:00:00`).getDay() === 1 ? "mt-4" : ""
                    }`}
                  >
                    <div className={`w-12 shrink-0 rounded-xl py-1 text-center ${ehDomingo(d.data) ? "text-folga" : ""}`}>
                      <p className="text-[10px] font-semibold uppercase">{semanaCurta(d.data)}</p>
                      <p className="font-serif text-2xl leading-none">{diaMes(d.data).split("/")[0]}</p>
                    </div>
                    {d.turno ? (
                      <div className="min-w-0 flex-1">
                        <p className="flex items-center gap-1.5 font-mono text-base">
                          {d.turno.inicio}–{d.turno.fim}
                          {d.turno.noturnoMin > 0 && <IconeLua className="size-3.5 text-azul" />}
                        </p>
                        <p className="truncate text-xs text-tinta-3">
                          {d.funcao}
                          {d.turno.intervaloInicio && ` · intervalo ${d.turno.intervaloInicio}`}
                          {juntos(d).length > 0 && ` · com ${juntos(d).join(", ")}`}
                        </p>
                      </div>
                    ) : (
                      <div className="hachura flex-1 rounded-xl px-3 py-2.5 text-sm font-semibold text-folga">folga</div>
                    )}
                    {d.feriado && <span className="shrink-0 rounded-full bg-alerta-suave px-2 py-0.5 text-[10px] text-alerta">{d.feriado}</span>}
                    {ehHoje && <span className="shrink-0 rounded-full bg-tinta px-2 py-0.5 text-[10px] text-papel">hoje</span>}
                  </li>
                );
              })}
          </ul>
        )}
      </section>

      {/* Minhas trocas */}
      {meus.length > 0 && (
        <section className="mt-8">
          <p className="mb-2 font-serif text-2xl">Trocas</p>
          <ul className="space-y-2">
            {meus.map((t) => {
              const souEu = t.solicitante.id === meuId;
              const outro = souEu ? t.colega : t.solicitante;
              return (
                <li key={t.id} className="rounded-2xl border border-linha bg-cartao p-3">
                  <div className="flex items-center justify-between gap-2">
                    <p className="text-sm">
                      {souEu ? "Você pediu para" : `${primeiroNome(outro.nome)} trocou com`} {souEu ? primeiroNome(outro.nome) : "você"} ·{" "}
                      <span className="font-mono text-xs">{t.datas.map(diaMes).join(", ")}</span>
                    </p>
                    <span className={`shrink-0 rounded-full px-2 py-0.5 text-[11px] font-semibold ${STATUS_TROCA[t.status]}`}>{t.statusRotulo}</span>
                  </div>
                  {t.motivoRecusa && <p className="mt-1 text-xs text-perigo">Motivo: {t.motivoRecusa}</p>}
                  {souEu && (t.status === "PENDENTE_COLEGA" || t.status === "PENDENTE_GERENTE") && (
                    <button type="button" disabled={ocupado === t.id} onClick={() => responder(t, "cancelar")} className="mt-1 text-xs text-tinta-3 underline underline-offset-4">
                      cancelar pedido
                    </button>
                  )}
                </li>
              );
            })}
          </ul>
        </section>
      )}

      <p className="mt-10 text-center text-[11px] leading-relaxed text-tinta-3">
        Este link é só seu: não compartilhe. Perdeu o celular? Peça para a gerência gerar outro.
      </p>

      {/* Barra fixa embaixo (polegar) */}
      <div className="fixed inset-x-0 bottom-0 z-30 border-t border-linha bg-papel/90 px-4 pb-[max(0.75rem,env(safe-area-inset-bottom))] pt-3 backdrop-blur">
        <div className="mx-auto grid max-w-md grid-cols-2 gap-2">
          <a
            href={`/api/publico/f/${token}/agenda.ics`}
            className="inline-flex min-h-11 items-center justify-center gap-2 rounded-full border border-linha-forte bg-cartao text-sm font-semibold"
          >
            <IconeCalendario className="size-4" /> Pôr na agenda
          </a>
          <Botao variante="primario" className="min-h-11" onClick={() => setPedindo(true)} disabled={p.dias.length === 0 || p.colegas.length === 0}>
            <IconeTroca className="size-4" /> Pedir troca
          </Botao>
        </div>
      </div>

      <Modal aberto={pedindo} fechar={() => setPedindo(false)} titulo="Pedir troca">
        {pedindo && (
          <PedirTroca
            portal={p}
            token={token}
            meuId={meuId}
            enviado={() => {
              setPedindo(false);
              avisar("Pedido enviado. Seu colega vê no link dele.");
              recarregar();
            }}
          />
        )}
      </Modal>
    </main>
  );
}
