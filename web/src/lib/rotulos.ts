import type { StatusEscala, StatusTroca } from "./types";

export const STATUS_ESCALA: Record<StatusEscala, { rotulo: string; cor: string }> = {
  RASCUNHO: { rotulo: "Rascunho", cor: "bg-alerta-suave text-alerta" },
  PUBLICADA: { rotulo: "Publicada", cor: "bg-ok-suave text-ok" },
  SUBSTITUIDA: { rotulo: "Substituída", cor: "bg-papel-2 text-tinta-3" },
};

export const STATUS_TROCA: Record<StatusTroca, string> = {
  PENDENTE_COLEGA: "bg-alerta-suave text-alerta",
  PENDENTE_GERENTE: "bg-folga-suave text-folga",
  APROVADA: "bg-ok-suave text-ok",
  RECUSADA: "bg-perigo-suave text-perigo",
  CANCELADA: "bg-papel-2 text-tinta-3",
};

export const DIAS_SEMANA = [
  { n: 1, curto: "seg", longo: "Segunda" },
  { n: 2, curto: "ter", longo: "Terça" },
  { n: 3, curto: "qua", longo: "Quarta" },
  { n: 4, curto: "qui", longo: "Quinta" },
  { n: 5, curto: "sex", longo: "Sexta" },
  { n: 6, curto: "sáb", longo: "Sábado" },
  { n: 7, curto: "dom", longo: "Domingo" },
];
