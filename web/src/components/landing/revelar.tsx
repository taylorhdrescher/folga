"use client";

import { motion } from "motion/react";

/** Aparece subindo quando entra na tela (uma vez só). */
export function Revelar({ children, atraso = 0, className = "" }: { children: React.ReactNode; atraso?: number; className?: string }) {
  return (
    <motion.div
      className={className}
      initial={{ opacity: 0, y: 24 }}
      whileInView={{ opacity: 1, y: 0 }}
      viewport={{ once: true, margin: "-60px" }}
      transition={{ duration: 0.55, delay: atraso, ease: [0.22, 1, 0.36, 1] }}
    >
      {children}
    </motion.div>
  );
}
