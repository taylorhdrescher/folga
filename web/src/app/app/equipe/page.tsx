"use client";

import { AnimatePresence, motion } from "motion/react";
import { useState } from "react";
import { IconeAlerta, IconeCopiar, IconeLink, IconeLixo, IconeMais } from "@/components/icones";
import { Botao, Campo, Cartao, Chave, Erro, Esqueleto, estiloCampo, Modal, Titulo, useAviso, Vazio } from "@/components/ui";
import { ApiError, del, post, put } from "@/lib/api";
import { dataBr, horasSemana, iniciais, reais } from "@/lib/format";
import { DIAS_SEMANA } from "@/lib/rotulos";
import { useEhDono } from "@/lib/sessao";
import type { Ausencia, Funcao, Funcionario, TipoAusencia } from "@/lib/types";
import { useApi } from "@/lib/use-api";

const TIPOS: { v: TipoAusencia; r: string }[] = [
  { v: "FERIAS", r: "Férias" },
  { v: "ATESTADO", r: "Atestado médico" },
  { v: "LICENCA_PATERNIDADE", r: "Licença-paternidade" },
  { v: "LICENCA_MATERNIDADE", r: "Licença-maternidade" },
  { v: "OUTRA", r: "Outra ausência" },
];

const CARGAS = [44, 42, 40, 36, 30, 20];

function mensagem(e: unknown) {
  return e instanceof ApiError ? e.message : "Algo deu errado.";
}

// ------------------------------------------------------------------ Formulário

