"use client";

import { motion } from "motion/react";
import Link from "next/link";
import { useRouter } from "next/navigation";
import { useState } from "react";
import { IconeMais, IconeSeta, IconeVarinha } from "@/components/icones";
import { Botao, Cartao, Erro, Esqueleto, Modal, Titulo, useAviso, Vazio } from "@/components/ui";
import { ApiError, post } from "@/lib/api";
import { diaMes, diaMesCurto, quando, somarDias } from "@/lib/format";
import { useSessao } from "@/lib/sessao";
import { STATUS_ESCALA } from "@/lib/rotulos";
import type { EscalaDetalhe, EscalaResumo } from "@/lib/types";
import { useApi } from "@/lib/use-api";

/** Grade que se preenche sozinha enquanto a API gera a escala. */
function Gerando() {
  return (
    <div className="py-4">
      <div className="grid grid-cols-7 gap-1.5">
        {Array.from({ length: 42 }, (_, i) => (
          <motion.div
            key={i}
            className="h-6 rounded-md bg-papel-2"
            animate={{ backgroundColor: ["#ece7dc", i % 7 >= 5 || (i * 7) % 11 === 0 ? "#ffe3d6" : "#15171c", "#ece7dc"] }}
            transition={{ duration: 1.6, repeat: Infinity, delay: (i % 7) * 0.08 + Math.floor(i / 7) * 0.12 }}
          />
        ))}
      </div>
      <p className="mt-4 text-center text-sm text-tinta-2">Testando milhares de combinações e conferindo a CLT em cada uma…</p>
    </div>
  );
}

function GerarModal({ aberto, fechar, escalas }: { aberto: boolean; fechar: () => void; escalas: EscalaResumo[] }) {
  const { eu } = useSessao();
  const router = useRouter();
  const avisar = useAviso();
  // Segundas-feiras desta semana em diante.
  const hoje = eu.hoje;
  const dia = new Date(`${hoje}T12:00:00`).getDay();
  const segunda = somarDias(hoje, dia === 0 ? -6 : 1 - dia);
  const vivas = escalas.filter((e) => e.status !== "SUBSTITUIDA");
  const opcoes = Array.from({ length: 10 }, (_, i) => somarDias(segunda, i * 7)).map((d) => ({
    data: d,
    ocupada: vivas.some((e) => e.inicio <= somarDias(d, 6) && e.fim >= d),
  }));
  const [inicio, setInicio] = useState<string | null>(null);
  const [semanas, setSemanas] = useState(4);
  const [gerando, setGerando] = useState(false);
  const escolhida = inicio ?? opcoes.find((o) => !o.ocupada)?.data ?? null;

  async function gerar() {
    if (!escolhida) return;
    setGerando(true);
    try {
      const r = await post<EscalaDetalhe>("/api/escalas", { inicio: escolhida, semanas });
      avisar(`Escala gerada: nota ${r.nota.pontos} de 100.`);
      router.push(`/app/escalas/${r.escala.id}`);
    } catch (e) {
      avisar(e instanceof ApiError ? e.message : "Não deu para gerar.", "erro");
      setGerando(false);
    }
  }

  return (
    <Modal aberto={aberto} fechar={gerando ? () => {} : fechar} titulo="Gerar escala" largura="max-w-xl">
      {gerando ? (
        <Gerando />
      ) : (
        <div className="space-y-6">
          <fieldset>
            <legend className="mb-2 text-sm text-tinta-2">Começa na segunda</legend>
            <div className="grid grid-cols-2 gap-2 sm:grid-cols-5">
              {opcoes.map((o) => (
                <button
                  key={o.data}
                  type="button"
                  disabled={o.ocupada}
                  onClick={() => setInicio(o.data)}
                  aria-pressed={escolhida === o.data}
                  className={`rounded-2xl border px-3 py-3 text-left transition disabled:cursor-not-allowed disabled:opacity-35 ${
                    escolhida === o.data ? "border-tinta bg-tinta text-papel" : "border-linha-forte hover:bg-papel-2"
                  }`}
                >
                  <span className="block font-serif text-xl leading-none">{diaMesCurto(o.data)}</span>
                  <span className={`text-[11px] ${escolhida === o.data ? "text-papel/60" : "text-tinta-3"}`}>{o.ocupada ? "já tem escala" : "segunda"}</span>
                </button>
              ))}
            </div>
          </fieldset>
          <fieldset>
            <legend className="mb-2 text-sm text-tinta-2">Quantas semanas</legend>
            <div className="flex gap-1 rounded-full bg-papel-2 p-1">
              {[1, 2, 3, 4, 5, 6].map((n) => (
                <button
                  key={n}
                  type="button"
                  aria-pressed={semanas === n}
                  onClick={() => setSemanas(n)}
                  className={`flex-1 rounded-full py-2 font-mono text-sm font-semibold ${semanas === n ? "bg-tinta text-papel" : "text-tinta-2"}`}
                >
                  {n}
                </button>
              ))}
            </div>
            <p className="mt-2 text-xs text-tinta-3">4 semanas ou mais deixam o Folga revezar os domingos de forma justa.</p>
          </fieldset>
          <Botao onClick={gerar} disabled={!escolhida} className="min-h-12 w-full text-base">
            <IconeVarinha className="size-5" /> Gerar {semanas} semana{semanas > 1 ? "s" : ""}
            {escolhida && ` a partir de ${diaMes(escolhida)}`}
          </Botao>
        </div>
      )}
    </Modal>
  );
}

