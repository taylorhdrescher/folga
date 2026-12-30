"use client";

import { AnimatePresence, motion } from "motion/react";
import { useState } from "react";

/*
 * As regras que o Folga confere, cada uma com um exemplo visual do que
 * ele pega. "Bloqueia" = a escala não publica; "avisa" = mostra o alerta.
 */

type Regra = { id: string; titulo: string; base: string; tipo: "bloqueia" | "avisa"; texto: string; exemplo: React.ReactNode };

const DIAS = ["S", "T", "Q", "Q", "S", "S", "D"];

function Celula({ tipo, rotulo }: { tipo: "turno" | "folga" | "erro" | "vazio"; rotulo?: string }) {
  const estilo = {
    turno: "bg-tinta text-papel/80 border-tinta",
    folga: "hachura border-folga/40 text-folga",
    erro: "bg-perigo text-white border-perigo shadow-[0_0_0_4px_rgb(212_47_37/0.18)]",
    vazio: "border-linha text-tinta-3",
  }[tipo];
  return <div className={`grid h-10 place-items-center rounded-lg border font-mono text-[10px] font-semibold ${estilo}`}>{rotulo}</div>;
}

function Semana({ dias, titulo }: { dias: ("turno" | "folga" | "erro")[]; titulo?: string }) {
  return (
    <div>
      {titulo && <p className="mb-1.5 text-[11px] text-tinta-3">{titulo}</p>}
      <div className="grid grid-cols-7 gap-1">
        {dias.map((d, i) => (
          <div key={i} className="space-y-1">
            <p className={`text-center text-[10px] ${i === 6 ? "text-folga" : "text-tinta-3"}`}>{DIAS[i]}</p>
            <Celula tipo={d} rotulo={d === "folga" ? "folga" : d === "erro" ? "!" : ""} />
          </div>
        ))}
      </div>
    </div>
  );
}

function Barra({ partes }: { partes: { de: number; ate: number; cor: string; rotulo: string }[] }) {
  // Linha do tempo de 36 h (das 06:00 de um dia às 18:00 do outro).
  return (
    <div className="relative h-16 rounded-xl border border-linha bg-papel">
      {partes.map((p) => (
        <div
          key={p.rotulo}
          className={`absolute top-2 bottom-2 grid place-items-center rounded-lg px-1 text-center text-[10px] font-semibold ${p.cor}`}
          style={{ left: `${(p.de / 36) * 100}%`, width: `${((p.ate - p.de) / 36) * 100}%` }}
        >
          {p.rotulo}
        </div>
      ))}
    </div>
  );
}

