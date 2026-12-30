"use client";

import { motion } from "motion/react";
import { usePathname, useRouter, useSearchParams } from "next/navigation";
import { Suspense, useState } from "react";
import { IconeLixo, IconeLua, IconeMais } from "@/components/icones";
import { EditorCobertura } from "@/components/operacao/cobertura-editor";
import { Botao, Campo, Cartao, Erro, Esqueleto, estiloCampo, Modal, Titulo, useAviso } from "@/components/ui";
import { ApiError, del, post, put } from "@/lib/api";
import { dataBr, horas, minutos, semanaLonga } from "@/lib/format";
import type { CoberturaItem, Feriado, Funcao, Modelo } from "@/lib/types";
import { useSessao } from "@/lib/sessao";
import { useApi } from "@/lib/use-api";

const ABAS = [
  { id: "funcoes", r: "Funções" },
  { id: "turnos", r: "Turnos" },
  { id: "cobertura", r: "Cobertura" },
  { id: "feriados", r: "Feriados" },
] as const;
type Aba = (typeof ABAS)[number]["id"];

const CORES = ["#f59e0b", "#22c55e", "#7c5cff", "#2f5bff", "#ef4444", "#14b8a6", "#ec4899", "#64748b"];

const msg = (e: unknown) => (e instanceof ApiError ? e.message : "Algo deu errado.");

// ------------------------------------------------------------------ Funções

function Funcoes() {
  const avisar = useAviso();
  const { dados, erro, recarregar } = useApi<Funcao[]>("/api/funcoes");
  const [nome, setNome] = useState("");
  const [cor, setCor] = useState(CORES[3]);

  async function criar(e: React.FormEvent) {
    e.preventDefault();
    try {
      await post("/api/funcoes", { nome, cor });
      setNome("");
      recarregar();
    } catch (err) {
      avisar(msg(err), "erro");
    }
  }

  async function mudar(f: Funcao, dados: Partial<Funcao>) {
    try {
      await put(`/api/funcoes/${f.id}`, { nome: f.nome, cor: f.cor, ...dados });
      recarregar();
    } catch (err) {
      avisar(msg(err), "erro");
    }
  }

  async function apagar(f: Funcao) {
    try {
      await del(`/api/funcoes/${f.id}`);
      recarregar();
    } catch (err) {
      avisar(msg(err), "erro");
    }
  }

  if (erro) return <Erro mensagem={erro.message} tentar={recarregar} />;
  if (!dados) return <Esqueleto className="h-48" />;
  return (
    <div className="grid gap-4 lg:grid-cols-[1fr_22rem]">
      <ul className="space-y-2">
        {dados.map((f) => (
          <li key={f.id}>
            <Cartao className="flex flex-wrap items-center gap-3 p-3 pl-4">
              <span className="size-4 rounded-full" style={{ background: f.cor }} />
              <input
                defaultValue={f.nome}
                aria-label="Nome da função"
                onBlur={(e) => e.target.value.trim() && e.target.value !== f.nome && mudar(f, { nome: e.target.value.trim() })}
                className="min-w-0 flex-1 rounded-lg bg-transparent px-2 py-1 font-medium outline-none hover:bg-papel-2 focus:bg-papel-2"
              />
              <div className="flex gap-1">
                {CORES.map((c) => (
                  <button
                    key={c}
                    type="button"
                    aria-label={`Cor ${c}`}
                    aria-pressed={f.cor === c}
                    onClick={() => mudar(f, { cor: c })}
                    className={`size-5 rounded-full transition ${f.cor === c ? "ring-2 ring-tinta ring-offset-2 ring-offset-cartao" : "hover:scale-110"}`}
                    style={{ background: c }}
                  />
                ))}
              </div>
              <Botao variante="fantasma" className="min-h-8 px-2" onClick={() => apagar(f)} aria-label={`Apagar ${f.nome}`}>
                <IconeLixo className="size-4" />
              </Botao>
            </Cartao>
          </li>
        ))}
        {dados.length === 0 && <p className="text-sm text-tinta-2">Nenhuma função ainda. Exemplos: Caixa, Balcão, Cozinha, Estoque.</p>}
      </ul>
      <Cartao className="h-fit p-5">
        <form onSubmit={criar} className="space-y-3">
          <p className="font-serif text-2xl">Nova função</p>
          <Campo rotulo="Nome">{(p) => <input {...p} className={estiloCampo} value={nome} onChange={(e) => setNome(e.target.value)} placeholder="Cozinha" required maxLength={60} />}</Campo>
          <div className="flex flex-wrap gap-1.5">
            {CORES.map((c) => (
              <button
                key={c}
                type="button"
                aria-label={`Cor ${c}`}
                aria-pressed={cor === c}
                onClick={() => setCor(c)}
                className={`size-7 rounded-full ${cor === c ? "ring-2 ring-tinta ring-offset-2 ring-offset-cartao" : ""}`}
                style={{ background: c }}
              />
            ))}
          </div>
          <Botao type="submit" variante="tinta" className="w-full">
            <IconeMais className="size-4" /> Adicionar
          </Botao>
          <p className="text-xs text-tinta-3">A função define quem pode cobrir o quê. Quem sabe mais de uma função dá mais flexibilidade ao gerador.</p>
        </form>
      </Cartao>
    </div>
  );
}

