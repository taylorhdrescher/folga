import type { Metadata } from "next";
import { Suspense } from "react";
import { FormEntrar } from "./form";

export const metadata: Metadata = { title: "Entrar" };

export default function Entrar() {
  return (
    <Suspense>
      <FormEntrar />
    </Suspense>
  );
}
