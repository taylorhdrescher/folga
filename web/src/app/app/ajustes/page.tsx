"use client";

import Link from "next/link";
import { useRouter } from "next/navigation";
import { useState } from "react";
import { IconeMais, IconeSair, IconeSeta } from "@/components/icones";
import { Botao, Campo, Cartao, Chave, Esqueleto, estiloCampo, Modal, Titulo, useAviso } from "@/components/ui";
import { ApiError, post, put } from "@/lib/api";
import { useEhDono, useSessao } from "@/lib/sessao";
import type { Empresa, Usuario } from "@/lib/types";
import { useApi } from "@/lib/use-api";

const msg = (e: unknown) => (e instanceof ApiError ? e.message : "Algo deu errado.");

function Politica({ empresa, podeEditar }: { empresa: Empresa; podeEditar: boolean }) {
  const avisar = useAviso();
  const { recarregar } = useSessao();
  const [f, setF] = useState(empresa);
  const [salvando, setSalvando] = useState(false);
  const mudou = JSON.stringify(f) !== JSON.stringify(empresa);
  const liga = (k: keyof Empresa) => (v: boolean) => setF({ ...f, [k]: v });

  async function salvar() {
    setSalvando(true);
    try {
      await put("/api/empresa", {
        nome: f.nome,
        cidade: f.cidade,
        uf: f.uf,
        comercio: f.comercio,
        acordoCompensacao: f.acordoCompensacao,
        convencaoPermiteFeriado: f.convencaoPermiteFeriado,
        abreEmFeriados: f.abreEmFeriados,
        empresaCidada: f.empresaCidada,
      });
      await recarregar();
      avisar("Salvo. As próximas escalas seguem as regras novas.");
    } catch (e) {
      avisar(msg(e), "erro");
    } finally {
      setSalvando(false);
    }
  }

  return (
    <Cartao className="p-5 sm:p-6">
      <p className="font-serif text-3xl">A empresa</p>
      <fieldset disabled={!podeEditar} className="mt-5 space-y-5 disabled:opacity-70">
        <div className="grid gap-3 sm:grid-cols-[1fr_1fr_5rem]">
          <Campo rotulo="Nome">{(p) => <input {...p} className={estiloCampo} value={f.nome} onChange={(e) => setF({ ...f, nome: e.target.value })} maxLength={120} />}</Campo>
          <Campo rotulo="Cidade">{(p) => <input {...p} className={estiloCampo} value={f.cidade} onChange={(e) => setF({ ...f, cidade: e.target.value })} maxLength={80} />}</Campo>
          <Campo rotulo="UF">
            {(p) => <input {...p} className={`${estiloCampo} uppercase`} value={f.uf} onChange={(e) => setF({ ...f, uf: e.target.value.slice(0, 2) })} maxLength={2} />}
          </Campo>
        </div>
        <div className="grid gap-3 md:grid-cols-2">
          <Chave
            ligado={f.comercio}
            mudar={liga("comercio")}
            rotulo="Comércio varejista"
            dica="Liga a regra do domingo do comércio: folga em pelo menos 1 domingo a cada 3 semanas (Lei 10.101, art. 6º)."
          />
          <Chave
            ligado={f.acordoCompensacao}
            mudar={liga("acordoCompensacao")}
            rotulo="Acordo de compensação"
            dica="Até 10 h num dia, compensadas em outro, sem virar hora extra (CLT 59 §2º). Sem acordo, o que passar de 8 h no dia conta como extra."
          />
          <Chave
            ligado={f.abreEmFeriados}
            mudar={liga("abreEmFeriados")}
            rotulo="Abre em feriados"
            dica="Desligado, o Folga não escala ninguém nos feriados."
          />
          <Chave
            ligado={f.convencaoPermiteFeriado}
            mudar={liga("convencaoPermiteFeriado")}
            rotulo="Convenção coletiva autoriza feriado"
            dica="No comércio, trabalhar em feriado depende da convenção (Lei 10.101, art. 6º-A). Sem ela, o Folga avisa."
          />
          <Chave
            ligado={f.empresaCidada}
            mudar={liga("empresaCidada")}
            rotulo="Empresa Cidadã"
            dica="Soma 15 dias à licença-paternidade (Lei 11.770/2008 e Lei 15.371/2026)."
          />
        </div>
      </fieldset>
      {podeEditar ? (
        <div className="mt-6 flex justify-end gap-2">
          {mudou && (
            <Botao variante="secundario" onClick={() => setF(empresa)}>
              Desfazer
            </Botao>
          )}
          <Botao variante="tinta" disabled={!mudou} carregando={salvando} onClick={salvar}>
            Salvar
          </Botao>
        </div>
      ) : (
        <p className="mt-4 text-xs text-tinta-3">Só o dono muda as regras da empresa.</p>
      )}
    </Cartao>
  );
}

