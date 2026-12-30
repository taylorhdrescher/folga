import { IconeSeta } from "@/components/icones";
import { diaCompleto, primeiroNome } from "@/lib/format";
import type { Turno } from "@/lib/types";

/*
 * Antes → depois de uma troca, dia a dia: o que cada pessoa fazia e o que
 * passa a fazer. Folga aparece hachurada, como na grade.
 */

function Celula({ t }: { t: Turno | undefined }) {
  return t ? (
    <span className="block whitespace-nowrap rounded-lg bg-tinta px-1.5 py-1 text-center font-mono text-[11px] tracking-tight text-papel">
      {t.inicio}–{t.fim}
    </span>
  ) : (
    <span className="hachura block rounded-lg px-2 py-1 text-center text-[11px] font-semibold text-folga">folga</span>
  );
}

export function AntesDepois({
  datas,
  pessoas,
  antes,
  depois,
}: {
  datas: string[];
  pessoas: { id: number; nome: string }[];
  antes: Turno[];
  depois: Turno[];
}) {
  const achar = (lista: Turno[], p: number, d: string) => lista.find((t) => t.funcionarioId === p && t.data === d);
  return (
    <div className="space-y-3">
      {datas.map((d) => (
        <div key={d}>
          <p className="mb-1.5 text-xs font-medium text-tinta-2">{diaCompleto(d)}</p>
          <div className="grid grid-cols-[5.5rem_1fr_auto_1fr] items-center gap-x-2 gap-y-1.5">
            {pessoas.map((p) => (
              <div key={p.id} className="contents">
                <span className="truncate text-xs">{primeiroNome(p.nome)}</span>
                <span className="opacity-60">
                  <Celula t={achar(antes, p.id, d)} />
                </span>
                <IconeSeta className="size-3.5 text-tinta-3" />
                <Celula t={achar(depois, p.id, d)} />
              </div>
            ))}
          </div>
        </div>
      ))}
    </div>
  );
}
