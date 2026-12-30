import Link from "next/link";
import { BotaoDemo } from "@/components/botao-demo";
import { Calculadora } from "@/components/landing/calculadora";
import { Celular } from "@/components/landing/celular";
import { Contagem } from "@/components/landing/contagem";
import { Regras } from "@/components/landing/regras";
import { Revelar } from "@/components/landing/revelar";
import { SemanaViva } from "@/components/landing/semana-viva";
import { IconeSeta } from "@/components/icones";
import { Logo, Marca } from "@/components/logo";
import { FONTES } from "@/lib/fontes";

const FAIXA = [
  "2 folgas por semana",
  "domingo a cada 3 semanas",
  "11 h de interjornada",
  "35 h depois da folga",
  "nada de 7 dias seguidos",
  "intervalo de 1 h acima de 6 h",
  "hora noturna de 52m30s",
  "aprendiz até 6 h",
  "menor fora da noite",
  "feriado com convenção",
  "licença-paternidade de 10 dias",
  "teto de 42 h → 40 h",
];

const PASSOS = [
  {
    n: "01",
    titulo: "Conte como a loja funciona",
    texto: "Funções (caixa, balcão, cozinha), os turnos que você já usa e quantas pessoas precisa em cada horário. Férias e atestados entram na hora.",
  },
  {
    n: "02",
    titulo: "Gere e ajuste arrastando",
    texto: "Em segundos sai a escala 5x2 inteira. Arrastou um turno? O Folga confere a CLT na hora e mostra o que quebraria antes de você soltar.",
  },
  {
    n: "03",
    titulo: "Publique para a equipe",
    texto: "Cada pessoa abre a própria escala no celular por um link, sem senha nem app, e pede troca com o colega. Você só aprova.",
  },
];