// ------------------------------------------------------------------ Turnos

function Linha({ m }: { m: Pick<Modelo, "inicio" | "fim" | "intervaloInicio" | "intervaloMin"> }) {
  const ini = minutos(m.inicio);
  let fim = minutos(m.fim);
  if (fim <= ini) fim += 1440;
  const pctDe = (v: number) => `${(v / 1440) * 100}%`;
  const intIni = m.intervaloInicio ? minutos(m.intervaloInicio) : null;
  return (
    <div className="relative h-3 overflow-hidden rounded-full bg-papel-2">
      {/* noite: 22h às 5h */}
      <span className="absolute inset-y-0 left-0 bg-tinta/5" style={{ width: pctDe(300) }} />
      <span className="absolute inset-y-0 right-0 bg-tinta/5" style={{ width: pctDe(120) }} />
      <motion.span
        className="absolute inset-y-0 rounded-full bg-tinta"
        initial={false}
        animate={{ left: pctDe(ini), width: pctDe(Math.min(fim, 1440) - ini) }}
        transition={{ type: "spring", stiffness: 200, damping: 26 }}
      />
      {fim > 1440 && <span className="absolute inset-y-0 left-0 rounded-full bg-tinta" style={{ width: pctDe(fim - 1440) }} />}
      {intIni !== null && m.intervaloMin > 0 && (
        <span className="absolute inset-y-0 bg-folga" style={{ left: pctDe(intIni), width: pctDe(m.intervaloMin) }} />
      )}
    </div>
  );
}

