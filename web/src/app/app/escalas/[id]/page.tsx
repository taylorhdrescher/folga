"use client";

import { motion } from "motion/react";
import Link from "next/link";
import { useParams, useRouter } from "next/navigation";
import { useMemo, useRef, useState } from "react";
import { MapaCobertura } from "@/components/escala/cobertura";
import { EditorTurno } from "@/components/escala/editor-turno";
import { chave, Grade, type Celula } from "@/components/escala/grade";
import { Problemas } from "@/components/escala/problemas";
import { IconeEquipe, IconeLixo, IconeMoeda, IconeVarinha, IconeVoltar } from "@/components/icones";
import { Botao, Erro, Esqueleto, Modal, useAviso } from "@/components/ui";
import { ApiError, del, post } from "@/lib/api";
import { diaMes, horas, horasSemana, pct, quando, reais } from "@/lib/format";
import { STATUS_ESCALA } from "@/lib/rotulos";
import { useEhDono } from "@/lib/sessao";
import type { AlteracaoSimulada, Custos, EscalaDetalhe, Mudanca, Nota, Sugestao, Turno, Violacao } from "@/lib/types";
import { useApi } from "@/lib/use-api";

function Anel({ nota }: { nota: Nota }) {
  const r = 26;
  const c = 2 * Math.PI * r;
  const cor = nota.pontos >= 85 ? "#138a5e" : nota.pontos >= 65 ? "#c77700" : "#d42f25";
  return (
    <div className="group relative flex items-center gap-3">
      <svg viewBox="0 0 64 64" className="size-16 -rotate-90">
        <circle cx="32" cy="32" r={r} fill="none" stroke="var(--color-papel-2)" strokeWidth="6" />
        <motion.circle
          cx="32"
          cy="32"
          r={r}
          fill="none"
          stroke={cor}
          strokeWidth="6"
          strokeLinecap="round"
          strokeDasharray={c}
          initial={{ strokeDashoffset: c }}
          animate={{ strokeDashoffset: c * (1 - nota.pontos / 100) }}
          transition={{ type: "spring", stiffness: 60, damping: 18 }}
        />
      </svg>
      <span className="absolute left-0 top-0 grid size-16 place-items-center font-mono text-lg font-semibold">{nota.pontos}</span>
      <div className="text-xs leading-relaxed text-tinta-2">
        <p>
          cobertura <b className="text-tinta">{pct(nota.coberturaPercentual, 1)}</b>
        </p>
        <p>
          domingos justos <b className="text-tinta">{pct(nota.justicaDomingos)}</b>
        </p>
        <p>
          preferências <b className="text-tinta">{nota.preferenciasAtendidas}</b>/{nota.preferenciasTotal}
        </p>
      </div>
    </div>
  );
}