function FormPessoa({ pessoa, funcoes, fechar, salvo }: { pessoa: Funcionario | null; funcoes: Funcao[]; fechar: () => void; salvo: () => void }) {
  const dono = useEhDono();
  const [nome, setNome] = useState(pessoa?.nome ?? "");
  const [escolhidas, setEscolhidas] = useState<number[]>(pessoa?.funcoes ?? (funcoes[0] ? [funcoes[0].id] : []));
  const [horas, setHoras] = useState(pessoa ? pessoa.cargaSemanalMin / 60 : 42);
  const [salario, setSalario] = useState(pessoa?.salarioCentavos != null ? String(pessoa.salarioCentavos / 100) : "");
  const [menor, setMenor] = useState(pessoa?.menorDeIdade ?? false);
  const [aprendiz, setAprendiz] = useState(pessoa?.aprendiz ?? false);
  const [folgas, setFolgas] = useState<number[]>(pessoa?.folgasPreferidas ?? []);
  const [erros, setErros] = useState<Record<string, string>>({});
  const [geral, setGeral] = useState<string | null>(null);
  const [salvando, setSalvando] = useState(false);

  const alterna = (lista: number[], v: number) => (lista.includes(v) ? lista.filter((x) => x !== v) : [...lista, v]);

  async function enviar(e: React.FormEvent) {
    e.preventDefault();
    setSalvando(true);
    setErros({});
    setGeral(null);
    const corpo = {
      nome,
      funcoes: escolhidas,
      cargaSemanalMin: Math.round(horas * 60),
      salarioCentavos: dono && salario.trim() ? Math.round(Number(salario.replace(",", ".")) * 100) : null,
      menorDeIdade: menor,
      aprendiz,
      folgasPreferidas: folgas,
    };
    try {
      if (pessoa) await put(`/api/funcionarios/${pessoa.id}`, corpo);
      else await post("/api/funcionarios", corpo);
      salvo();
    } catch (err) {
      if (err instanceof ApiError) {
        setErros(err.erros);
        if (!Object.keys(err.erros).length) setGeral(err.message);
      } else setGeral("Algo deu errado.");
    } finally {
      setSalvando(false);
    }
  }

  return (
    <form onSubmit={enviar} className="space-y-5">
      <Campo rotulo="Nome" erro={erros.nome}>
        {(p) => <input {...p} className={estiloCampo} value={nome} onChange={(e) => setNome(e.target.value)} required maxLength={120} autoFocus />}
      </Campo>

      <fieldset>
        <legend className="mb-2 text-xs font-medium text-tinta-2">Funções que sabe fazer</legend>
        <div className="flex flex-wrap gap-2">
          {funcoes.map((f) => {
            const sim = escolhidas.includes(f.id);
            return (
              <button
                key={f.id}
                type="button"
                aria-pressed={sim}
                onClick={() => setEscolhidas((l) => alterna(l, f.id))}
                className={`inline-flex items-center gap-2 rounded-full border px-3 py-1.5 text-sm transition ${sim ? "border-tinta bg-tinta text-papel" : "border-linha-forte hover:bg-papel-2"}`}
              >
                <span className="size-2 rounded-full" style={{ background: f.cor }} />
                {f.nome}
              </button>
            );
          })}
        </div>
        {erros.funcoes && <p className="mt-1 text-xs text-perigo">{erros.funcoes}</p>}
      </fieldset>

      <fieldset>
        <legend className="mb-2 text-xs font-medium text-tinta-2">Carga semanal do contrato</legend>
        <div className="flex flex-wrap items-center gap-2">
          {CARGAS.map((c) => (
            <button
              key={c}
              type="button"
              aria-pressed={horas === c}
              onClick={() => setHoras(c)}
              className={`rounded-full border px-3 py-1.5 font-mono text-sm ${horas === c ? "border-tinta bg-tinta text-papel" : "border-linha-forte hover:bg-papel-2"}`}
            >
              {c} h
            </button>
          ))}
          <label className="inline-flex items-center gap-2 text-sm text-tinta-2">
            outra:
            <input
              type="number"
              min={1}
              max={44}
              step={0.5}
              value={horas}
              onChange={(e) => setHoras(Number(e.target.value))}
              className={`${estiloCampo} w-24 font-mono`}
              aria-label="Carga em horas"
            />
          </label>
        </div>
        {erros.cargaSemanalMin && <p className="mt-1 text-xs text-perigo">{erros.cargaSemanalMin}</p>}
      </fieldset>

      {dono && (
        <Campo rotulo="Salário mensal (R$)" erro={erros.salarioCentavos} dica="Só o dono vê. Entra no cálculo de hora extra e no simulador.">
          {(p) => (
            <input {...p} className={`${estiloCampo} font-mono`} inputMode="decimal" placeholder="2200,00" value={salario} onChange={(e) => setSalario(e.target.value)} />
          )}
        </Campo>
      )}

      <div className="grid gap-3 sm:grid-cols-2">
        <Chave ligado={menor} mudar={setMenor} rotulo="Menor de 18 anos" dica="Sem turno noturno nem hora extra (CLT 404 e 413)." />
        <Chave ligado={aprendiz} mudar={setAprendiz} rotulo="Jovem aprendiz" dica="Até 6 h por dia, sem compensação (CLT 432)." />
      </div>

      <fieldset>
        <legend className="mb-2 text-xs font-medium text-tinta-2">Dias que prefere folgar (o gerador tenta respeitar)</legend>
        <div className="flex flex-wrap gap-1.5">
          {DIAS_SEMANA.map((d) => {
            const sim = folgas.includes(d.n);
            return (
              <button
                key={d.n}
                type="button"
                aria-pressed={sim}
                aria-label={d.longo}
                onClick={() => setFolgas((l) => alterna(l, d.n))}
                className={`size-11 rounded-xl border text-sm font-medium transition ${sim ? "hachura border-folga text-folga" : "border-linha-forte text-tinta-2 hover:bg-papel-2"}`}
              >
                {d.curto}
              </button>
            );
          })}
        </div>
      </fieldset>

      {geral && <p className="rounded-2xl bg-perigo-suave p-3 text-sm text-perigo">{geral}</p>}
      <div className="flex justify-end gap-2">
        <Botao type="button" variante="secundario" onClick={fechar}>
          Cancelar
        </Botao>
        <Botao type="submit" variante="tinta" carregando={salvando}>
          {pessoa ? "Salvar" : "Adicionar"}
        </Botao>
      </div>
    </form>
  );
}