function FormModelo({ modelo, fechar, salvo }: { modelo: Modelo | null; fechar: () => void; salvo: () => void }) {
  const [f, setF] = useState({
    nome: modelo?.nome ?? "",
    inicio: modelo?.inicio ?? "08:00",
    fim: modelo?.fim ?? "17:24",
    intervaloInicio: modelo?.intervaloInicio ?? "12:00",
    intervaloMin: modelo?.intervaloMin ?? 60,
  });
  const [erro, setErro] = useState<string | null>(null);
  const [salvando, setSalvando] = useState(false);
  const muda = (k: keyof typeof f) => (e: React.ChangeEvent<HTMLInputElement>) => setF({ ...f, [k]: k === "intervaloMin" ? Number(e.target.value) : e.target.value });

  async function enviar(e: React.FormEvent) {
    e.preventDefault();
    setSalvando(true);
    setErro(null);
    try {
      const corpo = { ...f, intervaloInicio: f.intervaloMin > 0 ? f.intervaloInicio : null };
      if (modelo) await put(`/api/turnos/${modelo.id}`, corpo);
      else await post("/api/turnos", corpo);
      salvo();
    } catch (err) {
      setErro(msg(err));
    } finally {
      setSalvando(false);
    }
  }

  let duracao = minutos(f.fim) - minutos(f.inicio);
  if (duracao <= 0) duracao += 1440;
  const trabalhado = duracao - (f.intervaloMin || 0);

  return (
    <form onSubmit={enviar} className="space-y-4">
      <Campo rotulo="Nome">{(p) => <input {...p} className={estiloCampo} value={f.nome} onChange={muda("nome")} placeholder="Abertura" required maxLength={60} autoFocus />}</Campo>
      <div className="grid grid-cols-2 gap-3">
        <Campo rotulo="Entrada">{(p) => <input {...p} type="time" className={`${estiloCampo} font-mono`} value={f.inicio} onChange={muda("inicio")} required />}</Campo>
        <Campo rotulo="Saída">{(p) => <input {...p} type="time" className={`${estiloCampo} font-mono`} value={f.fim} onChange={muda("fim")} required />}</Campo>
        <Campo rotulo="Intervalo começa">
          {(p) => <input {...p} type="time" className={`${estiloCampo} font-mono`} value={f.intervaloInicio} onChange={muda("intervaloInicio")} disabled={!f.intervaloMin} />}
        </Campo>
        <Campo rotulo="Intervalo (min)">{(p) => <input {...p} type="number" min={0} max={300} step={5} className={`${estiloCampo} font-mono`} value={f.intervaloMin} onChange={muda("intervaloMin")} />}</Campo>
      </div>
      <div className="space-y-2 rounded-2xl bg-papel-2 p-3">
        <Linha m={{ ...f, intervaloInicio: f.intervaloMin ? f.intervaloInicio : null }} />
        <p className="font-mono text-xs text-tinta-2">
          {horas(Math.max(0, trabalhado))} trabalhadas · a lei pede {trabalhado > 360 ? "1 h a 2 h" : trabalhado > 240 ? "15 min" : "nenhum"} de intervalo (CLT 71)
        </p>
      </div>
      {erro && <p className="rounded-2xl bg-perigo-suave p-3 text-sm text-perigo">{erro}</p>}
      <div className="flex justify-end gap-2">
        <Botao type="button" variante="secundario" onClick={fechar}>
          Cancelar
        </Botao>
        <Botao type="submit" variante="tinta" carregando={salvando}>
          Salvar
        </Botao>
      </div>
    </form>
  );
}

