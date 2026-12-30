import Link from "next/link";
import { Marca } from "@/components/logo";

export default function NaoEncontrada() {
  return (
    <main className="grid min-h-dvh place-items-center p-6 text-center">
      <div>
        <Marca className="mx-auto h-4" />
        <p className="mt-8 font-serif text-[7rem] leading-none">
          4<span className="text-folga">0</span>4
        </p>
        <p className="mt-2 font-serif text-3xl">Esta página está de folga.</p>
        <p className="mx-auto mt-2 max-w-sm text-sm text-tinta-2">O endereço não existe ou mudou.</p>
        <Link href="/" className="mt-6 inline-flex min-h-10 items-center rounded-full bg-tinta px-5 text-sm font-semibold text-papel">
          Voltar ao início
        </Link>
      </div>
    </main>
  );
}
