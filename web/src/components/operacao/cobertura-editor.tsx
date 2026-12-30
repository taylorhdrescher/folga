"use client";

import { useEffect, useMemo, useRef, useState } from "react";
import { Botao, useAviso } from "@/components/ui";
import { ApiError, put } from "@/lib/api";
import type { CoberturaItem, DiaCobertura, Funcao } from "@/lib/types";

/*
 * Cobertura mínima como uma grade para "pintar": linhas = dias, colunas =
 * horas, o número = quantas pessoas daquela função precisam estar lá.
 * Escolha o pincel (0 a 6), aperte e arraste. Ao salvar, cada sequência de
 * horas com o mesmo número vira um intervalo (ex.: 2 pessoas das 08h às 12h).
 */

const DIAS: { d: DiaCobertura; r: string }[] = [
  { d: "SEG", r: "seg" },
  { d: "TER", r: "ter" },
  { d: "QUA", r: "qua" },
  { d: "QUI", r: "qui" },
  { d: "SEX", r: "sex" },
  { d: "SAB", r: "sáb" },
  { d: "DOM", r: "dom" },
  { d: "FERIADO", r: "feriado" },
];
const HORAS = Array.from({ length: 24 }, (_, h) => h);
const PINCEIS = [0, 1, 2, 3, 4, 5, 6];

type Grade = Record<number, Record<DiaCobertura, number[]>>;

const minutos = (t: string) => {
  const [h, m] = t.split(":").map(Number);
  return h * 60 + m;
};

function vazia(): Record<DiaCobertura, number[]> {
  return Object.fromEntries(DIAS.map(({ d }) => [d, HORAS.map(() => 0)])) as Record<DiaCobertura, number[]>;
}

export function paraGrade(itens: CoberturaItem[], funcoes: Funcao[]): Grade {
  const g: Grade = {};
  for (const f of funcoes) g[f.id] = vazia();
  for (const i of itens) {
    const linha = g[i.funcaoId]?.[i.dia];
    if (!linha) continue;
    const ini = minutos(i.inicio);
    const fim = i.fim === "00:00" ? 1440 : minutos(i.fim);
    for (const h of HORAS) if (h * 60 < fim && (h + 1) * 60 > ini) linha[h] = Math.max(linha[h], i.quantidade);
  }
  return g;
}

export function paraItens(g: Grade): CoberturaItem[] {
  const itens: CoberturaItem[] = [];
  const hh = (h: number) => (h === 24 ? "00:00" : `${String(h).padStart(2, "0")}:00`);
  for (const [funcaoId, dias] of Object.entries(g)) {
    for (const { d } of DIAS) {
      const linha = dias[d];
      let h = 0;
      while (h < 24) {
        const q = linha[h];
        if (q === 0) {
          h++;
          continue;
        }
        let fim = h;
        while (fim < 24 && linha[fim] === q) fim++;
        itens.push({ funcaoId: Number(funcaoId), dia: d, inicio: hh(h), fim: hh(fim), quantidade: q });
        h = fim;
      }
    }
  }
  return itens;
}

const tom = (q: number) => (q === 0 ? "transparent" : `rgb(21 23 28 / ${Math.min(0.92, 0.18 + q * 0.14)})`);