function Turnos() {
  const avisar = useAviso();
  const { dados, erro, recarregar } = useApi<Modelo[]>("/api/turnos");
  const [aberto, setAberto] = useState<Modelo | null | "novo">(null);

  async function apagar(m: Modelo) {
    try {
      await del(`/api/turnos/${m.id}`);
      recarregar();
    } catch (err) {
      avisar(msg(err), "erro");
    }
  }

  if (erro) return <Erro mensagem={erro.message} tentar={recarregar} />;
  if (!dados) return <Esqueleto className="h-48" />;
  return (
    <div>
      <div className="mb-3 flex items-center justify-between gap-3">
        <p className="text-sm text-tinta-2">Os turnos que o gerador pode usar. Ele escolhe qual turno cada pessoa faz em cada dia.</p>
        <Botao variante="tinta" onClick={() => setAberto("novo")}>
          <IconeMais className="size-4" /> Novo turno
        </Botao>
      </div>
      <Cartao className="divide-y divide-linha">
        <div className="hidden grid-cols-[10rem_1fr_9rem_5rem] gap-4 px-5 py-2 font-mono text-[10px] text-tinta-3 md:grid">
          <span />
          <span className="flex justify-between">
            <span>0h</span>
            <span>6h</span>
            <span>12h</span>
            <span>18h</span>
            <span>24h</span>
          </span>
        </div>
        {dados.map((m) => (
          <div key={m.id} className="grid items-center gap-2 px-5 py-3 md:grid-cols-[10rem_1fr_9rem_5rem] md:gap-4">
            <button type="button" onClick={() => setAberto(m)} className="text-left">
              <p className="font-medium">{m.nome}</p>
              <p className="font-mono text-xs text-tinta-3">
                {m.inicio}–{m.fim}
              </p>
            </button>
            <Linha m={m} />
            <p className="flex items-center gap-1.5 font-mono text-xs text-tinta-2">
              {horas(m.trabalhadoMin)}
              {m.noturnoMin > 0 && (
                <span className="inline-flex items-center gap-1 text-azul" title="Tem hora noturna (22h às 5h): adicional de 20% e hora de 52 min 30 s">
                  <IconeLua className="size-3.5" /> {horas(m.noturnoMin)}
                </span>
              )}
            </p>
            <div className="flex justify-end gap-1">
              <Botao variante="fantasma" className="min-h-8 px-2" onClick={() => apagar(m)} aria-label={`Apagar ${m.nome}`}>
                <IconeLixo className="size-4" />
              </Botao>
            </div>
          </div>
        ))}
        {dados.length === 0 && <p className="p-5 text-sm text-tinta-2">Nenhum turno ainda.</p>}
      </Cartao>
      <p className="mt-2 text-xs text-tinta-3">
        Barra preta = trabalho; laranja = intervalo; fundo mais escuro = horário noturno (22h às 5h, CLT 73).
      </p>
      <Modal aberto={aberto !== null} fechar={() => setAberto(null)} titulo={aberto === "novo" ? "Novo turno" : aberto ? `Editar ${aberto.nome}` : ""}>
        {aberto !== null && (
          <FormModelo
            key={aberto === "novo" ? "novo" : aberto.id}
            modelo={aberto === "novo" ? null : aberto}
            fechar={() => setAberto(null)}
            salvo={() => {
              setAberto(null);
              recarregar();
            }}
          />
        )}
      </Modal>
    </div>
  );
}

// ------------------------------------------------------------------ Cobertura

function Cobertura() {
  const { dados: funcoes } = useApi<Funcao[]>("/api/funcoes");
  const { dados: itens, setDados, erro, recarregar } = useApi<CoberturaItem[]>("/api/cobertura");
  if (erro) return <Erro mensagem={erro.message} tentar={recarregar} />;
  if (!funcoes || !itens) return <Esqueleto className="h-96" />;
  return <EditorCobertura key={JSON.stringify(itens)} funcoes={funcoes} itens={itens} salvo={setDados} />;
}

// ------------------------------------------------------------------ Feriados

