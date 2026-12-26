"use client";
import Link from "next/link";
import { useState } from "react";
import { Shell } from "@/components/shell";
import { Switch } from "@/components/ui/form";
import { Card, Notice } from "@/components/ui/surface";
import { number } from "@/lib/format";
import { rpc } from "@/lib/supabase";
import type { QuizRow } from "@/lib/types";
import { useLoad } from "@/lib/use-load";

export default function Page() {
  return <Shell title="Kuis" actions={<Link href="/quizzes/edit/" className="inline-flex min-h-10 items-center rounded-lg bg-primary px-4 text-sm font-semibold text-white hover:bg-pitch">Buat kuis</Link>}><List /></Shell>;
}

function List() {
  const { data, error, reload } = useLoad(() => rpc<QuizRow[]>("admin_quizzes"), "all");
  const [pending, setPending] = useState<string | null>(null);
  const [failed, setFailed] = useState("");
  const toggle = async (q: QuizRow, active: boolean) => {
    setPending(q.id); setFailed("");
    try { await rpc("admin_set_quiz_active", { p_id: q.id, p_active: active }); await reload(); }
    catch (e) { setFailed((e as Error).message); }
    setPending(null);
  };
  if (error) return <Notice tone="error">{error}</Notice>;
  if (!data) return <p className="text-muted">Memuat...</p>;
  if (!data.length) return <Card>Belum ada kuis. Klik Buat kuis untuk menambah yang pertama.</Card>;
  return (
    <>
      {failed && <Notice tone="error">{failed}</Notice>}
      <Card className="divide-y divide-line py-1 sm:py-1">
        {data.map((q) => (
          <div key={q.id} className="flex items-center gap-4 py-3">
            <div className="min-w-0 flex-1">
              <Link href={`/quizzes/edit/?id=${q.id}`} className="font-semibold text-primary underline-offset-2 hover:underline">{q.title}</Link>
              <p className="text-sm text-muted">{[q.category, `${q.questions} soal`, `dimainkan ${number(q.players)} pemain`].filter(Boolean).join(", ")}</p>
            </div>
            <span className="text-sm text-muted">{q.is_active ? "Aktif" : "Nonaktif"}</span>
            <Switch label={`Aktifkan ${q.title}`} checked={q.is_active} disabled={pending !== null} onChange={(v) => toggle(q, v)} />
          </div>
        ))}
      </Card>
    </>
  );
}