export function EditorCobertura({ funcoes, itens, salvo }: { funcoes: Funcao[]; itens: CoberturaItem[]; salvo: (i: CoberturaItem[]) => void }) {
  const avisar = useAviso();
  const original = useMemo(() => paraGrade(itens, funcoes), [itens, funcoes]);
  const [grade, setGrade] = useState<Grade>(original);
  const [funcao, setFuncao] = useState(funcoes[0]?.id);
  const [pincel, setPincel] = useState(2);
  const [salvando, setSalvando] = useState(false);
  const pintando = useRef(false);
  const ultimo = useRef<{ d: DiaCobertura; h: number } | null>(null);
  const mudou = JSON.stringify(paraItens(grade)) !== JSON.stringify(paraItens(original));
  const total = paraItens(grade).length;

  useEffect(() => {
    const parar = () => (pintando.current = false);
    window.addEventListener("pointerup", parar);
    window.addEventListener("pointercancel", parar);
    return () => {
      window.removeEventListener("pointerup", parar);
      window.removeEventListener("pointercancel", parar);
    };
  }, []);

  /** Pinta a hora h; num arrasto rápido, preenche também as horas puladas desde a última. */
  function pintar(d: DiaCobertura, h: number) {
    const antes = ultimo.current;
    const de = antes && antes.d === d ? Math.min(antes.h, h) : h;
    const ate = antes && antes.d === d ? Math.max(antes.h, h) : h;
    ultimo.current = { d, h };
    setGrade((g) => {
      const linha = [...g[funcao][d]];
      for (let x = de; x <= ate; x++) linha[x] = pincel;
      return { ...g, [funcao]: { ...g[funcao], [d]: linha } };
    });
  }

  function emCima(e: React.PointerEvent) {
    if (!pintando.current) return;
    const el = document.elementFromPoint(e.clientX, e.clientY)?.closest<HTMLElement>("[data-hora]");
    if (el) pintar(el.dataset.dia as DiaCobertura, Number(el.dataset.hora));
  }

  function copiar(de: DiaCobertura, para: DiaCobertura[]) {
    setGrade((g) => ({ ...g, [funcao]: { ...g[funcao], ...Object.fromEntries(para.map((d) => [d, [...g[funcao][de]]])) } }));
  }

  async function salvar() {
    setSalvando(true);
    try {
      const r = await put<CoberturaItem[]>("/api/cobertura", { itens: paraItens(grade) });
      salvo(r);
      avisar("Cobertura salva. A próxima escala gerada já usa.");
    } catch (e) {
      avisar(e instanceof ApiError ? e.message : "Não deu para salvar.", "erro");
    } finally {
      setSalvando(false);
    }
  }

  if (!funcao) return <p className="text-sm text-tinta-2">Crie uma função primeiro.</p>;
  const f = funcoes.find((x) => x.id === funcao)!;

  return (
    <div className="space-y-4">
      <div className="flex flex-wrap items-center gap-2">
        {funcoes.map((x) => (
          <button
            key={x.id}
            type="button"
            aria-pressed={funcao === x.id}
            onClick={() => setFuncao(x.id)}
            className={`inline-flex items-center gap-2 rounded-full border px-3 py-1.5 text-sm ${funcao === x.id ? "border-tinta bg-tinta text-papel" : "border-linha-forte hover:bg-papel-2"}`}
          >
            <span className="size-2 rounded-full" style={{ background: x.cor }} />
            {x.nome}
          </button>
        ))}
      </div>

      <div className="flex flex-wrap items-center gap-3 rounded-2xl bg-papel-2 p-2 pl-4">
        <span className="text-xs text-tinta-2">pincel · pessoas</span>
        <div className="flex gap-1" role="radiogroup" aria-label="Quantas pessoas pintar">
          {PINCEIS.map((q) => (
            <button
              key={q}
              type="button"
              role="radio"
              aria-checked={pincel === q}
              onClick={() => setPincel(q)}
              className={`grid size-9 place-items-center rounded-xl border font-mono text-sm transition ${pincel === q ? "scale-110 border-folga ring-2 ring-folga/40" : "border-linha-forte"}`}
              style={{ background: q === 0 ? "var(--color-cartao)" : tom(q), color: q >= 3 ? "var(--color-papel)" : undefined }}
            >
              {q === 0 ? "×" : q}
            </button>
          ))}
        </div>
        <div className="ml-auto flex flex-wrap gap-1.5">
          <Botao variante="fantasma" className="min-h-8 px-3 text-xs" onClick={() => copiar("SEG", ["TER", "QUA", "QUI", "SEX"])}>
            Segunda → dias úteis
          </Botao>
          <Botao variante="fantasma" className="min-h-8 px-3 text-xs" onClick={() => copiar("DOM", ["FERIADO"])}>
            Domingo → feriado
          </Botao>
        </div>
      </div>

      <div className="rolagem-fina overflow-x-auto rounded-3xl border border-linha bg-cartao p-3 sm:p-4">
        <div
          className="grid min-w-[46rem] select-none gap-[3px]"
          style={{ gridTemplateColumns: `4.5rem repeat(24, minmax(0, 1fr))`, touchAction: "none" }}
          onPointerMove={emCima}
        >
          <span />
          {HORAS.map((h) => (
            <span key={h} className="text-center font-mono text-[9px] text-tinta-3">
              {h % 2 === 0 ? `${h}h` : ""}
            </span>
          ))}
          {DIAS.map(({ d, r }) => (
            <div key={d} className="contents">
              <span className={`self-center text-xs font-medium ${d === "DOM" || d === "FERIADO" ? "text-folga" : "text-tinta-2"}`}>{r}</span>
              {HORAS.map((h) => {
                const q = grade[funcao][d][h];
                return (
                  <button
                    key={h}
                    type="button"
                    data-dia={d}
                    data-hora={h}
                    aria-label={`${r} ${h}h: ${q} pessoa(s) de ${f.nome}`}
                    onPointerDown={(e) => {
                      e.preventDefault();
                      pintando.current = true;
                      ultimo.current = null;
                      pintar(d, h);
                    }}
                    className={`grid aspect-square min-h-6 place-items-center rounded-[5px] border font-mono text-[10px] transition-colors ${q === 0 ? "border-linha bg-papel/60" : "border-transparent"}`}
                    style={{ background: q ? tom(q) : undefined, color: q >= 3 ? "var(--color-papel)" : "var(--color-tinta)" }}
                  >
                    {q || ""}
                  </button>
                );
              })}
            </div>
          ))}
        </div>
      </div>

      <div className="flex flex-wrap items-center justify-between gap-3">
        <p className="text-xs text-tinta-3">
          {total} intervalo(s) · &quot;feriado&quot; vale para os dias de feriado (se a loja abrir). Linhas vazias = loja fechada para essa função.
        </p>
        <div className="flex gap-2">
          {mudou && (
            <Botao variante="secundario" onClick={() => setGrade(original)}>
              Desfazer
            </Botao>
          )}
          <Botao variante="tinta" onClick={salvar} disabled={!mudou} carregando={salvando}>
            Salvar cobertura
          </Botao>
        </div>
      </div>
    </div>
  );
}