export default function Inicio() {
  return (
    <div className="overflow-x-clip">
      {/* Cabeçalho */}
      <header className="sticky top-0 z-40 border-b border-linha bg-papel/80 backdrop-blur-md">
        <div className="mx-auto flex h-16 max-w-7xl items-center justify-between gap-4 px-5">
          <Logo />
          <nav className="hidden items-center gap-7 text-sm text-tinta-2 md:flex">
            <a href="#como" className="hover:text-tinta">Como funciona</a>
            <a href="#regras" className="hover:text-tinta">Regras</a>
            <a href="#custo" className="hover:text-tinta">Quanto custa a mudança</a>
            <a href="#fontes" className="hover:text-tinta">Fontes</a>
          </nav>
          <div className="flex items-center gap-2">
            <Link href="/entrar" className="rounded-full px-3 py-2 text-sm font-medium text-tinta-2 hover:text-tinta">
              Entrar
            </Link>
            <Link href="/cadastro" className="hidden rounded-full bg-tinta px-4 py-2 text-sm font-semibold text-papel hover:bg-tinta-2 sm:inline-flex">
              Criar conta
            </Link>
          </div>
        </div>
      </header>

      {/* Herói */}
      <section className="relative">
        <div className="mx-auto grid max-w-7xl items-center gap-12 px-5 pb-20 pt-14 lg:grid-cols-[1.05fr_1fr] lg:pt-20">
          <div>
            <Revelar>
              <p className="inline-flex items-center gap-2 rounded-full border border-linha-forte bg-cartao px-3 py-1 text-xs font-medium text-tinta-2">
                <span className="size-1.5 animate-pulsar rounded-full bg-folga" />
                EC 141/2026 · o fim da escala 6x1
              </p>
            </Revelar>
            <Revelar atraso={0.05}>
              <h1 className="mt-6 font-serif text-[3.4rem] leading-[0.95] tracking-tight sm:text-7xl lg:text-[5.6rem]">
                Duas folgas por semana.
                <br />
                <em className="text-folga">Nenhuma</em> planilha.
              </h1>
            </Revelar>
            <Revelar atraso={0.1}>
              <p className="mt-6 max-w-xl text-lg leading-relaxed text-tinta-2">
                O Folga monta a escala 5x2 do seu comércio em segundos, dentro da CLT inteira, e mostra quanto custa cada caminho até a jornada de 40 h.
                Para padaria, mercado, farmácia, restaurante, loja.
              </p>
            </Revelar>
            <Revelar atraso={0.15}>
              <div className="mt-8 flex flex-wrap items-center gap-3">
                <BotaoDemo>Ver a padaria de exemplo</BotaoDemo>
                <Link
                  href="/cadastro"
                  className="inline-flex min-h-12 items-center gap-2 rounded-full border border-linha-forte bg-cartao px-6 text-base font-semibold hover:bg-papel-2"
                >
                  Montar a minha <IconeSeta className="size-4" />
                </Link>
              </div>
              <p className="mt-4 text-xs text-tinta-3">A demonstração cria uma padaria fictícia só sua, com 14 pessoas. Some sozinha em 48 h.</p>
            </Revelar>
          </div>
          <Revelar atraso={0.1}>
            <SemanaViva />
          </Revelar>
        </div>

        {/* Faixa com as regras */}
        <div className="border-y border-linha bg-cartao py-4" aria-hidden>
          <div className="flex w-max animate-desliza gap-10 whitespace-nowrap">
            {[...FAIXA, ...FAIXA].map((f, i) => (
              <span key={i} className="inline-flex items-center gap-10 font-serif text-2xl text-tinta-2">
                {f}
                <Marca className="h-2 text-tinta-3" />
              </span>
            ))}
          </div>
        </div>
      </section>

      {/* Contagem para as 40 h */}
      <section className="bg-noite py-24 text-papel">
        <div className="mx-auto max-w-6xl px-5 text-center">
          <Revelar>
            <p className="text-xs uppercase tracking-[0.3em] text-papel/50">contagem para o teto de 40 h · 16/12/2027</p>
          </Revelar>
          <div className="mt-10">
            <Contagem />
          </div>
          <Revelar>
            <div className="mx-auto mt-14 grid max-w-3xl gap-px overflow-hidden rounded-3xl bg-papel/10 text-left sm:grid-cols-3">
              {[
                ["até 15/12/2026", "44 h", "6x1 permitido"],
                ["desde 16/12/2026", "42 h", "2 folgas por semana"],
                ["a partir de 16/12/2027", "40 h", "sem reduzir salário"],
              ].map(([q, h, t], i) => (
                <div key={q} className={`bg-noite-2 p-5 ${i === 1 ? "ring-1 ring-inset ring-folga/50" : ""}`}>
                  <p className="text-xs text-papel/50">{q}</p>
                  <p className="mt-1 font-serif text-4xl">{h}</p>
                  <p className="text-sm text-papel/70">{t}</p>
                </div>
              ))}
            </div>
          </Revelar>
        </div>
      </section>

      {/* Como funciona */}
      <section id="como" className="mx-auto max-w-7xl scroll-mt-20 px-5 py-24">
        <Revelar>
          <h2 className="max-w-3xl font-serif text-5xl leading-[1] tracking-tight sm:text-6xl">
            A escala que levava a segunda-feira inteira agora leva <em className="text-folga">três cliques</em>.
          </h2>
        </Revelar>
        <div className="mt-14 grid gap-4 md:grid-cols-3">
          {PASSOS.map((p, i) => (
            <Revelar key={p.n} atraso={i * 0.08}>
              <div className="group h-full rounded-[2rem] border border-linha bg-cartao p-7 transition hover:-translate-y-1 hover:shadow-[0_30px_60px_-40px_rgb(21_23_28/0.4)]">
                <p className="font-mono text-sm text-folga">{p.n}</p>
                <p className="mt-6 font-serif text-3xl leading-tight">{p.titulo}</p>
                <p className="mt-3 text-sm leading-relaxed text-tinta-2">{p.texto}</p>
              </div>
            </Revelar>
          ))}
        </div>
      </section>

      {/* Regras */}
      <section id="regras" className="scroll-mt-20 border-y border-linha bg-papel-2/60 py-24">
        <div className="mx-auto max-w-7xl px-5">
          <Revelar>
            <p className="text-xs font-medium uppercase tracking-[0.2em] text-tinta-3">o que o Folga confere em cada turno</p>
            <h2 className="mt-3 max-w-3xl font-serif text-5xl leading-[1] tracking-tight sm:text-6xl">19 checagens, todas antes de publicar.</h2>
            <p className="mt-4 max-w-2xl text-tinta-2">
              As 13 que <b className="text-perigo">bloqueiam</b> impedem a escala de sair. As 6 que <b className="text-alerta">avisam</b> mostram o risco e o custo. Cada aviso
              diz a base legal.
            </p>
          </Revelar>
          <div className="mt-12">
            <Regras />
          </div>
        </div>
      </section>

      {/* Calculadora */}
      <section id="custo" className="mx-auto max-w-7xl scroll-mt-20 px-5 py-24">
        <Revelar>
          <p className="text-xs font-medium uppercase tracking-[0.2em] text-tinta-3">quanto custa a mudança</p>
          <h2 className="mt-3 max-w-3xl font-serif text-5xl leading-[1] tracking-tight sm:text-6xl">
            Menos horas, mesmo salário: a hora fica <em className="text-folga">mais cara</em>.
          </h2>
          <p className="mt-4 max-w-2xl text-tinta-2">Mexa nos números da sua loja. A hora extra virou o jeito mais caro de tapar o buraco.</p>
        </Revelar>
        <div className="mt-12">
          <Calculadora />
        </div>
      </section>

      {/* Funcionário */}
      <section className="border-t border-linha bg-cartao py-24">
        <div className="mx-auto grid max-w-7xl items-center gap-14 px-5 lg:grid-cols-2">
          <Revelar>
            <p className="text-xs font-medium uppercase tracking-[0.2em] text-tinta-3">para a equipe</p>
            <h2 className="mt-3 font-serif text-5xl leading-[1] tracking-tight sm:text-6xl">A escala no bolso de cada um. Troca sem grupo de WhatsApp.</h2>
            <ul className="mt-8 space-y-4 text-tinta-2">
              {[
                ["Link pessoal, sem senha", "Abre no celular. Gerar outro cancela o antigo; quem sai da empresa perde o acesso na hora."],
                ["Troca em três passos", "Quem pede escolhe o colega, o colega aceita, a gerência aprova. O Folga confere as regras para os dois em cada passo."],
                ["Agenda do celular", "Os turnos entram no Google Agenda ou no iPhone com um toque (arquivo .ics)."],
                ["Só o necessário (LGPD)", "Ninguém vê salário. Dos colegas, só o nome e o horário nos dias da troca."],
              ].map(([t, d]) => (
                <li key={t} className="flex gap-4">
                  <span className="mt-1.5 size-2 shrink-0 rounded-full bg-folga" />
                  <span>
                    <b className="text-tinta">{t}.</b> {d}
                  </span>
                </li>
              ))}
            </ul>
          </Revelar>
          <Revelar atraso={0.1}>
            <Celular />
          </Revelar>
        </div>
      </section>

      {/* Chamada final */}
      <section className="bg-folga py-24 text-white">
        <div className="mx-auto max-w-5xl px-5 text-center">
          <Revelar>
            <h2 className="font-serif text-5xl leading-[1] tracking-tight sm:text-7xl">Veja a escala da semana que vem pronta, agora.</h2>
            <p className="mx-auto mt-5 max-w-xl text-white/85">
              Uma padaria de mentira, com 14 pessoas, um aprendiz, férias, licença-paternidade e uma troca esperando você aprovar.
            </p>
            <div className="mt-9 flex flex-wrap justify-center gap-3">
              <BotaoDemo variante="tinta">Abrir como dona</BotaoDemo>
              <BotaoDemo variante="secundario" papel="GERENTE">
                Abrir como gerente
              </BotaoDemo>
            </div>
          </Revelar>
        </div>
      </section>

      {/* Fontes */}
      <footer id="fontes" className="scroll-mt-20 bg-noite py-16 text-papel/70">
        <div className="mx-auto max-w-7xl px-5">
          <div className="flex flex-wrap items-start justify-between gap-10">
            <div className="max-w-sm">
              <div className="text-papel">
                <Logo />
              </div>
              <p className="mt-4 text-sm leading-relaxed">
                Projeto de portfólio. As regras seguem a legislação citada ao lado, mas o Folga não substitui contador nem advogado: confira a convenção coletiva da
                sua categoria. Custos são estimativas sem encargos.
              </p>
            </div>
            <div className="max-w-2xl flex-1">
              <p className="text-xs uppercase tracking-[0.2em] text-papel/40">fontes</p>
              <ul className="mt-4 grid gap-2 text-sm sm:grid-cols-2">
                {FONTES.map((f) => (
                  <li key={f.url}>
                    <a href={f.url} target="_blank" rel="noreferrer" className="underline decoration-papel/20 underline-offset-4 hover:text-papel hover:decoration-folga">
                      {f.titulo}
                    </a>
                  </li>
                ))}
              </ul>
            </div>
          </div>
        </div>
      </footer>
    </div>
  );
}
