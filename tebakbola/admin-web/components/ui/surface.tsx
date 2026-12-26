"use client";
import { useEffect, useRef } from "react";
import { cn } from "@/lib/utils";

export const Card = ({ className, ...p }: React.ComponentProps<"section">) => <section className={cn("rounded-xl border border-line bg-white p-4 sm:p-5", className)} {...p} />;

export function Badge({ tone = "neutral", children }: { tone?: "good" | "bad" | "warn" | "neutral"; children: React.ReactNode }) {
  const tones = { good: "bg-[#dcf2e3] text-[#0a5c36]", bad: "bg-[#fbe4e1] text-danger", warn: "bg-[#fff0cc] text-warn", neutral: "bg-page text-muted" };
  return <span className={cn("inline-block whitespace-nowrap rounded-md px-2 py-0.5 text-xs font-semibold", tones[tone])}>{children}</span>;
}

export function Notice({ tone, children }: { tone: "error" | "success" | "warn"; children: React.ReactNode }) {
  const tones = { error: "border-danger/30 bg-[#fdf1ef] text-danger", success: "border-primary/30 bg-[#eaf7ee] text-primary", warn: "border-[#e2c479] bg-[#fff8e6] text-warn" };
  return <div role={tone === "error" ? "alert" : "status"} className={cn("rounded-lg border px-4 py-3 text-sm", tones[tone])}>{children}</div>;
}

export function Dialog({ open, onClose, title, children }: { open: boolean; onClose: () => void; title: string; children: React.ReactNode }) {
  const ref = useRef<HTMLDialogElement>(null);
  useEffect(() => {
    if (open) ref.current?.showModal(); else ref.current?.close();
  }, [open]);
  return (
    <dialog ref={ref} onClose={onClose} aria-label={title} className="m-auto w-[min(40rem,calc(100vw-2rem))] rounded-xl p-5 backdrop:bg-ink/50">
      <h2 className="mb-3 text-lg font-semibold">{title}</h2>
      {open && children}
    </dialog>
  );
}
