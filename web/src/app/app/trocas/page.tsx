"use client";

import { AnimatePresence, motion } from "motion/react";
import Link from "next/link";
import { useState } from "react";
import { AntesDepois } from "@/components/antes-depois";
import { Botao, Cartao, Erro, Esqueleto, estiloCampo, Modal, Titulo, useAviso, Vazio } from "@/components/ui";
import { ApiError, post } from "@/lib/api";
import { quando } from "@/lib/format";
import { STATUS_TROCA } from "@/lib/rotulos";
import type { Troca } from "@/lib/types";
import { useApi } from "@/lib/use-api";

const FILTROS = [
  { id: "abertas", r: "Para decidir" },
  { id: "todas", r: "Todas" },
] as const;

export default function TrocasPagina() {
  const avisar = useAviso();
  const [filtro, setFiltro] = useState<(typeof FILTROS)[number]["id"]>("abertas");
  const { dados, erro, recarregar } = useApi<Troca[]>("/api/trocas", 30_000);
  const [ocupado, setOcupado] = useState<number | null>(null);
  const [recusando, setRecusando] = useState<Troca | null>(null);
  const [motivo, setMotivo] = useState("");

  async function decidir(t: Troca, aprovar: boolean, porque?: string) {
    setOcupado(t.id);
    try {
      await post<Troca>(`/api/trocas/${t.id}/${aprovar ? "aprovar" : "recusar"}`, aprovar ? undefined : { motivo: porque || null });
      avisar(aprovar ? "Aprovada: a escala ganhou uma nova versão e as duas pessoas já veem." : "Troca recusada. As duas pessoas veem o motivo.");
      setRecusando(null);
      setMotivo("");
      recarregar();
    } catch (e) {
      avisar(e instanceof ApiError ? e.message : "Não deu.", "erro");
      recarregar();
    } finally {
      setOcupado(null);
    }
  }

  if (erro) return <Erro mensagem={erro.message} tentar={recarregar} />;
  const lista = (dados ?? []).filter((t) => (filtro === "abertas" ? t.status === "PENDENTE_GERENTE" || t.status === "PENDENTE_COLEGA" : true));
  const paraDecidir = (dados ?? []).filter((t) => t.status === "PENDENTE_GERENTE").length;

  return (
    <div>
      <Titulo sobre={paraDecidir ? `${paraDecidir} esperando você` : "pedidos da equipe"} titulo="Trocas" />
      <p className="-mt-3 mb-6 max-w-2xl text-sm text-tinta-2">
        A pessoa pede pelo celular, o colega aceita e você só aprova. Antes de chegar aqui, o Folga já conferiu que a troca não quebra nenhuma regra; ao aprovar, ele confere de novo
        e publica uma nova versão da escala.
      </p>

      <div className="mb-5 flex gap-1 rounded-full bg-papel-2 p-1 sm:w-fit">
        {FILTROS.map((f) => (
          <button
            key={f.id}
            type="button"
            aria-pressed={filtro === f.id}
            onClick={() => setFiltro(f.id)}
            className="relative rounded-full px-4 py-1.5 text-sm font-medium"
          >
            {filtro === f.id && <motion.span layoutId="filtro-trocas" className="absolute inset-0 rounded-full bg-cartao shadow-sm" />}
            <span className="relative">{f.r}</span>
          </button>
        ))}
      </div>

      {!dados ? (
        <div className="grid gap-3 lg:grid-cols-2">
          <Esqueleto className="h-56" />
          <Esqueleto className="h-56" />
        </div>
      ) : lista.length === 0 ? (
        <Vazio titulo={filtro === "abertas" ? "Nada para decidir" : "Nenhuma troca ainda"}>
          Quando alguém pedir uma troca pelo link pessoal, ela aparece aqui.{" "}
          <Link href="/app/equipe" className="underline underline-offset-4">
            Gerar links na Equipe
          </Link>
          .
        </Vazio>
      ) : (
        <motion.ul layout className="grid gap-3 lg:grid-cols-2">
          <AnimatePresence initial={false}>
            {lista.map((t) => (
              <motion.li key={t.id} layout initial={{ opacity: 0, y: 8 }} animate={{ opacity: 1, y: 0 }} exit={{ opacity: 0, scale: 0.97 }}>
                <Cartao className="flex h-full flex-col p-5">
                  <div className="mb-4 flex flex-wrap items-start justify-between gap-2">
                    <div>
                      <p className="font-medium">
                        {t.solicitante.nome} <span className="text-tinta-3">⇄</span> {t.colega.nome}
                      </p>
                      <p className="text-xs text-tinta-3">pedida {quando(t.criadaEm)}</p>
                    </div>
                    <span className={`rounded-full px-2.5 py-1 text-xs font-semibold ${STATUS_TROCA[t.status]}`}>{t.statusRotulo}</span>
                  </div>
                  {t.mensagem && <p className="mb-4 rounded-2xl rounded-tl-sm bg-papel-2 px-3 py-2 text-sm italic text-tinta-2">“{t.mensagem}”</p>}
                  {(t.antes.length > 0 || t.depois.length > 0) && <AntesDepois datas={t.datas} pessoas={[t.solicitante, t.colega]} antes={t.antes} depois={t.depois} />}
                  {t.motivoRecusa && <p className="mt-3 text-xs text-perigo">Motivo: {t.motivoRecusa}</p>}
                  {t.decididaPor && <p className="mt-3 text-xs text-tinta-3">decidida por {t.decididaPor}</p>}
                  <div className="mt-auto flex flex-wrap gap-2 pt-5">
                    {t.status === "PENDENTE_GERENTE" ? (
                      <>
                        <Botao variante="ok" carregando={ocupado === t.id} onClick={() => decidir(t, true)}>
                          Aprovar e publicar
                        </Botao>
                        <Botao variante="secundario" disabled={ocupado === t.id} onClick={() => setRecusando(t)}>
                          Recusar
                        </Botao>
                      </>
                    ) : t.status === "PENDENTE_COLEGA" ? (
                      <p className="text-xs text-tinta-3">Esperando {t.colega.nome.split(" ")[0]} aceitar pelo celular.</p>
                    ) : (
                      t.escalaNovaId && (
                        <Link href={`/app/escalas/${t.escalaNovaId}`} className="text-sm font-medium underline underline-offset-4">
                          Ver a versão publicada
                        </Link>
                      )
                    )}
                  </div>
                </Cartao>
              </motion.li>
            ))}
          </AnimatePresence>
        </motion.ul>
      )}

      <Modal aberto={recusando !== null} fechar={() => setRecusando(null)} titulo="Recusar a troca?">
        <label className="mb-1.5 block text-xs font-medium text-tinta-2" htmlFor="motivo">
          Motivo (as duas pessoas veem)
        </label>
        <input id="motivo" className={estiloCampo} maxLength={200} value={motivo} onChange={(e) => setMotivo(e.target.value)} placeholder="Ex.: inventário nesse dia" />
        <div className="mt-6 flex justify-end gap-2">
          <Botao variante="secundario" onClick={() => setRecusando(null)}>
            Voltar
          </Botao>
          <Botao variante="perigo" carregando={ocupado === recusando?.id} onClick={() => recusando && decidir(recusando, false, motivo)}>
            Recusar
          </Botao>
        </div>
      </Modal>
    </div>
  );
}
