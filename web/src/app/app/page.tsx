"use client";

import { motion } from "motion/react";
import Link from "next/link";
import { IconeAlerta, IconeCheck, IconeSeta } from "@/components/icones";
import { Cartao, Erro, Esqueleto, Titulo } from "@/components/ui";
import { dataBr, diaMes, horasSemana, primeiroNome } from "@/lib/format";
import { useSessao } from "@/lib/sessao";
import type { NivelAviso, Painel } from "@/lib/types";
import { useApi } from "@/lib/use-api";

const COR_AVISO: Record<NivelAviso, string> = {
  URGENTE: "border-perigo/25 bg-perigo-suave/70 text-perigo",
  ATENCAO: "border-alerta/25 bg-alerta-suave/70 text-alerta",
  INFO: "border-linha bg-cartao text-tinta-2",
};

function saudacao() {
  const h = new Date().getHours();
  return h >= 5 && h < 12 ? "Bom dia" : h >= 12 && h < 18 ? "Boa tarde" : "Boa noite";
}

export default function PainelPagina() {
  const { eu } = useSessao();
  const { dados: p, erro, recarregar } = useApi<Painel>("/api/painel", 60_000);

  if (erro) return <Erro mensagem={erro.message} tentar={recarregar} />;
  if (!p) {
    return (
      <div className="grid gap-4 lg:grid-cols-3">
        <Esqueleto className="h-64 lg:col-span-2" />
        <Esqueleto className="h-64" />
        <Esqueleto className="h-40 lg:col-span-3" />
      </div>
    );
  }

  const passos = [
    { ok: p.configurado.funcoes && p.configurado.turnos, nome: "Funções e turnos", href: "/app/operacao" },
    { ok: p.configurado.cobertura, nome: "Cobertura mínima por horário", href: "/app/operacao?aba=cobertura" },
    { ok: p.configurado.equipe, nome: "Equipe", href: "/app/equipe" },
    { ok: p.configurado.escala, nome: "Primeira escala publicada", href: "/app/escalas" },
  ];
  const configurando = passos.some((s) => !s.ok);
  const t = p.transicao;
  // Quanto do caminho 42 h → 40 h já passou (16/12/2026 a 16/12/2027).
  const progresso = t ? Math.min(1, Math.max(0, 1 - t.dias / 365)) : 1;

  return (
    <div>
      <Titulo sobre={eu.empresa.nome} titulo={`${saudacao()}, ${primeiroNome(eu.usuario.nome)}.`} />

      {configurando && (
        <Cartao className="mb-6 p-6">
          <p className="font-serif text-3xl">Faltam {passos.filter((s) => !s.ok).length} passos para a primeira escala</p>
          <ol className="mt-4 grid gap-2 sm:grid-cols-4">
            {passos.map((s, i) => (
              <li key={s.nome}>
                <Link
                  href={s.href}
                  className={`flex h-full items-center gap-3 rounded-2xl border p-4 text-sm transition ${s.ok ? "border-ok/30 bg-ok-suave/60 text-ok" : "border-linha-forte hover:bg-papel-2"}`}
                >
                  <span className={`grid size-7 shrink-0 place-items-center rounded-full font-mono text-xs ${s.ok ? "bg-ok text-white" : "bg-papel-2"}`}>
                    {s.ok ? <IconeCheck className="size-4" /> : i + 1}
                  </span>
                  {s.nome}
                </Link>
              </li>
            ))}
          </ol>
        </Cartao>
      )}

      <div className="grid gap-4 lg:grid-cols-3">
        {/* Transição para as 40 h */}
        <div className="relative overflow-hidden rounded-[2rem] bg-noite p-6 text-papel sm:p-8 lg:col-span-2">
          <p className="text-xs uppercase tracking-[0.2em] text-papel/50">
            hoje: {p.regimeAtual.tetoHoras} h · {p.regimeAtual.folgasSemanais} folgas por semana
          </p>
          {t ? (
            <>
              <p className="mt-4 font-serif text-6xl leading-none sm:text-7xl">
                {t.dias} <span className="text-papel/50">dias</span>
              </p>
              <p className="mt-2 text-papel/70">
                para o teto de <b className="text-folga-2">{t.proximo.tetoHoras} h</b> ({dataBr(t.proximo.desde)})
              </p>
              <div className="mt-6 h-2 overflow-hidden rounded-full bg-papel/10">
                <motion.div
                  className="h-full rounded-full bg-folga"
                  initial={{ width: 0 }}
                  animate={{ width: `${progresso * 100}%` }}
                  transition={{ duration: 1.2, ease: [0.22, 1, 0.36, 1] }}
                />
              </div>
              <div className="mt-6 flex flex-wrap items-end justify-between gap-4">
                <p className="max-w-md text-sm text-papel/70">
                  {t.contratosAcima.length === 0
                    ? "Nenhum contrato passa do próximo teto. A equipe já cabe nas 40 h."
                    : `${t.contratosAcima.length} contrato(s) passam de ${t.proximo.tetoHoras} h e vão precisar de ajuste, sem reduzir salário.`}
                </p>
                {eu.usuario.papel === "DONO" && (
                  <Link href="/app/simulador" className="inline-flex items-center gap-2 rounded-full bg-papel px-4 py-2 text-sm font-semibold text-tinta hover:bg-papel-2">
                    Simular 44 × 42 × 40 h <IconeSeta className="size-4" />
                  </Link>
                )}
              </div>
            </>
          ) : (
            <p className="mt-4 font-serif text-5xl">O teto de {p.regimeAtual.tetoHoras} h está valendo.</p>
          )}
        </div>

        {/* Escala desta semana */}
        <Cartao className="flex flex-col p-6">
          <p className="text-xs uppercase tracking-[0.2em] text-tinta-3">escala desta semana</p>
          {p.escalaAtual ? (
            <>
              <p className="mt-3 font-serif text-4xl leading-none">
                {diaMes(p.escalaAtual.inicio)} – {diaMes(p.escalaAtual.fim)}
              </p>
              <p className="mt-2 text-sm text-tinta-2">
                Versão {p.escalaAtual.versao} · publicada por {p.escalaAtual.publicadaPor}
              </p>
              {p.escalaAtual.nota !== null && (
                <p className="mt-4 flex items-baseline gap-2">
                  <span className="font-mono text-4xl font-semibold">{p.escalaAtual.nota}</span>
                  <span className="text-sm text-tinta-3">de 100 na nota da escala</span>
                </p>
              )}
              <Link href={`/app/escalas/${p.escalaAtual.id}`} className="mt-auto inline-flex items-center gap-2 pt-6 text-sm font-semibold hover:text-folga">
                Abrir a grade <IconeSeta className="size-4" />
              </Link>
            </>
          ) : (
            <>
              <p className="mt-3 font-serif text-3xl leading-tight">Sem escala publicada</p>
              <Link href="/app/escalas" className="mt-auto inline-flex w-fit items-center gap-2 rounded-full bg-folga px-4 py-2 text-sm font-semibold text-white">
                Gerar agora <IconeSeta className="size-4" />
              </Link>
            </>
          )}
        </Cartao>

        {/* Avisos */}
        <div className="space-y-2 lg:col-span-2">
          <p className="px-1 text-xs uppercase tracking-[0.2em] text-tinta-3">o que precisa de atenção</p>
          {p.avisos.length === 0 && (
            <div className="flex items-center gap-3 rounded-2xl border border-ok/25 bg-ok-suave/60 p-4 text-sm text-ok">
              <IconeCheck className="size-5" /> Tudo certo por aqui.
            </div>
          )}
          {p.avisos.map((a, i) => {
            const conteudo = (
              <>
                <IconeAlerta className="mt-0.5 size-5 shrink-0" />
                <span className="flex-1">
                  <b className="block text-tinta">{a.titulo}</b>
                  <span className="text-sm text-tinta-2">{a.detalhe}</span>
                </span>
                {a.acao && <IconeSeta className="mt-1 size-4 shrink-0 text-tinta-3" />}
              </>
            );
            return (
              <motion.div key={a.titulo} initial={{ opacity: 0, y: 8 }} animate={{ opacity: 1, y: 0 }} transition={{ delay: i * 0.04 }}>
                {a.acao ? (
                  <Link href={a.acao} className={`flex gap-3 rounded-2xl border p-4 transition hover:-translate-y-px ${COR_AVISO[a.nivel]}`}>
                    {conteudo}
                  </Link>
                ) : (
                  <div className={`flex gap-3 rounded-2xl border p-4 ${COR_AVISO[a.nivel]}`}>{conteudo}</div>
                )}
              </motion.div>
            );
          })}
        </div>

        {/* Números da equipe */}
        <Cartao className="p-6">
          <p className="text-xs uppercase tracking-[0.2em] text-tinta-3">equipe</p>
          <dl className="mt-4 grid grid-cols-2 gap-4">
            <div>
              <dt className="text-xs text-tinta-3">ativa</dt>
              <dd className="font-mono text-3xl font-semibold">{p.equipeAtiva}</dd>
            </div>
            <div>
              <dt className="text-xs text-tinta-3">trocas para decidir</dt>
              <dd className={`font-mono text-3xl font-semibold ${p.trocasParaDecidir ? "text-folga" : ""}`}>{p.trocasParaDecidir}</dd>
            </div>
          </dl>
          {p.contratosAcimaHoje.length > 0 && (
            <div className="mt-5 border-t border-linha pt-4">
              <p className="text-xs text-tinta-3">contratos acima de {p.regimeAtual.tetoHoras} h</p>
              <ul className="mt-2 space-y-1 text-sm">
                {p.contratosAcimaHoje.map((c) => (
                  <li key={c.funcionarioId} className="flex justify-between">
                    <span>{c.nome}</span>
                    <span className="font-mono text-perigo">{horasSemana(c.cargaSemanalMin)}</span>
                  </li>
                ))}
              </ul>
            </div>
          )}
          {p.ausentesHoje.length > 0 && (
            <div className="mt-5 border-t border-linha pt-4">
              <p className="text-xs text-tinta-3">fora hoje</p>
              <ul className="mt-2 space-y-1 text-sm text-tinta-2">
                {p.ausentesHoje.map((a) => (
                  <li key={a}>{a}</li>
                ))}
              </ul>
            </div>
          )}
        </Cartao>
      </div>
    </div>
  );
}