function FormAusencia({ pessoa, fechar, salvo }: { pessoa: Funcionario; fechar: () => void; salvo: (a: Ausencia) => void }) {
  const [tipo, setTipo] = useState<TipoAusencia>("FERIAS");
  const [inicio, setInicio] = useState("");
  const [fim, setFim] = useState("");
  const [obs, setObs] = useState("");
  const [erro, setErro] = useState<string | null>(null);
  const [salvando, setSalvando] = useState(false);
  const paternidade = tipo === "LICENCA_PATERNIDADE";

  async function enviar(e: React.FormEvent) {
    e.preventDefault();
    setSalvando(true);
    setErro(null);
    try {
      salvo(await post<Ausencia>(`/api/funcionarios/${pessoa.id}/ausencias`, { tipo, inicio, fim: fim || null, observacao: obs || null }));
    } catch (err) {
      setErro(mensagem(err));
    } finally {
      setSalvando(false);
    }
  }

  return (
    <form onSubmit={enviar} className="space-y-4">
      <Campo rotulo="Tipo">
        {(p) => (
          <select {...p} className={estiloCampo} value={tipo} onChange={(e) => setTipo(e.target.value as TipoAusencia)}>
            {TIPOS.map((t) => (
              <option key={t.v} value={t.v}>
                {t.r}
              </option>
            ))}
          </select>
        )}
      </Campo>
      <div className="grid gap-3 sm:grid-cols-2">
        <Campo rotulo="Início">{(p) => <input {...p} type="date" required className={estiloCampo} value={inicio} onChange={(e) => setInicio(e.target.value)} />}</Campo>
        <Campo rotulo={paternidade ? "Fim (opcional)" : "Fim"} dica={paternidade ? "Vazio: o Folga calcula pela Lei 15.371/2026." : undefined}>
          {(p) => <input {...p} type="date" required={!paternidade} min={inicio || undefined} className={estiloCampo} value={fim} onChange={(e) => setFim(e.target.value)} />}
        </Campo>
      </div>
      {paternidade && (
        <p className="rounded-2xl bg-azul/10 p-3 text-xs leading-relaxed text-tinta-2">
          Em 2027 a licença é de <b>10 dias</b> (mais 15 se a empresa for Cidadã). Depois dela, a pessoa não pode ser demitida sem justa causa por 1 mês. O Folga avisa no
          painel.
        </p>
      )}
      <Campo rotulo="Observação (opcional)">
        {(p) => <input {...p} className={estiloCampo} maxLength={200} value={obs} onChange={(e) => setObs(e.target.value)} />}
      </Campo>
      {erro && <p className="rounded-2xl bg-perigo-suave p-3 text-sm text-perigo">{erro}</p>}
      <div className="flex justify-end gap-2">
        <Botao type="button" variante="secundario" onClick={fechar}>
          Cancelar
        </Botao>
        <Botao type="submit" variante="tinta" carregando={salvando}>
          Registrar
        </Botao>
      </div>
    </form>
  );
}

