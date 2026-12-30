"use client";

import { useEffect, useRef, useState } from "react";
import { Botao, Modal } from "@/components/ui";
import { diaCompleto, horas, primeiroNome } from "@/lib/format";
import type { AlteracaoSimulada, EscalaDetalhe, Mudanca, Turno, TurnoEntrada } from "@/lib/types";
import { chave, paraEntrada, type Celula } from "./grade";

/*
 * Pôr, mudar ou tirar o turno de uma pessoa num dia. Cada escolha passa
 * pela API em modo "simular": a pessoa vê o que quebraria ANTES de salvar.
 */
export function EditorTurno({
  detalhe,
  celula,
  turnos,
  fechar,
  simular,
  aplicar,
}: {
  detalhe: EscalaDetalhe;
  celula: Celula | null;
  turnos: Map<string, Turno>;
  fechar: () => void;
  simular: (m: Mudanca[]) => Promise<AlteracaoSimulada | null>;
  aplicar: (m: Mudanca[]) => Promise<void>;
}) {
  return (
    <Modal aberto={celula !== null} fechar={fechar} titulo={celula ? tituloDe(detalhe, celula) : ""} largura="max-w-2xl">
      {celula && <Conteudo key={chave(celula.pessoa, celula.data)} detalhe={detalhe} celula={celula} turnos={turnos} fechar={fechar} simular={simular} aplicar={aplicar} />}
    </Modal>
  );
}

function tituloDe(d: EscalaDetalhe, c: Celula) {
  const p = d.pessoas.find((x) => x.id === c.pessoa);
  return `${p ? primeiroNome(p.nome) : ""} · ${diaCompleto(c.data)}`;
}