const REGRAS: Regra[] = [
  {
    id: "folgas",
    titulo: "Duas folgas por semana",
    base: "EC 141/2026 · art. 7º, XV, CF",
    tipo: "bloqueia",
    texto: "Com a nova jornada, toda semana tem dois descansos remunerados. Se alguém ficar com só uma folga, a escala não publica.",
    exemplo: (
      <div className="space-y-4">
        <Semana titulo="Ana · certo" dias={["turno", "turno", "folga", "turno", "turno", "turno", "folga"]} />
        <Semana titulo="Bruno · 6 turnos na semana" dias={["turno", "turno", "turno", "turno", "turno", "erro", "folga"]} />
      </div>
    ),
  },
  {
    id: "domingo",
    titulo: "Domingo livre a cada 3 semanas",
    base: "Lei 10.101/2000, art. 6º (comércio)",
    tipo: "bloqueia",
    texto: "No comércio, ninguém trabalha 3 domingos seguidos. O Folga também reparte os domingos de forma justa entre a equipe.",
    exemplo: (
      <div className="space-y-3">
        <Semana titulo="semana 1" dias={["turno", "folga", "turno", "turno", "turno", "folga", "turno"]} />
        <Semana titulo="semana 2" dias={["turno", "turno", "folga", "turno", "folga", "turno", "turno"]} />
        <Semana titulo="semana 3 · 3º domingo seguido" dias={["folga", "turno", "turno", "turno", "folga", "turno", "erro"]} />
      </div>
    ),
  },
  {
    id: "interjornada",
    titulo: "11 h entre um turno e outro",
    base: "CLT, art. 66 · Súmula 110 TST",
    tipo: "bloqueia",
    texto: "Fechou a loja às 22:00? Só volta depois das 09:00. Depois da folga, o descanso soma: 24 h + 11 h.",
    exemplo: (
      <div className="space-y-3">
        <Barra
          partes={[
            { de: 7, ate: 16, cor: "bg-tinta text-papel", rotulo: "13:00–22:00" },
            { de: 16, ate: 25, cor: "bg-perigo-suave text-perigo border border-perigo/40", rotulo: "só 9 h" },
            { de: 25, ate: 34, cor: "bg-perigo text-white", rotulo: "07:00" },
          ]}
        />
        <p className="text-xs text-tinta-3">Fechamento seguido de abertura: o Folga recusa e sugere outro turno.</p>
      </div>
    ),
  },
  {
    id: "setimo",
    titulo: "Nada de 7 dias seguidos",
    base: "OJ 410 SDI-1 TST",
    tipo: "bloqueia",
    texto: "O descanso tem que vir no máximo depois do 6º dia de trabalho, contando a escala anterior. Virada de semana não engana.",
    exemplo: (
      <div className="grid grid-cols-7 gap-1">
        {["turno", "turno", "turno", "turno", "turno", "turno", "erro"].map((t, i) => (
          <div key={i} className="space-y-1">
            <p className="text-center font-mono text-[10px] text-tinta-3">{i + 1}º</p>
            <Celula tipo={t as "turno" | "erro"} rotulo={t === "erro" ? "7º" : ""} />
          </div>
        ))}
      </div>
    ),
  },
  {
    id: "menor",
    titulo: "Menor aprendiz protegido",
    base: "CLT, arts. 404, 413 e 432",
    tipo: "bloqueia",
    texto: "Aprendiz: até 6 h por dia. Menor de 18: nada entre 22:00 e 05:00 e nada de hora extra.",
    exemplo: (
      <div className="space-y-3">
        <Barra
          partes={[
            { de: 2, ate: 8, cor: "bg-tinta text-papel", rotulo: "08:00–14:00 ✓" },
            { de: 13, ate: 17, cor: "bg-perigo text-white", rotulo: "19:00–23:00" },
            { de: 16, ate: 23, cor: "hachura-cinza text-tinta-3 border border-dashed border-linha-forte", rotulo: "noite" },
          ]}
        />
        <p className="text-xs text-tinta-3">Turno que entra na noite fica vermelho na hora de arrastar.</p>
      </div>
    ),
  },
  {
    id: "feriado",
    titulo: "Feriado no comércio",
    base: "Lei 10.101/2000, art. 6º-A · Lei 605/1949",
    tipo: "avisa",
    texto: "Trabalhar no feriado pede convenção coletiva. Sem folga compensatória na semana, o dia sai em dobro: o custo já aparece na conta.",
    exemplo: (
      <div className="space-y-3">
        <div className="grid grid-cols-7 gap-1">
          {["turno", "turno", "turno", "turno", "turno", "folga", "folga"].map((t, i) => (
            <div key={i} className="space-y-1">
              <p className={`text-center text-[10px] ${i === 4 ? "font-semibold text-alerta" : "text-tinta-3"}`}>{i === 4 ? "1º jan" : DIAS[i]}</p>
              <div className={i === 4 ? "rounded-lg ring-2 ring-alerta ring-offset-2 ring-offset-cartao" : ""}>
                <Celula tipo={t as "turno" | "folga"} rotulo={t === "folga" ? "folga" : i === 4 ? "×2" : ""} />
              </div>
            </div>
          ))}
        </div>
        <p className="text-xs text-tinta-3">Alerta: confira a convenção da sua categoria.</p>
      </div>
    ),
  },
];

export function Regras() {
  const [ativa, setAtiva] = useState(REGRAS[0].id);
  const regra = REGRAS.find((r) => r.id === ativa)!;
  return (
    <div className="grid gap-6 lg:grid-cols-[0.9fr_1.1fr]">
      <div role="tablist" aria-label="Regras" className="space-y-1">
        {REGRAS.map((r, i) => (
          <button
            key={r.id}
            role="tab"
            aria-selected={r.id === ativa}
            onClick={() => setAtiva(r.id)}
            onMouseEnter={() => setAtiva(r.id)}
            className="group relative flex w-full items-center gap-4 rounded-2xl px-4 py-3.5 text-left transition"
          >
            {r.id === ativa && <motion.span layoutId="regra-ativa" className="absolute inset-0 -z-10 rounded-2xl bg-cartao shadow-sm ring-1 ring-linha" />}
            <span className="font-mono text-xs text-tinta-3">{String(i + 1).padStart(2, "0")}</span>
            <span className="flex-1">
              <span className="block font-medium">{r.titulo}</span>
              <span className="block text-xs text-tinta-3">{r.base}</span>
            </span>
            <span
              className={`rounded-full px-2 py-0.5 text-[10px] font-semibold uppercase tracking-wider ${r.tipo === "bloqueia" ? "bg-perigo-suave text-perigo" : "bg-alerta-suave text-alerta"}`}
            >
              {r.tipo}
            </span>
          </button>
        ))}
      </div>
      <div className="relative min-h-[22rem] overflow-hidden rounded-[2rem] border border-linha bg-cartao p-6 sm:p-8" role="tabpanel">
        <AnimatePresence mode="wait">
          <motion.div
            key={regra.id}
            initial={{ opacity: 0, y: 14 }}
            animate={{ opacity: 1, y: 0 }}
            exit={{ opacity: 0, y: -10 }}
            transition={{ duration: 0.25 }}
          >
            <p className="font-serif text-3xl leading-tight">{regra.titulo}</p>
            <p className="mt-2 max-w-md text-sm text-tinta-2">{regra.texto}</p>
            <div className="mt-6">{regra.exemplo}</div>
          </motion.div>
        </AnimatePresence>
      </div>
    </div>
  );
}
