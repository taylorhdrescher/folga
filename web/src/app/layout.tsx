import type { Metadata, Viewport } from "next";
import { Geist, Geist_Mono, Instrument_Serif } from "next/font/google";
import { MotionProvider } from "@/components/motion-provider";
import { Avisos } from "@/components/ui";
import "./globals.css";

const geist = Geist({ variable: "--font-geist-sans", subsets: ["latin"] });
const geistMono = Geist_Mono({ variable: "--font-geist-mono", subsets: ["latin"] });
const instrument = Instrument_Serif({ variable: "--font-instrument", subsets: ["latin"], weight: "400", style: ["normal", "italic"] });

export const metadata: Metadata = {
  title: { default: "Folga · escala 5x2 dentro da CLT, sem planilha", template: "%s · Folga" },
  description:
    "Monte a escala 5x2 do seu comércio em segundos, já dentro da nova jornada de 42 h (e 40 h em dez/2027): duas folgas por semana, domingo a cada 3 semanas, interjornada, menor aprendiz, custo de cada cenário e troca de turno pelo celular.",
};

export const viewport: Viewport = { themeColor: "#f4f1ea", width: "device-width", initialScale: 1 };

export default function RootLayout({ children }: LayoutProps<"/">) {
  return (
    <html lang="pt-BR" className={`${geist.variable} ${geistMono.variable} ${instrument.variable} h-full antialiased`}>
      <body className="papel min-h-full">
        <MotionProvider>
          <Avisos>{children}</Avisos>
        </MotionProvider>
      </body>
    </html>
  );
}