function Acessos() {
  const avisar = useAviso();
  const { eu } = useSessao();
  const { dados, recarregar } = useApi<Usuario[]>("/api/usuarios");
  const [aberto, setAberto] = useState(false);
  const [f, setF] = useState({ nome: "", email: "", senha: "" });
  const [erros, setErros] = useState<Record<string, string>>({});
  const [salvando, setSalvando] = useState(false);

  async function criar(e: React.FormEvent) {
    e.preventDefault();
    setSalvando(true);
    setErros({});
    try {
      await post("/api/usuarios", f);
      avisar("Gerente criado. Passe o e-mail e a senha pessoalmente.");
      setAberto(false);
      setF({ nome: "", email: "", senha: "" });
      recarregar();
    } catch (err) {
      if (err instanceof ApiError && Object.keys(err.erros).length) setErros(err.erros);
      else avisar(msg(err), "erro");
    } finally {
      setSalvando(false);
    }
  }

  async function ativo(u: Usuario, ligar: boolean) {
    try {
      await post(`/api/usuarios/${u.id}/${ligar ? "ativar" : "desativar"}`);
      recarregar();
    } catch (err) {
      avisar(msg(err), "erro");
    }
  }

  return (
    <Cartao className="p-5 sm:p-6">
      <div className="flex flex-wrap items-center justify-between gap-3">
        <div>
          <p className="font-serif text-3xl">Quem acessa</p>
          <p className="text-sm text-tinta-2">O gerente monta e publica escalas, mas não vê salários nem custos.</p>
        </div>
        <Botao variante="tinta" onClick={() => setAberto(true)} disabled={eu.empresa.demo} title={eu.empresa.demo ? "Indisponível na demonstração" : undefined}>
          <IconeMais className="size-4" /> Novo gerente
        </Botao>
      </div>
      {!dados ? (
        <Esqueleto className="mt-4 h-24" />
      ) : (
        <ul className="mt-4 divide-y divide-linha">
          {dados.map((u) => (
            <li key={u.id} className={`flex flex-wrap items-center gap-3 py-3 ${u.ativo ? "" : "opacity-55"}`}>
              <div className="min-w-0 flex-1">
                <p className="font-medium">
                  {u.nome} {u.id === eu.usuario.id && <span className="text-xs text-tinta-3">(você)</span>}
                </p>
                <p className="truncate text-xs text-tinta-3">{u.email}</p>
              </div>
              <span className={`rounded-full px-2.5 py-0.5 text-xs font-semibold ${u.papel === "DONO" ? "bg-tinta text-papel" : "bg-papel-2 text-tinta-2"}`}>
                {u.papel === "DONO" ? "dono" : "gerente"}
              </span>
              {u.papel === "GERENTE" && (
                <Botao variante="fantasma" className="min-h-8 px-3 text-xs" onClick={() => ativo(u, !u.ativo)}>
                  {u.ativo ? "Tirar acesso" : "Devolver acesso"}
                </Botao>
              )}
            </li>
          ))}
        </ul>
      )}
      <Modal aberto={aberto} fechar={() => setAberto(false)} titulo="Novo gerente">
        <form onSubmit={criar} className="space-y-4">
          <Campo rotulo="Nome" erro={erros.nome}>
            {(p) => <input {...p} className={estiloCampo} value={f.nome} onChange={(e) => setF({ ...f, nome: e.target.value })} required autoFocus />}
          </Campo>
          <Campo rotulo="E-mail" erro={erros.email}>
            {(p) => <input {...p} type="email" className={estiloCampo} value={f.email} onChange={(e) => setF({ ...f, email: e.target.value })} required autoComplete="off" />}
          </Campo>
          <Campo rotulo="Senha inicial" erro={erros.senha} dica="De 10 a 72 caracteres.">
            {(p) => (
              <input {...p} type="password" className={estiloCampo} value={f.senha} onChange={(e) => setF({ ...f, senha: e.target.value })} required minLength={10} maxLength={72} autoComplete="new-password" />
            )}
          </Campo>
          <div className="flex justify-end gap-2">
            <Botao type="button" variante="secundario" onClick={() => setAberto(false)}>
              Cancelar
            </Botao>
            <Botao type="submit" variante="tinta" carregando={salvando}>
              Criar
            </Botao>
          </div>
        </form>
      </Modal>
    </Cartao>
  );
}

export default function AjustesPagina() {
  const { eu } = useSessao();
  const dono = useEhDono();
  const router = useRouter();
  const [saindo, setSaindo] = useState(false);

  async function sair() {
    setSaindo(true);
    try {
      await post("/api/auth/sair");
    } finally {
      router.replace("/entrar");
    }
  }

  return (
    <div className="space-y-4">
      <Titulo sobre={eu.empresa.nome} titulo="Ajustes" />

      {/* No celular, o menu de baixo não tem Operação e Custos: ficam aqui. */}
      <div className="grid gap-2 sm:grid-cols-2 lg:hidden">
        {[
          { href: "/app/operacao", r: "Operação", d: "Funções, turnos, cobertura e feriados" },
          ...(dono ? [{ href: "/app/simulador", r: "Custos e 40 h", d: "Simular 44 × 42 × 40 h" }] : []),
        ].map((l) => (
          <Link key={l.href} href={l.href} className="flex items-center justify-between rounded-3xl border border-linha bg-cartao p-4 hover:bg-papel-2">
            <span>
              <span className="block font-medium">{l.r}</span>
              <span className="text-xs text-tinta-3">{l.d}</span>
            </span>
            <IconeSeta className="size-4" />
          </Link>
        ))}
      </div>

      <Politica key={JSON.stringify(eu.empresa)} empresa={eu.empresa} podeEditar={dono} />
      {dono && <Acessos />}

      <Cartao className="flex flex-wrap items-center justify-between gap-3 p-5">
        <div>
          <p className="font-medium">{eu.usuario.nome}</p>
          <p className="text-xs text-tinta-3">{eu.usuario.email}</p>
        </div>
        <Botao variante="secundario" onClick={sair} carregando={saindo}>
          <IconeSair className="size-4" /> Sair
        </Botao>
      </Cartao>
    </div>
  );
}
