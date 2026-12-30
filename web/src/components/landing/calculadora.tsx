"use client";

import { motion, useSpring, useTransform } from "motion/react";
import { useEffect, useState } from "react";
import { reais, reaisInteiros } from "@/lib/format";

/*
 * Quanto a redução da jornada custa para o seu negócio, em 3 números:
 *  - a hora de cada pessoa fica mais cara (o salário não pode cair, a hora
 *    é salário ÷ divisor; divisor = horas da semana × 5: 220, 210, 200);
 *  - as horas que somem da semana (equipe × diferença do teto);
 *  - cobrir isso com hora extra (+50%) ou contratar meio período.
 */

const SEMANAS_NO_MES = 4.345;

function Numero({ valor, formato }: { valor: number; formato: (v: number) => string }) {
  const mola = useSpring(valor, { stiffness: 140, damping: 22 });
  const texto = useTransform(mola, (v) => formato(v));
  useEffect(() => {
    mola.set(valor);
  }, [valor, mola]);
  return <motion.span className="num">{texto}</motion.span>;
}

function Deslizar({
  rotulo,
  valor,
  min,
  max,
  passo,
  mudar,
  mostrar,
}: {
  rotulo: string;
  valor: number;
  min: number;
  max: number;
  passo: number;
  mudar: (v: number) => void;
  mostrar: string;
}) {
  const progresso = ((valor - min) / (max - min)) * 100;
  return (
    <label className="block">
      <span className="flex items-baseline justify-between text-sm">
        <span className="text-tinta-2">{rotulo}</span>
        <span className="font-mono text-lg font-semibold">{mostrar}</span>
      </span>
      <input
        type="range"
        min={min}
        max={max}
        step={passo}
        value={valor}
        onChange={(e) => mudar(Number(e.target.value))}
        className="mt-3 h-2 w-full cursor-pointer appearance-none rounded-full bg-papel-3 accent-folga [&::-webkit-slider-thumb]:size-5 [&::-webkit-slider-thumb]:appearance-none [&::-webkit-slider-thumb]:rounded-full [&::-webkit-slider-thumb]:border-4 [&::-webkit-slider-thumb]:border-cartao [&::-webkit-slider-thumb]:bg-folga [&::-webkit-slider-thumb]:shadow-[0_2px_10px_rgb(255_79_31/0.5)]"
        style={{ background: `linear-gradient(to right, var(--color-folga) ${progresso}%, var(--color-papel-3) ${progresso}%)` }}
      />
    </label>
  );
}

