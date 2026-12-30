"use client";

import Link from "next/link";
import { useRouter, useSearchParams } from "next/navigation";
import { useState } from "react";
import { BotaoDemo } from "@/components/botao-demo";
import { Botao, Campo, estiloCampo } from "@/components/ui";
import { ApiError, entrar } from "@/lib/api";

export function FormEntrar() {
  const router = useRouter();
  const volta = useSearchParams().get("volta");
  const [erro, setErro] = useState<string | null>(null);
  const [carregando, setCarregando] = useState(false);

  async function enviar(e: React.FormEvent<HTMLFormElement>) {
    e.preventDefault();
    const dados = new FormData(e.currentTarget);
    setCarregando(true);
    setErro(null);
    try {
      await entrar(String(dados.get("email")), String(dados.get("senha")));
      // Só aceita voltar para dentro do próprio app (evita redirecionamento aberto).
      router.push(volta?.startsWith("/app") ? volta : "/app");
    } catch (e) {
      setErro(e instanceof ApiError && e.status === 429 ? "Muitas tentativas. Espere um minuto." : e instanceof ApiError ? e.message : "Não foi possível entrar.");
      setCarregando(false);
    }
  }

  return (
    <div>
      <h1 className="font-serif text-5xl leading-none">Entrar</h1>
      <p className="mt-3 text-tinta-2">Para quem monta a escala: dono ou gerente.</p>
      <form onSubmit={enviar} className="mt-8 space-y-4">
        <Campo rotulo="E-mail">{(p) => <input {...p} name="email" type="email" required autoComplete="email" className={estiloCampo} />}</Campo>
        <Campo rotulo="Senha">{(p) => <input {...p} name="senha" type="password" required autoComplete="current-password" className={estiloCampo} />}</Campo>
        {erro && (
          <p role="alert" className="rounded-2xl bg-perigo-suave px-4 py-3 text-sm text-perigo">
            {erro}
          </p>
        )}
        <Botao type="submit" variante="tinta" carregando={carregando} className="min-h-12 w-full text-base">
          Entrar
        </Botao>
      </form>
      <div className="mt-8 space-y-3 border-t border-linha pt-6 text-sm text-tinta-2">
        <p>
          Ainda não tem conta?{" "}
          <Link href="/cadastro" className="font-semibold text-tinta underline decoration-folga underline-offset-4">
            Criar agora
          </Link>
        </p>
        <p>Só quer ver como funciona?</p>
        <BotaoDemo variante="secundario" className="w-full">
          Abrir a padaria de exemplo
        </BotaoDemo>
      </div>
      <p className="mt-6 text-xs text-tinta-3">Funcionário? Você não precisa de senha: abra o link que a gerência mandou.</p>
    </div>
  );
}
