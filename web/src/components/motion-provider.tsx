"use client";

import { MotionConfig } from "motion/react";

/** reducedMotion="user": quem pediu "reduzir movimento" no sistema não vê deslocamentos. */
export function MotionProvider({ children }: { children: React.ReactNode }) {
  return <MotionConfig reducedMotion="user">{children}</MotionConfig>;
}