function PainelLink({ pessoa, fechar, mudou }: { pessoa: Funcionario; fechar: () => void; mudou: () => void }) {
  const avisar = useAviso();
  const [link, setLink] = useState<{ link: string; aviso: string } | null>(null);
  const [ocupado, setOcupado] = useState(false);
  const completo = link ? `${window.location.origin}${link.link}` : "";

  async function gerar() {
    setOcupado(true);
    try {
      setLink(await post<{ link: string; aviso: string }>(`/api/funcionarios/${pessoa.id}/link`));
      mudou();
    } catch (e) {
      avisar(mensagem(e), "erro");
    } finally {
      setOcupado(false);
    }
  }

  async function revogar() {
    setOcupado(true);
    try {
      await del(`/api/funcionarios/${pessoa.id}/link`);
      avisar("Link desligado. O antigo não abre mais.");
      mudou();
      fechar();
    } catch (e) {
      avisar(mensagem(e), "erro");
    } finally {
      setOcupado(false);
    }
  }

  return (
    <div className="space-y-4 text-sm">
      <p className="text-tinta-2">
        Com o link, {pessoa.nome.split(" ")[0]} vê a própria escala no celular, pede troca com colegas e adiciona os turnos na agenda. Sem login, sem app, sem salário à mostra.
      </p>
      {link ? (
        <div className="space-y-2">
          <div className="flex items-center gap-2 rounded-2xl border border-linha bg-papel-2 p-2 pl-4">
            <code className="min-w-0 flex-1 truncate font-mono text-xs">{completo}</code>
            <Botao
              variante="tinta"
              onClick={() => navigator.clipboard.writeText(completo).then(() => avisar("Link copiado."))}
              aria-label="Copiar link"
            >
              <IconeCopiar className="size-4" /> Copiar
            </Botao>
          </div>
          <p className="text-xs text-alerta">{link.aviso}</p>
          <a
            className="inline-flex text-xs font-medium text-folga underline underline-offset-4"
            href={`https://wa.me/?text=${encodeURIComponent(`Sua escala no Folga: ${completo}`)}`}
            target="_blank"
            rel="noreferrer"
          >
            Enviar pelo WhatsApp
          </a>
        </div>
      ) : (
        <p className="rounded-2xl bg-papel-2 p-3 text-xs text-tinta-3">
          {pessoa.temLink ? "Já existe um link. Gerar outro desliga o anterior (útil se o celular foi perdido)." : "Ainda não há link para esta pessoa."}
        </p>
      )}
      <div className="flex flex-wrap justify-end gap-2">
        {pessoa.temLink && (
          <Botao variante="perigo" onClick={revogar} carregando={ocupado && !link}>
            Desligar link
          </Botao>
        )}
        <Botao variante="tinta" onClick={gerar} carregando={ocupado}>
          <IconeLink className="size-4" /> {pessoa.temLink || link ? "Gerar outro" : "Gerar link"}
        </Botao>
      </div>
    </div>
  );
}

// ------------------------------------------------------------------ Página

type Aberto = { tipo: "pessoa"; pessoa: Funcionario | null } | { tipo: "ausencia"; pessoa: Funcionario } | { tipo: "link"; pessoa: Funcionario } | null;