export default function Escalas() {
  const { dados, erro, recarregar } = useApi<EscalaResumo[]>("/api/escalas");
  const [gerar, setGerar] = useState(false);

  // Uma linha por período; as versões antigas ficam dentro.
  const periodos = new Map<string, EscalaResumo[]>();
  for (const e of dados ?? []) periodos.set(e.inicio, [...(periodos.get(e.inicio) ?? []), e]);

  return (
    <div>
      <Titulo sobre="planejamento" titulo="Escalas">
        <Botao onClick={() => setGerar(true)}>
          <IconeMais className="size-4" /> Gerar escala
        </Botao>
      </Titulo>

      {erro && <Erro mensagem={erro.message} tentar={recarregar} />}
      {!dados && !erro && <Esqueleto className="h-48" />}
      {dados && dados.length === 0 && (
        <Vazio titulo="Nenhuma escala ainda">Escolha a segunda-feira e o Folga monta as semanas inteiras, respeitando duas folgas, domingos e interjornada.</Vazio>
      )}

      <div className="space-y-3">
        {[...periodos.entries()].map(([inicio, versoes], i) => {
          const atual = versoes.find((v) => v.status !== "SUBSTITUIDA") ?? versoes[0];
          const antigas = versoes.filter((v) => v.id !== atual.id);
          return (
            <motion.div key={inicio} initial={{ opacity: 0, y: 10 }} animate={{ opacity: 1, y: 0 }} transition={{ delay: i * 0.03 }}>
              <Cartao className="p-5 sm:p-6">
                <div className="flex flex-wrap items-center gap-4">
                  <div className="min-w-[10rem] flex-1">
                    <p className="font-serif text-3xl leading-none">
                      {diaMes(atual.inicio)} <span className="text-tinta-3">→</span> {diaMes(atual.fim)}
                    </p>
                    <p className="mt-1.5 text-xs text-tinta-3">
                      {atual.semanas} semana{atual.semanas > 1 ? "s" : ""} · versão {atual.versao}
                      {atual.motivo && ` · ${atual.motivo}`}
                    </p>
                  </div>
                  <span className={`rounded-full px-2.5 py-1 text-xs font-semibold ${STATUS_ESCALA[atual.status].cor}`}>{STATUS_ESCALA[atual.status].rotulo}</span>
                  {atual.nota !== null && (
                    <span className="font-mono text-sm">
                      <b className="text-lg">{atual.nota}</b>
                      <span className="text-tinta-3">/100</span>
                    </span>
                  )}
                  <Link href={`/app/escalas/${atual.id}`} className="inline-flex items-center gap-2 rounded-full bg-tinta px-4 py-2 text-sm font-semibold text-papel hover:bg-tinta-2">
                    Abrir <IconeSeta className="size-4" />
                  </Link>
                </div>
                {antigas.length > 0 && (
                  <details className="mt-4 border-t border-linha pt-3 text-sm">
                    <summary className="cursor-pointer text-tinta-3 hover:text-tinta">
                      {antigas.length} versão(ões) anterior(es)
                    </summary>
                    <ul className="mt-2 space-y-1">
                      {antigas.map((v) => (
                        <li key={v.id}>
                          <Link href={`/app/escalas/${v.id}`} className="flex flex-wrap gap-x-3 rounded-lg px-2 py-1.5 hover:bg-papel-2">
                            <span className="font-mono">v{v.versao}</span>
                            <span className="text-tinta-2">{v.motivo}</span>
                            <span className="ml-auto text-xs text-tinta-3">{v.publicadaEm ? `publicada ${quando(v.publicadaEm)}` : `criada ${quando(v.criadaEm)}`}</span>
                          </Link>
                        </li>
                      ))}
                    </ul>
                  </details>
                )}
              </Cartao>
            </motion.div>
          );
        })}
      </div>

      {dados && <GerarModal aberto={gerar} fechar={() => setGerar(false)} escalas={dados} />}
    </div>
  );
}
