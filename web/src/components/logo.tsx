import Link from "next/link";

/**
 * A marca: uma semana de 7 quadradinhos, os dois últimos em vermelhão
 * (as duas folgas do 5x2).
 */
export function Marca({ className = "h-4" }: { className?: string }) {
  return (
    <svg viewBox="0 0 70 10" className={className} aria-hidden>
      {Array.from({ length: 7 }, (_, i) => (
        <rect key={i} x={i * 10} y="0" width="8" height="10" rx="2" className={i >= 5 ? "fill-folga" : "fill-current"} />
      ))}
    </svg>
  );
}

export function Logo({ href = "/", className = "" }: { href?: string; className?: string }) {
  return (
    <Link href={href} className={`group inline-flex items-center gap-2.5 ${className}`} aria-label="Folga, página inicial">
      <Marca className="h-3.5 transition group-hover:scale-105" />
      <span className="font-serif text-2xl leading-none tracking-tight">Folga</span>
    </Link>
  );
}