export function Calculadora() {
  const [pessoas, setPessoas] = useState(10);
  const [salario, setSalario] = useState(2200);
  const [de, setDe] = useState(44);
  const [para, setPara] = useState(40);

  const alvo = Math.min(para, de - 2);
  const horaAntes = (salario * 100) / (de * 5);
  const horaDepois = (salario * 100) / (alvo * 5);
  const aumento = (horaDepois / horaAntes - 1) * 100;
  const horasSomem = pessoas * (de - alvo);
  const extraMes = horasSomem * SEMANAS_NO_MES * horaDepois * 1.5;
  const contratar = Math.ceil(horasSomem / 30);
  // Meio período de 30 h: salário proporcional ao valor da hora (divisor 150).
  const contratarMes = contratar * horaDepois * 30 * 5;

  return (
    <div className="grid gap-6 lg:grid-cols-[1fr_1.15fr]">
      <div className="space-y-7 rounded-[2rem] border border-linha bg-cartao p-6 sm:p-8">
        <Deslizar rotulo="Pessoas na equipe" valor={pessoas} min={2} max={60} passo={1} mudar={setPessoas} mostrar={String(pessoas)} />
        <Deslizar
          rotulo="Salário médio"
          valor={salario}
          min={1600}
          max={6000}
          passo={50}
          mudar={setSalario}
          mostrar={reaisInteiros(salario * 100)}
        />
        <div className="grid grid-cols-2 gap-3">
          {[
            { rotulo: "Contrato hoje", valor: de, opcoes: [44, 42], mudar: setDe },
            { rotulo: "Vai para", valor: alvo, opcoes: [42, 40], mudar: setPara },
          ].map((g) => (
            <fieldset key={g.rotulo}>
              <legend className="mb-2 text-sm text-tinta-2">{g.rotulo}</legend>
              <div className="flex gap-1 rounded-full bg-papel-2 p-1">
                {g.opcoes.map((o) => (
                  <button
                    key={o}
                    type="button"
                    aria-pressed={g.valor === o}
                    disabled={g.rotulo === "Vai para" && o >= de}
                    onClick={() => g.mudar(o)}
                    className={`flex-1 rounded-full py-2 font-mono text-sm font-semibold transition disabled:opacity-30 ${g.valor === o ? "bg-tinta text-papel" : "text-tinta-2 hover:text-tinta"}`}
                  >
                    {o} h
                  </button>
                ))}
              </div>
            </fieldset>
          ))}
        </div>
        <p className="text-xs leading-relaxed text-tinta-3">
          Conta simplificada, sem encargos. O valor da hora usa o divisor da jornada (horas da semana × 5), como a Justiça do Trabalho calcula.
        </p>
      </div>

      <div className="grid gap-3 sm:grid-cols-2">
        <div className="rounded-[2rem] bg-tinta p-6 text-papel sm:col-span-2 sm:p-8">
          <p className="text-sm text-papel/60">A hora de cada pessoa passa de</p>
          <p className="mt-2 flex flex-wrap items-baseline gap-x-3 font-serif text-5xl sm:text-6xl">
            <Numero valor={horaAntes} formato={reais} />
            <span className="text-3xl text-papel/40">→</span>
            <span className="text-folga-2">
              <Numero valor={horaDepois} formato={reais} />
            </span>
          </p>
          <p className="mt-3 font-mono text-sm text-papel/70">
            +<Numero valor={aumento} formato={(v) => v.toFixed(1).replace(".", ",")} />% por hora trabalhada, mesmo salário
          </p>
        </div>
        <div className="rounded-[2rem] border border-linha bg-cartao p-6">
          <p className="text-sm text-tinta-2">Horas que somem da semana</p>
          <p className="mt-2 font-serif text-5xl">
            <Numero valor={horasSomem} formato={(v) => `${Math.round(v)} h`} />
          </p>
          <p className="mt-2 text-xs text-tinta-3">o balcão continua aberto no mesmo horário</p>
        </div>
        <div className="rounded-[2rem] border border-linha bg-cartao p-6">
          <p className="text-sm text-tinta-2">Cobrir com hora extra (+50%)</p>
          <p className="mt-2 font-serif text-5xl text-perigo">
            <Numero valor={extraMes} formato={(v) => reaisInteiros(v)} />
          </p>
          <p className="mt-2 text-xs text-tinta-3">por mês · e hora extra todo dia vira passivo trabalhista</p>
        </div>
        <div className="rounded-[2rem] border border-folga/30 bg-folga-suave/60 p-6 sm:col-span-2">
          <p className="text-sm text-tinta-2">Ou reorganizar e contratar meio período</p>
          <p className="mt-2 flex flex-wrap items-baseline gap-x-3 font-serif text-4xl sm:text-5xl">
            <Numero valor={contratar} formato={(v) => `${Math.round(v)} pessoa${Math.round(v) === 1 ? "" : "s"} de 30 h`} />
            <span className="font-mono text-base text-tinta-2">
              ≈ <Numero valor={contratarMes} formato={(v) => reaisInteiros(v)} />
              /mês
            </span>
          </p>
          <p className="mt-2 text-xs text-tinta-2">
            O Folga faz essa conta com a <b>sua</b> cobertura de verdade: mostra onde estão os buracos, que turno a nova pessoa faria e quanto custa cada cenário.
          </p>
        </div>
      </div>
    </div>
  );
}
