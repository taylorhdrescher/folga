"use client";

import { useRouter } from "next/navigation";
import { useCallback, useEffect, useRef, useState, type SetStateAction } from "react";
import { api, ApiError } from "./api";

type Estado<T> = { caminho: string | null; dados?: T; erro: ApiError | null };

/**
 * Busca dados da API e guarda o estado (carregando, erro, dados).
 * `intervalo` (ms) atualiza sozinho: a tela fica "ao vivo" sem F5.
 * Ao voltar para a aba, atualiza também.
 *
 * "Carregando" não é um estado guardado: é derivado. Se a última resposta
 * que chegou não é do caminho pedido agora, ainda estamos carregando.
 * Os dados antigos continuam na tela enquanto isso (busca sem piscar).
 */
export function useApi<T>(caminho: string | null, intervalo?: number) {
  const router = useRouter();
  const [estado, setEstado] = useState<Estado<T>>({ caminho: null, erro: null });
  const atual = useRef(caminho);
  useEffect(() => {
    atual.current = caminho;
  });

  const buscar = useCallback(
    (pedido: string) =>
      api<T>(pedido).then(
        (dados) => {
          // Resposta de um pedido antigo (a pessoa já mudou de tela): descarta.
          if (atual.current === pedido) setEstado({ caminho: pedido, dados, erro: null });
        },
        (e) => {
          const erro = e instanceof ApiError ? e : new ApiError(0, "Erro inesperado");
          if (atual.current === pedido) setEstado((s) => ({ ...s, caminho: pedido, erro }));
          if (erro.status === 401) router.replace("/entrar");
        },
      ),
    [router],
  );

  const recarregar = useCallback(async () => {
    if (atual.current) await buscar(atual.current);
  }, [buscar]);

  useEffect(() => {
    if (caminho) buscar(caminho);
  }, [caminho, buscar]);

  useEffect(() => {
    if (!intervalo) return;
    const id = setInterval(() => document.visibilityState === "visible" && recarregar(), intervalo);
    return () => clearInterval(id);
  }, [intervalo, recarregar]);

  useEffect(() => {
    const voltar = () => document.visibilityState === "visible" && recarregar();
    document.addEventListener("visibilitychange", voltar);
    return () => document.removeEventListener("visibilitychange", voltar);
  }, [recarregar]);

  const setDados = useCallback(
    (valor: SetStateAction<T | undefined>) =>
      setEstado((s) => ({ ...s, dados: typeof valor === "function" ? (valor as (v: T | undefined) => T | undefined)(s.dados) : valor })),
    [],
  );

  return {
    dados: estado.dados,
    setDados,
    erro: estado.erro,
    carregando: caminho !== null && estado.caminho !== caminho,
    recarregar,
  };
}
