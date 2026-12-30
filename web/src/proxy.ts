import { NextResponse, type NextRequest } from "next/server";

/**
 * Porteiro da área de gestão: sem o cookie de sessão, manda para o login
 * antes mesmo de carregar a tela. É uma checagem rápida e "otimista": quem
 * decide de verdade é a API, que responde 401 sem sessão válida.
 */
export function proxy(request: NextRequest) {
  if (!request.cookies.has("FOLGA_SESSAO")) {
    const login = new URL("/entrar", request.url);
    login.searchParams.set("volta", request.nextUrl.pathname);
    return NextResponse.redirect(login);
  }
  return NextResponse.next();
}

export const config = {
  matcher: ["/app", "/app/:path*"],
};