function ModalCustos({ id, aberto, fechar }: { id: number; aberto: boolean; fechar: () => void }) {
  const { dados } = useApi<Custos>(aberto ? `/api/escalas/${id}/custos` : null);
  return (
    <Modal aberto={aberto} fechar={fechar} titulo="Quanto essa escala custa" largura="max-w-3xl">
      {!dados ? (
        <Esqueleto className="h-60" />
      ) : (
        <div className="space-y-5">
          <div className="grid gap-2 sm:grid-cols-4">
            {[
              ["Folha (salários)", reais(dados.folhaMensalCentavos)],
              ["Adicionais", reais(dados.adicionaisMensaisCentavos)],
              ["Total por mês", reais(dados.totalMensalCentavos)],
              ["Custo por hora", reais(dados.custoPorHoraCentavos)],
            ].map(([r, v], i) => (
              <div key={r} className={`rounded-2xl p-4 ${i === 2 ? "bg-tinta text-papel" : "bg-papel-2"}`}>
                <p className={`text-xs ${i === 2 ? "text-papel/60" : "text-tinta-3"}`}>{r}</p>
                <p className="mt-1 font-mono text-lg font-semibold">{v}</p>
              </div>
            ))}
          </div>
          <div className="rolagem-fina overflow-x-auto">
            <table className="w-full min-w-[40rem] text-sm">
              <thead className="text-left text-xs text-tinta-3">
                <tr>
                  <th className="py-2 font-medium">Pessoa</th>
                  <th className="font-medium">Divisor</th>
                  <th className="font-medium">Hora</th>
                  <th className="font-medium">Extra</th>
                  <th className="font-medium">Noturno</th>
                  <th className="font-medium">Feriado</th>
                </tr>
              </thead>
              <tbody className="divide-y divide-linha">
                {dados.pessoas.map((p) => (
                  <tr key={p.funcionarioId}>
                    <td className="py-2">{p.nome}</td>
                    <td className="font-mono">{p.divisor}</td>
                    <td className="font-mono">{reais(p.valorHoraCentavos)}</td>
                    <td className="font-mono">{p.extraMin ? `${horas(p.extraMin)} · ${reais(p.extraCentavos)}` : "—"}</td>
                    <td className="font-mono">{p.noturnoMin ? `${horas(p.noturnoMin)} · ${reais(p.noturnoCentavos)}` : "—"}</td>
                    <td className="font-mono">{p.feriadoMin ? `${horas(p.feriadoMin)} · ${reais(p.feriadoCentavos)}` : "—"}</td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
          <p className="text-xs text-tinta-3">{dados.aviso}</p>
        </div>
      )}
    </Modal>
  );
}

function ModalSugestoes({ id, aberto, fechar, dono }: { id: number; aberto: boolean; fechar: () => void; dono: boolean }) {
  const { dados } = useApi<Sugestao[]>(aberto ? `/api/escalas/${id}/sugestoes` : null);
  return (
    <Modal aberto={aberto} fechar={fechar} titulo="Quem contratar para fechar os buracos" largura="max-w-2xl">
      {!dados ? (
        <div className="space-y-2">
          <Esqueleto className="h-24" />
          <p className="text-center text-sm text-tinta-3">Simulando uma pessoa a mais em cada função e carga…</p>
        </div>
      ) : dados.length === 0 ? (
        <p className="text-tinta-2">Não há buraco que uma contratação resolva: a equipe de hoje dá conta.</p>
      ) : (
        <ul className="space-y-3">
          {dados.map((s, i) => (
            <li key={i} className="rounded-2xl border border-linha p-4">
              <div className="flex flex-wrap items-baseline justify-between gap-2">
                <p className="font-serif text-2xl">
                  1 pessoa de {horasSemana(s.cargaSemanalMin)} no(a) {s.funcao}
                </p>
                <span className="rounded-full bg-ok-suave px-2.5 py-0.5 text-sm font-semibold text-ok">fecha {s.percentual}%</span>
              </div>
              <p className="mt-1 text-sm text-tinta-2">
                Cobre {horas(s.cobertoMin)} dos {horas(s.buracoMin)} que faltam no período
                {dono && s.salarioEstimadoCentavos > 0 && ` · salário estimado ${reais(s.salarioEstimadoCentavos)}/mês`}.
              </p>
              <p className="mt-2 font-mono text-xs text-tinta-3">
                {s.turnos
                  .slice(0, 6)
                  .map((t) => `${diaMes(t.data)} ${t.inicio}–${t.fim}`)
                  .join(" · ")}
                {s.turnos.length > 6 && " …"}
              </p>
            </li>
          ))}
        </ul>
      )}
    </Modal>
  );
}

export default function EscalaPagina() {
  const { id } = useParams<{ id: string }>();
  const router = useRouter();
  const avisar = useAviso();
  const dono = useEhDono();
  const { dados: d, setDados, erro, recarregar } = useApi<EscalaDetalhe>(`/api/escalas/${id}`);
  const [semana, setSemana] = useState(0);
  const [celula, setCelula] = useState<Celula | null>(null);
  const [destaque, setDestaque] = useState<Celula | null>(null);
  const [ocupado, setOcupado] = useState<string | null>(null);
  const [custos, setCustos] = useState(false);
  const [sugestoes, setSugestoes] = useState(false);
  const [confirmar, setConfirmar] = useState<"regerar" | "apagar" | null>(null);
  const tempoDestaque = useRef<ReturnType<typeof setTimeout> | null>(null);

  const turnos = useMemo(() => new Map<string, Turno>((d?.turnos ?? []).map((t) => [chave(t.funcionarioId, t.data), t])), [d]);
  const violacoesPorCelula = useMemo(() => {
    const m = new Map<string, Violacao[]>();
    for (const v of d?.violacoes ?? []) {
      if (v.funcionarioId === null || v.data === null) continue;
      const k = chave(v.funcionarioId, v.data);
      m.set(k, [...(m.get(k) ?? []), v]);
    }
    return m;
  }, [d]);

  if (erro) return <Erro mensagem={erro.status === 404 ? "Essa escala não existe." : erro.message} tentar={recarregar} />;
  if (!d) {
    return (
      <div className="space-y-4">
        <Esqueleto className="h-20" />
        <Esqueleto className="h-[30rem]" />
      </div>
    );
  }

  const dias = d.dias.slice(semana * 7, semana * 7 + 7);
  const bloqueios = d.violacoes.filter((v) => v.gravidade === "BLOQUEIA").length;
  const status = STATUS_ESCALA[d.escala.status];

  const simular = (mudancas: Mudanca[]) =>
    post<AlteracaoSimulada>(`/api/escalas/${id}/alteracoes`, { mudancas, simular: true }).catch(() => null);

  async function aplicar(mudancas: Mudanca[]) {
    try {
      const r = await post<EscalaDetalhe>(`/api/escalas/${id}/alteracoes`, { mudancas, simular: false });
      setDados(r);
    } catch (e) {
      avisar(e instanceof ApiError ? e.message : "Não deu para salvar.", "erro");
    }
  }

  async function acao(nome: string, fazer: () => Promise<void>) {
    setOcupado(nome);
    try {
      await fazer();
    } catch (e) {
      avisar(e instanceof ApiError ? e.message : "Algo deu errado.", "erro");
    } finally {
      setOcupado(null);
      setConfirmar(null);
    }
  }

  function irPara(c: Celula) {
    const i = d!.dias.findIndex((x) => x.data === c.data);
    if (i >= 0) setSemana(Math.floor(i / 7));
    setDestaque(c);
    if (tempoDestaque.current) clearTimeout(tempoDestaque.current);
    tempoDestaque.current = setTimeout(() => setDestaque(null), 2400);
    requestAnimationFrame(() =>
      document.querySelector(`[data-pessoa="${c.pessoa}"][data-data="${c.data}"]`)?.scrollIntoView({ behavior: "smooth", block: "center", inline: "center" }),
    );
  }

  return (
    <div>
      <Link href="/app/escalas" className="mb-4 inline-flex items-center gap-2 text-sm text-tinta-3 hover:text-tinta">
        <IconeVoltar className="size-4" /> Escalas
      </Link>

      <header className="mb-6 flex flex-wrap items-center gap-x-6 gap-y-4">
        <div className="min-w-[20rem] flex-1">
          <div className="flex flex-wrap items-center gap-2">
            <span className={`rounded-full px-2.5 py-1 text-xs font-semibold ${status.cor}`}>{status.rotulo}</span>
            <span className="font-mono text-xs text-tinta-3">
              v{d.escala.versao} · {d.regime.tetoHoras} h · {d.escala.motivo}
            </span>
          </div>
          <h1 className="mt-2 font-serif text-4xl leading-none sm:text-5xl">
            {diaMes(d.escala.inicio)} <span className="text-tinta-3">→</span> {diaMes(d.escala.fim)}
          </h1>
          {d.escala.publicadaEm && (
            <p className="mt-1 text-xs text-tinta-3">
              publicada por {d.escala.publicadaPor} em {quando(d.escala.publicadaEm)}
            </p>
          )}
        </div>
        <Anel nota={d.nota} />
        <div className="flex flex-wrap gap-2">
          {d.diagnosticos.length > 0 && (
            <Botao variante="secundario" onClick={() => setSugestoes(true)}>
              <IconeEquipe className="size-4" /> Quem contratar
            </Botao>
          )}
          {dono && (
            <Botao variante="secundario" onClick={() => setCustos(true)}>
              <IconeMoeda className="size-4" /> Custos
            </Botao>
          )}
          {d.editavel ? (
            <>
              <Botao variante="fantasma" onClick={() => setConfirmar("apagar")} aria-label="Apagar rascunho">
                <IconeLixo className="size-4" />
              </Botao>
              <Botao variante="secundario" onClick={() => setConfirmar("regerar")}>
                <IconeVarinha className="size-4" /> Gerar de novo
              </Botao>
              <Botao
                disabled={!d.podePublicar}
                carregando={ocupado === "publicar"}
                title={d.podePublicar ? undefined : "Resolva os itens em vermelho antes"}
                onClick={() =>
                  acao("publicar", async () => {
                    setDados(await post<EscalaDetalhe>(`/api/escalas/${id}/publicar`));
                    avisar("Publicada! A equipe já vê pelo link.");
                  })
                }
              >
                {d.podePublicar ? "Publicar" : `${bloqueios} bloqueio(s)`}
              </Botao>
            </>
          ) : (
            d.escala.status === "PUBLICADA" && (
              <Botao
                variante="tinta"
                carregando={ocupado === "versao"}
                onClick={() =>
                  acao("versao", async () => {
                    const r = await post<EscalaDetalhe>(`/api/escalas/${id}/nova-versao`);
                    router.push(`/app/escalas/${r.escala.id}`);
                  })
                }
              >
                Ajustar (nova versão)
              </Botao>
            )
          )}
        </div>
      </header>

      {d.versoes.length > 1 && (
        <div className="mb-4 flex flex-wrap items-center gap-1.5 text-xs">
          <span className="text-tinta-3">versões:</span>
          {[...d.versoes].reverse().map((v) => (
            <Link
              key={v.id}
              href={`/app/escalas/${v.id}`}
              className={`rounded-full px-2.5 py-1 font-mono ${v.id === d.escala.id ? "bg-tinta text-papel" : "bg-papel-2 text-tinta-2 hover:bg-papel-3"}`}
              title={v.motivo ?? undefined}
            >
              v{v.versao}
              {v.status === "PUBLICADA" && " ●"}
            </Link>
          ))}
        </div>
      )}

      {d.escala.semanas > 1 && (
        <div className="mb-4 flex gap-1 overflow-x-auto rounded-full bg-papel-2 p-1 sm:w-fit">
          {Array.from({ length: d.escala.semanas }, (_, i) => (
            <button
              key={i}
              type="button"
              onClick={() => setSemana(i)}
              aria-pressed={semana === i}
              className="relative whitespace-nowrap rounded-full px-4 py-1.5 text-sm font-medium"
            >
              {semana === i && <motion.span layoutId="semana-ativa" className="absolute inset-0 -z-0 rounded-full bg-cartao shadow-sm" />}
              <span className="relative">
                {diaMes(d.dias[i * 7].data)} – {diaMes(d.dias[i * 7 + 6].data)}
              </span>
            </button>
          ))}
        </div>
      )}

      {d.editavel && (
        <p className="mb-3 text-xs text-tinta-3">
          Arraste um turno para outro dia (ou para cima de outro turno, para trocar). A célula fica verde se pode, vermelha se quebraria uma regra. Clique para editar.
          Esc cancela.
        </p>
      )}

      <div className="grid gap-4 2xl:grid-cols-[minmax(0,1fr)_22rem]">
        <div className="min-w-0 space-y-4">
          <Grade
            detalhe={d}
            dias={dias}
            turnos={turnos}
            violacoesPorCelula={violacoesPorCelula}
            destaque={destaque}
            simular={simular}
            aplicar={aplicar}
            abrir={setCelula}
          />
          <MapaCobertura detalhe={d} dias={dias} />
        </div>
        <aside className="2xl:sticky 2xl:top-6 2xl:self-start">
          <Problemas detalhe={d} irPara={irPara} />
        </aside>
      </div>

      <EditorTurno detalhe={d} celula={celula} turnos={turnos} fechar={() => setCelula(null)} simular={simular} aplicar={aplicar} />
      {dono && <ModalCustos id={d.escala.id} aberto={custos} fechar={() => setCustos(false)} />}
      <ModalSugestoes id={d.escala.id} aberto={sugestoes} fechar={() => setSugestoes(false)} dono={dono} />

      <Modal aberto={confirmar !== null} fechar={() => setConfirmar(null)} titulo={confirmar === "apagar" ? "Apagar o rascunho?" : "Gerar de novo?"}>
        <p className="text-sm text-tinta-2">
          {confirmar === "apagar"
            ? "O rascunho some. Versões publicadas continuam no histórico."
            : "O Folga monta o rascunho do zero com a equipe, ausências e cobertura de agora. As mudanças feitas à mão neste rascunho se perdem."}
        </p>
        <div className="mt-6 flex justify-end gap-2">
          <Botao variante="secundario" onClick={() => setConfirmar(null)}>
            Cancelar
          </Botao>
          {confirmar === "apagar" ? (
            <Botao
              variante="perigo"
              carregando={ocupado === "apagar"}
              onClick={() =>
                acao("apagar", async () => {
                  await del(`/api/escalas/${id}`);
                  router.push("/app/escalas");
                })
              }
            >
              Apagar
            </Botao>
          ) : (
            <Botao
              carregando={ocupado === "regerar"}
              onClick={() =>
                acao("regerar", async () => {
                  const r = await post<EscalaDetalhe>(`/api/escalas/${id}/regerar`);
                  setDados(r);
                  avisar(`Gerada de novo: nota ${r.nota.pontos}.`);
                })
              }
            >
              Gerar de novo
            </Botao>
          )}
        </div>
      </Modal>
    </div>
  );
}
