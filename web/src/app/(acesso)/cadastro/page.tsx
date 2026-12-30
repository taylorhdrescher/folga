"use client";

import Link from "next/link";
import { useRouter } from "next/navigation";
import { useState } from "react";
import { Botao, Campo, Chave, estiloCampo } from "@/components/ui";
import { ApiError, post } from "@/lib/api";

export default function Cadastro() {
  const router = useRouter();
  const [erros, setErros] = useState<Record<string, string>>({});
  const [erro, setErro] = useState<string | null>(null);
  const [carregando, setCarregando] = useState(false);
  const [comercio, setComercio] = useState(true);

  async function enviar(e: React.FormEvent<HTMLFormElement>) {
    e.preventDefault();
    const d = Object.fromEntries(new FormData(e.currentTarget));
    setCarregando(true);
    setErro(null);
    setErros({});
    try {
      await post("/api/auth/cadastro", { ...d, uf: String(d.uf).toUpperCase(), comercio });
      router.push("/app");
    } catch (e) {
      if (e instanceof ApiError) {
        setErros(e.erros);
        setErro(Object.keys(e.erros).length ? null : e.message);
      } else setErro("Não foi possível criar a conta.");
      setCarregando(false);
    }
  }

  return (
    <div>
      <h1 className="font-serif text-5xl leading-none">Criar conta</h1>
      <p className="mt-3 text-tinta-2">Em 5 minutos você cadastra a equipe e gera a primeira escala.</p>
      <form onSubmit={enviar} className="mt-8 space-y-4">
        <Campo rotulo="Nome do negócio" erro={erros.nomeEmpresa}>
          {(p) => <input {...p} name="nomeEmpresa" required maxLength={120} placeholder="Ex.: Mercado Bom Preço" className={estiloCampo} />}
        </Campo>
        <div className="grid grid-cols-[1fr_5rem] gap-3">
          <Campo rotulo="Cidade" erro={erros.cidade}>
            {(p) => <input {...p} name="cidade" required maxLength={80} className={estiloCampo} />}
          </Campo>
          <Campo rotulo="UF" erro={erros.uf}>
            {(p) => <input {...p} name="uf" required maxLength={2} minLength={2} placeholder="SP" className={`${estiloCampo} uppercase`} />}
          </Campo>
        </div>
        <Chave
          ligado={comercio}
          mudar={setComercio}
          rotulo="É comércio (loja, mercado, padaria, farmácia)"
          dica="Liga as regras da Lei 10.101: domingo livre a cada 3 semanas e feriado só com convenção."
        />
        <Campo rotulo="Seu nome" erro={erros.nome}>
          {(p) => <input {...p} name="nome" required maxLength={120} autoComplete="name" className={estiloCampo} />}
        </Campo>
        <Campo rotulo="E-mail" erro={erros.email}>
          {(p) => <input {...p} name="email" type="email" required autoComplete="email" className={estiloCampo} />}
        </Campo>
        <Campo rotulo="Senha" erro={erros.senha} dica="De 10 a 72 caracteres.">
          {(p) => <input {...p} name="senha" type="password" required minLength={10} maxLength={72} autoComplete="new-password" className={estiloCampo} />}
        </Campo>
        {erro && (
          <p role="alert" className="rounded-2xl bg-perigo-suave px-4 py-3 text-sm text-perigo">
            {erro}
          </p>
        )}
        <Botao type="submit" carregando={carregando} className="min-h-12 w-full text-base">
          Criar e entrar
        </Botao>
      </form>
      <p className="mt-6 text-sm text-tinta-2">
        Já tem conta?{" "}
        <Link href="/entrar" className="font-semibold text-tinta underline decoration-folga underline-offset-4">
          Entrar
        </Link>
      </p>
    </div>
  );
}