function Feriados({ hoje }: { hoje: number }) {
  const avisar = useAviso();
  const [ano, setAno] = useState(hoje);
  const { dados, erro, recarregar } = useApi<Feriado[]>(`/api/feriados?ano=${ano}`);
  const [data, setData] = useState("");
  const [nome, setNome] = useState("");

  async function criar(e: React.FormEvent) {
    e.preventDefault();
    try {
      await post("/api/feriados", { data, nome });
      setData("");
      setNome("");
      recarregar();
    } catch (err) {
      avisar(msg(err), "erro");
    }
  }

  async function apagar(f: Feriado) {
    try {
      await del(`/api/feriados/${f.id}`);
      recarregar();
    } catch (err) {
      avisar(msg(err), "erro");
    }
  }

  if (erro) return <Erro mensagem={erro.message} tentar={recarregar} />;
  return (
    <div className="grid gap-4 lg:grid-cols-[1fr_22rem]">
      <Cartao className="p-2">
        <div className="flex items-center justify-between p-3">
          <p className="font-serif text-2xl">{ano}</p>
          <div className="flex gap-1">
            {[hoje, hoje + 1].map((a) => (
              <button
                key={a}
                type="button"
                aria-pressed={ano === a}
                onClick={() => setAno(a)}
                className={`rounded-full px-3 py-1 font-mono text-sm ${ano === a ? "bg-tinta text-papel" : "bg-papel-2"}`}
              >
                {a}
              </button>
            ))}
          </div>
        </div>
        {!dados ? (
          <Esqueleto className="h-64" />
        ) : (
          <ul className="divide-y divide-linha">
            {dados.map((f) => (
              <li key={`${f.data}-${f.nome}`} className="flex items-center gap-3 px-3 py-2.5 text-sm">
                <span className="w-24 font-mono text-xs text-tinta-3">{dataBr(f.data)}</span>
                <span className="flex-1">
                  {f.nome} <span className="text-xs text-tinta-3">· {semanaLonga(f.data)}</span>
                </span>
                {f.nacional ? (
                  <span className="rounded-full bg-papel-2 px-2 py-0.5 text-[11px] text-tinta-3">nacional</span>
                ) : (
                  <>
                    <span className="rounded-full bg-folga-suave px-2 py-0.5 text-[11px] text-folga">local</span>
                    <button type="button" onClick={() => apagar(f)} aria-label={`Apagar ${f.nome}`} className="rounded-full p-1 text-tinta-3 hover:text-perigo">
                      <IconeLixo className="size-4" />
                    </button>
                  </>
                )}
              </li>
            ))}
          </ul>
        )}
      </Cartao>
      <Cartao className="h-fit p-5">
        <form onSubmit={criar} className="space-y-3">
          <p className="font-serif text-2xl">Feriado da cidade</p>
          <p className="text-xs text-tinta-3">Os nacionais já estão aqui (Lei 662/1949 e Lei 6.802/1980). Some os municipais e estaduais da sua cidade.</p>
          <Campo rotulo="Data">{(p) => <input {...p} type="date" className={estiloCampo} value={data} onChange={(e) => setData(e.target.value)} required />}</Campo>
          <Campo rotulo="Nome">{(p) => <input {...p} className={estiloCampo} value={nome} onChange={(e) => setNome(e.target.value)} placeholder="Aniversário da cidade" required maxLength={80} />}</Campo>
          <Botao type="submit" variante="tinta" className="w-full">
            <IconeMais className="size-4" /> Adicionar
          </Botao>
        </form>
      </Cartao>
    </div>
  );
}

// ------------------------------------------------------------------ Página

function Conteudo() {
  const params = useSearchParams();
  const router = useRouter();
  const caminho = usePathname();
  const aba: Aba = ABAS.some((a) => a.id === params.get("aba")) ? (params.get("aba") as Aba) : "funcoes";
  const anoAtual = Number(useSessao().eu.hoje.slice(0, 4));

  return (
    <div>
      <Titulo sobre="como sua loja funciona" titulo="Operação" />
      <div className="mb-6 flex gap-1 overflow-x-auto rounded-full bg-papel-2 p-1 sm:w-fit" role="tablist">
        {ABAS.map((a) => (
          <button
            key={a.id}
            type="button"
            role="tab"
            aria-selected={aba === a.id}
            onClick={() => router.replace(`${caminho}?aba=${a.id}`, { scroll: false })}
            className="relative whitespace-nowrap rounded-full px-4 py-1.5 text-sm font-medium"
          >
            {aba === a.id && <motion.span layoutId="aba-operacao" className="absolute inset-0 rounded-full bg-cartao shadow-sm" />}
            <span className="relative">{a.r}</span>
          </button>
        ))}
      </div>
      {aba === "funcoes" && <Funcoes />}
      {aba === "turnos" && <Turnos />}
      {aba === "cobertura" && <Cobertura />}
      {aba === "feriados" && <Feriados hoje={anoAtual} />}
    </div>
  );
}

export default function OperacaoPagina() {
  return (
    <Suspense fallback={<Esqueleto className="h-96" />}>
      <Conteudo />
    </Suspense>
  );
}