export default function EquipePagina() {
  const dono = useEhDono();
  const avisar = useAviso();
  const [inativos, setInativos] = useState(false);
  const [busca, setBusca] = useState("");
  const [aberto, setAberto] = useState<Aberto>(null);
  const { dados, erro, recarregar } = useApi<Funcionario[]>(`/api/funcionarios?incluirInativos=${inativos}`);
  const { dados: funcoes } = useApi<Funcao[]>("/api/funcoes");
  const cores = new Map((funcoes ?? []).map((f) => [f.id, f]));

  async function ativo(p: Funcionario, ligar: boolean) {
    try {
      await post(`/api/funcionarios/${p.id}/${ligar ? "ativar" : "desativar"}`);
      avisar(ligar ? `${p.nome} voltou para a equipe.` : `${p.nome} saiu das próximas escalas. O link foi desligado.`);
      recarregar();
    } catch (e) {
      avisar(mensagem(e), "erro");
    }
  }

  async function apagarAusencia(a: Ausencia) {
    try {
      await del(`/api/ausencias/${a.id}`);
      recarregar();
    } catch (e) {
      avisar(mensagem(e), "erro");
    }
  }

  if (erro) return <Erro mensagem={erro.message} tentar={recarregar} />;
  const lista = (dados ?? []).filter((p) => p.nome.toLowerCase().includes(busca.trim().toLowerCase()));
  const titulo =
    aberto?.tipo === "pessoa" ? (aberto.pessoa ? `Editar ${aberto.pessoa.nome}` : "Nova pessoa") : aberto?.tipo === "ausencia" ? `Ausência · ${aberto.pessoa.nome}` : aberto ? `Link de ${aberto.pessoa.nome}` : "";

  return (
    <div>
      <Titulo sobre={dados ? `${dados.filter((p) => p.ativo).length} pessoas ativas` : "equipe"} titulo="Equipe">
        <Botao variante="tinta" onClick={() => setAberto({ tipo: "pessoa", pessoa: null })} disabled={!funcoes?.length} title={funcoes?.length ? undefined : "Crie uma função antes"}>
          <IconeMais className="size-4" /> Nova pessoa
        </Botao>
      </Titulo>

      <div className="mb-5 flex flex-wrap items-center gap-3">
        <input className={`${estiloCampo} max-w-xs`} placeholder="Buscar pelo nome" value={busca} onChange={(e) => setBusca(e.target.value)} aria-label="Buscar pelo nome" />
        <label className="inline-flex items-center gap-2 text-sm text-tinta-2">
          <input type="checkbox" checked={inativos} onChange={(e) => setInativos(e.target.checked)} className="size-4 accent-tinta" />
          mostrar quem saiu
        </label>
      </div>

      {!dados ? (
        <div className="grid gap-3 md:grid-cols-2 xl:grid-cols-3">
          {Array.from({ length: 6 }, (_, i) => (
            <Esqueleto key={i} className="h-44" />
          ))}
        </div>
      ) : dados.length === 0 ? (
        <Vazio titulo="Ninguém por aqui ainda">Adicione as pessoas que trabalham com você. Com funções, carga e folgas preferidas, o Folga monta a escala.</Vazio>
      ) : (
        <motion.ul layout className="grid gap-3 md:grid-cols-2 xl:grid-cols-3">
          <AnimatePresence initial={false}>
            {lista.map((p) => (
              <motion.li key={p.id} layout initial={{ opacity: 0, y: 8 }} animate={{ opacity: 1, y: 0 }} exit={{ opacity: 0, scale: 0.97 }}>
                <Cartao className={`flex h-full flex-col p-5 ${p.ativo ? "" : "opacity-60"}`}>
                  <div className="flex items-start gap-3">
                    <span className="grid size-11 shrink-0 place-items-center rounded-2xl bg-tinta font-mono text-sm text-papel">{iniciais(p.nome)}</span>
                    <div className="min-w-0 flex-1">
                      <p className="truncate font-medium">{p.nome}</p>
                      <p className="font-mono text-xs text-tinta-3">
                        {horasSemana(p.cargaSemanalMin)}
                        {p.cargaEfetivaMin < p.cargaSemanalMin && ` → ${horasSemana(p.cargaEfetivaMin)} na escala`}
                        {dono && p.salarioCentavos != null && ` · ${reais(p.salarioCentavos)}`}
                      </p>
                    </div>
                    {!p.ativo && <span className="rounded-full bg-papel-2 px-2 py-0.5 text-[11px] text-tinta-3">saiu</span>}
                  </div>

                  <div className="mt-3 flex flex-wrap gap-1.5">
                    {p.funcoes.map((id) => (
                      <span key={id} className="inline-flex items-center gap-1.5 rounded-full bg-papel-2 px-2 py-0.5 text-[11px]">
                        <span className="size-1.5 rounded-full" style={{ background: cores.get(id)?.cor }} />
                        {cores.get(id)?.nome}
                      </span>
                    ))}
                    {p.aprendiz && <span className="rounded-full bg-azul/10 px-2 py-0.5 text-[11px] text-azul">aprendiz</span>}
                    {p.menorDeIdade && <span className="rounded-full bg-azul/10 px-2 py-0.5 text-[11px] text-azul">menor</span>}
                    {p.folgasPreferidas.length > 0 && (
                      <span className="rounded-full bg-folga-suave px-2 py-0.5 text-[11px] text-folga">
                        prefere folgar {p.folgasPreferidas.map((n) => DIAS_SEMANA[n - 1].curto).join(", ")}
                      </span>
                    )}
                  </div>

                  {p.alertas.length > 0 && (
                    <ul className="mt-3 space-y-1">
                      {p.alertas.map((a) => (
                        <li key={a} className="flex gap-1.5 text-xs text-alerta">
                          <IconeAlerta className="mt-px size-3.5 shrink-0" /> {a}
                        </li>
                      ))}
                    </ul>
                  )}

                  {p.ausencias.length > 0 && (
                    <ul className="mt-3 space-y-1">
                      {p.ausencias.map((a) => (
                        <li key={a.id} className="hachura-cinza flex items-center gap-2 rounded-xl px-3 py-1.5 text-xs">
                          <span className="flex-1">
                            <b>{a.rotulo}</b> · {dataBr(a.inicio)} a {dataBr(a.fim)}
                            {a.estabilidadeAte && <span className="block text-tinta-3">estabilidade até {dataBr(a.estabilidadeAte)}</span>}
                          </span>
                          <button type="button" onClick={() => apagarAusencia(a)} aria-label={`Apagar ${a.rotulo}`} className="rounded-full p-1 text-tinta-3 hover:bg-cartao hover:text-perigo">
                            <IconeLixo className="size-3.5" />
                          </button>
                        </li>
                      ))}
                    </ul>
                  )}

                  <div className="mt-auto flex flex-wrap gap-1.5 pt-4">
                    {p.ativo ? (
                      <>
                        <Botao variante="secundario" className="min-h-8 px-3 text-xs" onClick={() => setAberto({ tipo: "pessoa", pessoa: p })}>
                          Editar
                        </Botao>
                        <Botao variante="secundario" className="min-h-8 px-3 text-xs" onClick={() => setAberto({ tipo: "ausencia", pessoa: p })}>
                          Ausência
                        </Botao>
                        <Botao variante={p.temLink ? "secundario" : "tinta"} className="min-h-8 px-3 text-xs" onClick={() => setAberto({ tipo: "link", pessoa: p })}>
                          <IconeLink className="size-3.5" /> {p.temLink ? "Link ativo" : "Gerar link"}
                        </Botao>
                        <Botao variante="fantasma" className="ml-auto min-h-8 px-3 text-xs" onClick={() => ativo(p, false)}>
                          Desligar
                        </Botao>
                      </>
                    ) : (
                      <Botao variante="secundario" className="min-h-8 px-3 text-xs" onClick={() => ativo(p, true)}>
                        Trazer de volta
                      </Botao>
                    )}
                  </div>
                </Cartao>
              </motion.li>
            ))}
          </AnimatePresence>
        </motion.ul>
      )}

      <Modal aberto={aberto !== null} fechar={() => setAberto(null)} titulo={titulo} largura={aberto?.tipo === "pessoa" ? "max-w-xl" : "max-w-lg"}>
        {aberto?.tipo === "pessoa" && funcoes && (
          <FormPessoa
            key={aberto.pessoa?.id ?? "nova"}
            pessoa={aberto.pessoa}
            funcoes={funcoes}
            fechar={() => setAberto(null)}
            salvo={() => {
              avisar(aberto.pessoa ? "Salvo." : "Pessoa adicionada.");
              setAberto(null);
              recarregar();
            }}
          />
        )}
        {aberto?.tipo === "ausencia" && (
          <FormAusencia
            pessoa={aberto.pessoa}
            fechar={() => setAberto(null)}
            salvo={(a) => {
              avisar(
                a.estabilidadeAte
                  ? `${a.rotulo} até ${dataBr(a.fim)}. Estabilidade até ${dataBr(a.estabilidadeAte)}.`
                  : "Ausência registrada. As próximas escalas já levam em conta.",
              );
              setAberto(null);
              recarregar();
            }}
          />
        )}
        {aberto?.tipo === "link" && <PainelLink key={aberto.pessoa.id} pessoa={aberto.pessoa} fechar={() => setAberto(null)} mudou={recarregar} />}
      </Modal>
    </div>
  );
}
