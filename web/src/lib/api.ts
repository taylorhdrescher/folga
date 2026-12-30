/**
 * Chamadas à API feitas pelo navegador.
 *
 * Sempre para o próprio site (/api/...): o Next.js repassa para o Java
 * (ver next.config.ts). Em todo pedido que altera algo mandamos o token
 * anti-CSRF no cabeçalho X-XSRF-TOKEN, copiado do cookie XSRF-TOKEN que a
 * API criou. Um site malicioso não consegue ler esse cookie, então não
 * consegue forjar o pedido em nome de quem está logado.
 */

export class ApiError extends Error {
  constructor(
    public status: number,
    message: string,
    public erros: Record<string, string> = {},
  ) {
    super(message);
  }
}

function lerCookie(nome: string) {
  const achado = document.cookie.split("; ").find((c) => c.startsWith(`${nome}=`));
  return achado ? decodeURIComponent(achado.slice(nome.length + 1)) : null;
}

async function tokenCsrf() {
  const atual = lerCookie("XSRF-TOKEN");
  if (atual) return atual;
  await fetch("/api/auth/csrf", { credentials: "same-origin" });
  return lerCookie("XSRF-TOKEN") ?? "";
}

export async function api<T>(caminho: string, init: RequestInit = {}): Promise<T> {
  const metodo = (init.method ?? "GET").toUpperCase();
  const headers = new Headers(init.headers);
  headers.set("Accept", "application/json");
  if (metodo !== "GET") headers.set("X-XSRF-TOKEN", await tokenCsrf());

  let resposta: Response;
  try {
    resposta = await fetch(caminho, { ...init, method: metodo, headers, credentials: "same-origin" });
  } catch {
    throw new ApiError(0, "Sem conexão com o servidor. Confira a internet.");
  }

  if (!resposta.ok) {
    let detalhe = resposta.status === 401 ? "Sua sessão terminou. Entre de novo." : "Algo deu errado. Tente de novo.";
    let erros: Record<string, string> = {};
    try {
      const corpo = await resposta.json();
      detalhe = corpo.detail ?? detalhe;
      erros = corpo.erros ?? {};
    } catch {
      // resposta sem corpo JSON (ex.: 401 vazio)
    }
    if (resposta.status === 403 && metodo !== "GET") {
      // O token CSRF pode ter mudado (ex.: depois do login). Na próxima
      // tentativa buscamos um novo.
      document.cookie = "XSRF-TOKEN=; Max-Age=0; path=/";
    }
    throw new ApiError(resposta.status, detalhe, erros);
  }

  if (resposta.status === 204) return undefined as T;
  const texto = await resposta.text();
  return (texto ? JSON.parse(texto) : undefined) as T;
}

function comCorpo(metodo: string) {
  return <T>(caminho: string, corpo?: unknown) =>
    api<T>(caminho, {
      method: metodo,
      headers: corpo === undefined ? undefined : { "Content-Type": "application/json" },
      body: corpo === undefined ? undefined : JSON.stringify(corpo),
    });
}

export const post = comCorpo("POST");
export const put = comCorpo("PUT");
export const patch = comCorpo("PATCH");
export const del = comCorpo("DELETE");

/** Login é formulário (não JSON): é o formLogin do Spring Security. */
export async function entrar(email: string, senha: string) {
  return api<void>("/api/auth/login", {
    method: "POST",
    headers: { "Content-Type": "application/x-www-form-urlencoded" },
    body: new URLSearchParams({ email, senha }).toString(),
  });
}

