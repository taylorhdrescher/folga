import { Logo, Marca } from "@/components/logo";

export default function LayoutAcesso({ children }: LayoutProps<"/">) {
  return (
    <div className="grid min-h-dvh lg:grid-cols-[1fr_minmax(0,560px)]">
      <aside className="relative hidden overflow-hidden bg-noite text-papel lg:block">
        <div className="relative flex h-full flex-col justify-between p-12">
          <div className="text-papel">
            <Logo />
          </div>
          <div>
            <p className="font-serif text-7xl leading-[0.92]">
              Cinco dias
              <br />
              de trabalho.
              <br />
              <em className="text-folga">Dois de vida.</em>
            </p>
            <p className="mt-6 max-w-md text-papel/60">A escala sai pronta, dentro da lei, e cada pessoa da equipe vê a sua no celular.</p>
          </div>
          <Marca className="h-3 text-papel/30" />
        </div>
      </aside>
      <main className="flex flex-col px-5 py-8 sm:px-10">
        <div className="lg:hidden">
          <Logo />
        </div>
        <div className="mx-auto flex w-full max-w-md flex-1 flex-col justify-center py-10">{children}</div>
      </main>
    </div>
  );
}