function Conteudo({
  detalhe,
  celula,
  turnos,
  fechar,
  simular,
  aplicar,
}: {
  detalhe: EscalaDetalhe;
  celula: Celula;
  turnos: Map<string, Turno>;
  fechar: () => void;
  simular: (m: Mudanca[]) => Promise<AlteracaoSimulada | null>;
  aplicar: (m: Mudanca[]) => Promise<void>;
}) {
  const pessoa = detalhe.pessoas.find((p) => p.id === celula.pessoa)!;
  const atual = turnos.get(chave(celula.pessoa, celula.data)) ?? null;
  const funcoesDaPessoa = detalhe.funcoes.filter((f) => pessoa.funcoes.includes(f.id));
  const [funcaoId, setFuncaoId] = useState<number>(atual?.funcaoId ?? funcoesDaPessoa[0]?.id ?? detalhe.funcoes[0]?.id);
  const [escolha, setEscolha] = useState<TurnoEntrada | null>(atual ? paraEntrada(atual) : null);
  const [resposta, setResposta] = useState<{ k: string; r: AlteracaoSimulada | null } | null>(null);
  const [salvando, setSalvando] = useState(false);
  const pedido = useRef(0);
  const editavel = detalhe.editavel;
  const proposta: TurnoEntrada | null = escolha ? { ...escolha, funcaoId } : null;
  const mudou = JSON.stringify(proposta) !== JSON.stringify(atual ? paraEntrada(atual) : null);
  const mudanca: Mudanca = { funcionarioId: celula.pessoa, data: celula.data, turno: proposta };
  const k = JSON.stringify(proposta);
  // Só mostra a conferência da escolha atual (não a da anterior).
  const previa = resposta?.k === k ? resposta.r : null;

  // Confere a escolha na API (o último pedido ganha).
  useEffect(() => {
    if (!editavel || !mudou) return;
    const n = ++pedido.current;
    const id = setTimeout(() => {
      simular([mudanca]).then((r) => n === pedido.current && setResposta({ k, r }));
    }, 150);
    return () => clearTimeout(id);
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [k]);

  const quebraria = mudou && previa?.novas.some((v) => v.gravidade === "BLOQUEIA");

  async function salvar() {
    setSalvando(true);
    await aplicar([mudanca]);
    setSalvando(false);
    fechar();
  }

  if (!editavel) {
    return (
      <div className="space-y-3 text-sm">
        {atual ? (
          <p className="font-mono text-2xl">
            {atual.inicio}–{atual.fim}
          </p>
        ) : (
          <p className="font-serif text-2xl text-folga">Folga</p>
        )}
        {atual?.intervaloInicio && (
          <p className="text-tinta-2">
            Intervalo às {atual.intervaloInicio} ({atual.intervaloMin} min) · {horas(atual.trabalhadoMin)} trabalhadas
          </p>
        )}
        <p className="text-tinta-3">Esta versão está publicada e não muda. Para ajustar, crie uma nova versão.</p>
      </div>
    );
  }

  return (
    <div className="space-y-5">
      {funcoesDaPessoa.length > 1 && (
        <fieldset>
          <legend className="mb-2 text-sm text-tinta-2">Função</legend>
          <div className="flex flex-wrap gap-2">
            {funcoesDaPessoa.map((f) => (
              <button
                key={f.id}
                type="button"
                aria-pressed={funcaoId === f.id}
                onClick={() => setFuncaoId(f.id)}
                className={`inline-flex items-center gap-2 rounded-full border px-3 py-1.5 text-sm ${funcaoId === f.id ? "border-tinta bg-tinta text-papel" : "border-linha-forte"}`}
              >
                <span className="size-2 rounded-full" style={{ background: f.cor }} />
                {f.nome}
              </button>
            ))}
          </div>
        </fieldset>
      )}

      <fieldset>
        <legend className="mb-2 text-sm text-tinta-2">Turno</legend>
        <div className="grid gap-2 sm:grid-cols-2">
          <button
            type="button"
            aria-pressed={escolha === null}
            onClick={() => setEscolha(null)}
            className={`hachura rounded-2xl border p-3 text-left transition ${escolha === null ? "border-folga ring-2 ring-folga/30" : "border-linha-forte"}`}
          >
            <span className="block font-serif text-xl text-folga">Folga</span>
            <span className="text-xs text-tinta-3">sem turno neste dia</span>
          </button>
          {detalhe.modelos.map((m) => {
            const igual = escolha?.inicio === m.inicio && escolha?.fim === m.fim && escolha?.intervaloInicio === m.intervaloInicio;
            return (
              <button
                key={m.id}
                type="button"
                aria-pressed={igual}
                onClick={() => setEscolha({ funcaoId, inicio: m.inicio, fim: m.fim, intervaloInicio: m.intervaloInicio, intervaloMin: m.intervaloMin })}
                className={`rounded-2xl border p-3 text-left transition ${igual ? "border-tinta bg-tinta text-papel" : "border-linha-forte hover:bg-papel-2"}`}
              >
                <span className="block text-sm font-medium">{m.nome}</span>
                <span className="font-mono text-sm">
                  {m.inicio}–{m.fim}
                </span>
                <span className={`block text-[11px] ${igual ? "text-papel/60" : "text-tinta-3"}`}>
                  {horas(m.trabalhadoMin)} · intervalo {m.intervaloMin} min{m.noturnoMin > 0 ? " · noturno" : ""}
                </span>
              </button>
            );
          })}
        </div>
      </fieldset>

      <div className={`rounded-2xl border p-4 text-sm ${!mudou ? "border-linha" : quebraria ? "border-perigo/30 bg-perigo-suave/50" : "border-ok/30 bg-ok-suave/50"}`} aria-live="polite">
        {!mudou ? (
          <p className="text-tinta-3">Escolha um turno ou folga para ver o efeito.</p>
        ) : !previa ? (
          <p className="text-tinta-3">Conferindo as regras…</p>
        ) : previa.novas.length === 0 ? (
          <p className="font-medium text-ok">✓ Nenhuma regra nova quebrada{previa.resolvidas > 0 ? ` e resolve ${previa.resolvidas} problema(s)` : ""}.</p>
        ) : (
          <ul className="space-y-1">
            {previa.novas.map((v, i) => (
              <li key={i} className={v.gravidade === "BLOQUEIA" ? "text-perigo" : "text-alerta"}>
                <b>{v.titulo}:</b> {v.mensagem}
              </li>
            ))}
          </ul>
        )}
        {mudou && previa && (
          <p className="mt-2 font-mono text-xs text-tinta-3">
            cobertura {previa.coberturaAntes.toFixed(1)}% → {previa.coberturaDepois.toFixed(1)}%
          </p>
        )}
      </div>

      <div className="flex flex-wrap justify-end gap-2">
        <Botao variante="secundario" onClick={fechar}>
          Cancelar
        </Botao>
        <Botao variante={quebraria ? "perigo" : "tinta"} onClick={salvar} disabled={!mudou} carregando={salvando}>
          {quebraria ? "Salvar mesmo assim" : "Salvar"}
        </Botao>
      </div>
      {quebraria && <p className="text-right text-xs text-tinta-3">O rascunho guarda, mas a escala só publica quando os itens em vermelho forem resolvidos.</p>}
    </div>
  );
}
