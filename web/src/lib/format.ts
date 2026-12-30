/*
 * Formatação em português do Brasil. Datas da API chegam como "2027-01-04"
 * (dia, sem hora): montamos a data no meio-dia local para o fuso nunca
 * "voltar" um dia.
 */

export function data(iso: string) {
  const [a, m, d] = iso.split("-").map(Number);
  return new Date(a, m - 1, d, 12);
}

export function isoDe(d: Date) {
  const m = String(d.getMonth() + 1).padStart(2, "0");
  const dia = String(d.getDate()).padStart(2, "0");
  return `${d.getFullYear()}-${m}-${dia}`;
}

export function somarDias(iso: string, dias: number) {
  const d = data(iso);
  d.setDate(d.getDate() + dias);
  return isoDe(d);
}

const SEMANA_CURTA = ["dom", "seg", "ter", "qua", "qui", "sex", "sáb"];
const SEMANA = ["domingo", "segunda", "terça", "quarta", "quinta", "sexta", "sábado"];
const MESES = ["jan", "fev", "mar", "abr", "mai", "jun", "jul", "ago", "set", "out", "nov", "dez"];

/** 0 = domingo ... 6 = sábado */
export const diaSemana = (iso: string) => data(iso).getDay();
export const ehDomingo = (iso: string) => diaSemana(iso) === 0;
export const semanaCurta = (iso: string) => SEMANA_CURTA[diaSemana(iso)];
export const semanaLonga = (iso: string) => SEMANA[diaSemana(iso)];

/** "04/01" */
export function diaMes(iso: string) {
  const d = data(iso);
  return `${String(d.getDate()).padStart(2, "0")}/${String(d.getMonth() + 1).padStart(2, "0")}`;
}

/** "4 jan" */
export function diaMesCurto(iso: string) {
  const d = data(iso);
  return `${d.getDate()} ${MESES[d.getMonth()]}`;
}

/** "seg, 4 de jan" */
export function diaCompleto(iso: string) {
  const d = data(iso);
  return `${SEMANA_CURTA[d.getDay()]}, ${d.getDate()} de ${MESES[d.getMonth()]}`;
}

/** "04/01/2027" */
export function dataBr(iso: string) {
  const d = data(iso);
  return `${diaMes(iso)}/${d.getFullYear()}`;
}

/** Data e hora de um instante ("2027-01-04T12:00:00Z"). */
export function quando(instante: string) {
  return new Date(instante).toLocaleString("pt-BR", { day: "2-digit", month: "2-digit", hour: "2-digit", minute: "2-digit" });
}

/** 504 → "8h24"; 480 → "8h" */
export function horas(min: number) {
  const sinal = min < 0 ? "-" : "";
  const m = Math.abs(Math.round(min));
  const h = Math.floor(m / 60);
  const r = m % 60;
  return `${sinal}${h}h${r ? String(r).padStart(2, "0") : ""}`;
}

/** 2520 → "42 h" */
export const horasSemana = (min: number) => `${Math.round((min / 60) * 10) / 10} h`.replace(".", ",");

const REAL = new Intl.NumberFormat("pt-BR", { style: "currency", currency: "BRL" });
const REAL_INTEIRO = new Intl.NumberFormat("pt-BR", { style: "currency", currency: "BRL", maximumFractionDigits: 0 });

export const reais = (centavos: number) => REAL.format(centavos / 100);
export const reaisInteiros = (centavos: number) => REAL_INTEIRO.format(centavos / 100);

export const pct = (v: number, casas = 0) => `${v.toFixed(casas).replace(".", ",")}%`;

/** "07:30" → 450 */
export function minutos(hhmm: string) {
  const [h, m] = hhmm.split(":").map(Number);
  return h * 60 + m;
}

/** 450 → "07:30" */
export function hhmm(min: number) {
  const m = ((min % 1440) + 1440) % 1440;
  return `${String(Math.floor(m / 60)).padStart(2, "0")}:${String(m % 60).padStart(2, "0")}`;
}

/** Fim do turno em minutos (passa da meia-noite → soma 24 h). */
export function fimMin(inicio: string, fim: string) {
  const i = minutos(inicio);
  const f = minutos(fim);
  return f <= i ? f + 1440 : f;
}

export function primeiroNome(nome: string) {
  return nome.trim().split(/\s+/)[0];
}

export function iniciais(nome: string) {
  const p = nome.trim().split(/\s+/);
  return ((p[0]?.[0] ?? "") + (p.length > 1 ? p[p.length - 1][0] : "")).toUpperCase();
}
