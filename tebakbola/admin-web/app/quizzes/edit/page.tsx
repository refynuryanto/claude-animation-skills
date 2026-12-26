"use client";
import { useRouter, useSearchParams } from "next/navigation";
import { Suspense, useState } from "react";
import { Shell } from "@/components/shell";
import { Button } from "@/components/ui/button";
import { Field, Input, Switch, Textarea } from "@/components/ui/form";
import { Card, Dialog, Notice } from "@/components/ui/surface";
import { JSON_EXAMPLE, parseQuestions } from "@/lib/quiz-json";
import { rpc } from "@/lib/supabase";
import type { Letter, Question, QuizDetail } from "@/lib/types";
import { useAction, useLoad } from "@/lib/use-load";

type Draft = Question & { key: string };
let counter = 0;
const draft = (q?: Question): Draft => ({ key: `q${counter++}`, question_text: "", option_a: "", option_b: "", option_c: "", option_d: "", correct_option: "A", points: 10, ...q });
const isBlank = (q: Draft) => !q.id && !q.question_text && !q.option_a && !q.option_b && !q.option_c && !q.option_d;
const OPTIONS = [["A", "option_a"], ["B", "option_b"], ["C", "option_c"], ["D", "option_d"]] as const;

export default function Page() { return <Suspense><Route /></Suspense>; }

function Route() {
  const id = useSearchParams().get("id");
  return <Shell title={id ? "Ubah kuis" : "Buat kuis"}>{id ? <Existing key={id} id={id} /> : <Editor key="new" quiz={null} />}</Shell>;
}

function Existing({ id }: { id: string }) {
  const { data, error } = useLoad(async () => {
    const quiz = await rpc<QuizDetail | null>("admin_quiz", { p_id: id });
    if (!quiz) throw new Error("Kuis tidak ditemukan.");
    return quiz;
  }, id);
  if (error) return <Notice tone="error">{error}</Notice>;
  return data ? <Editor quiz={data} /> : <p className="text-muted">Memuat...</p>;
}

function Editor({ quiz }: { quiz: QuizDetail | null }) {
  const router = useRouter();
  const [title, setTitle] = useState(quiz?.title ?? "");
  const [category, setCategory] = useState(quiz?.category ?? "");
  const [active, setActive] = useState(quiz?.is_active ?? true);
  const [questions, setQuestions] = useState<Draft[]>(() => quiz?.questions.length ? quiz.questions.map(draft) : [draft()]);
  const [importing, setImporting] = useState(false);
  const { busy, message, setMessage, run } = useAction();
  const patch = (key: string, p: Partial<Question>) => setQuestions((all) => all.map((q) => q.key === key ? { ...q, ...p } : q));

  const save = async (e: React.FormEvent) => {
    e.preventDefault();
    for (const [i, q] of questions.entries()) {
      const options = OPTIONS.map(([, k]) => q[k].trim().toLowerCase());
      if (new Set(options).size < 4) return setMessage({ tone: "error", text: `Soal ${i + 1}: ada pilihan jawaban yang sama.` });
    }
    const body = questions.map(({ key: _key, ...q }) => q);
    if (await run(() => rpc("admin_save_quiz", { p_id: quiz?.id ?? null, p_title: title, p_category: category, p_active: active, p_questions: body }), "Kuis tersimpan.")) router.push("/quizzes/");
  };
  return (
    <form onSubmit={save} className="space-y-4">
      <Card className="grid gap-4 md:grid-cols-2">
        <Field label="Judul kuis"><Input required maxLength={80} value={title} onChange={(e) => setTitle(e.target.value)} /></Field>
        <Field label="Kategori (opsional)"><Input maxLength={40} value={category} onChange={(e) => setCategory(e.target.value)} /></Field>
        <div className="flex items-center gap-3"><Switch label="Kuis aktif" checked={active} onChange={setActive} /><span className="text-sm font-semibold">Tampil di aplikasi</span></div>
        <div className="md:text-right"><Button variant="outline" onClick={() => setImporting(true)}>Tempel soal JSON</Button></div>
      </Card>
      {questions.map((q, i) => (
        <Card key={q.key} aria-label={`Soal ${i + 1}`} className="space-y-3">
          <div className="flex items-center justify-between"><h2 className="font-semibold">Soal {i + 1}</h2>
            <Button variant="ghost" className="text-danger" disabled={questions.length === 1} onClick={() => setQuestions((all) => all.filter((x) => x.key !== q.key))}>Hapus soal</Button></div>
          <Field label="Pertanyaan"><Textarea required rows={2} value={q.question_text} onChange={(e) => patch(q.key, { question_text: e.target.value })} /></Field>
          <fieldset className="grid gap-2 sm:grid-cols-2">
            <legend className="mb-1 text-sm font-semibold">Pilihan, tandai jawaban yang benar</legend>
            {OPTIONS.map(([letter, k]) => (
              <div key={letter} className="flex items-center gap-2">
                <input type="radio" className="size-5 shrink-0 accent-primary" name={`benar-${q.key}`} aria-label={`${letter} jawaban benar`} checked={q.correct_option === letter} onChange={() => patch(q.key, { correct_option: letter as Letter })} />
                <Input required aria-label={`Pilihan ${letter}`} placeholder={`Pilihan ${letter}`} value={q[k]} onChange={(e) => patch(q.key, { [k]: e.target.value })} />
              </div>
            ))}
          </fieldset>
          <Field label="Poin" className="w-28"><Input type="number" required min={1} max={100} value={Number.isNaN(q.points) ? "" : q.points} onChange={(e) => patch(q.key, { points: e.target.valueAsNumber })} /></Field>
        </Card>
      ))}
      {message && <Notice tone={message.tone}>{message.text}</Notice>}
      <div className="flex flex-wrap gap-3">
        <Button variant="outline" disabled={questions.length >= 50} onClick={() => setQuestions((all) => [...all, draft()])}>Tambah pertanyaan</Button>
        <Button type="submit" disabled={busy}>{busy ? "Menyimpan..." : "Simpan kuis"}</Button>
      </div>
      <Dialog open={importing} onClose={() => setImporting(false)} title="Tempel soal JSON">
        <Importer room={50 - questions.filter((q) => !isBlank(q)).length} onCancel={() => setImporting(false)} onImport={(list) => { setQuestions((all) => [...all.filter((q) => !isBlank(q)), ...list.map(draft)]); setImporting(false); }} />
      </Dialog>
    </form>
  );
}

function Importer({ room, onImport, onCancel }: { room: number; onImport: (q: Question[]) => void; onCancel: () => void }) {
  const [text, setText] = useState("");
  const [error, setError] = useState("");
  const submit = () => {
    try {
      const list = parseQuestions(text);
      if (list.length > room) throw new Error(`Satu kuis maksimal 50 soal. Masih ada tempat untuk ${room} soal.`);
      onImport(list);
    } catch (e) { setError((e as Error).message); }
  };
  return (
    <div className="space-y-3">
      <Textarea aria-label="Soal dalam format JSON" rows={10} className="font-mono text-sm" placeholder={JSON_EXAMPLE} value={text} onChange={(e) => setText(e.target.value)} />
      <p className="text-sm text-muted">Soal ditambahkan ke formulir dan belum tersimpan. Periksa jawabannya dulu sebelum menyimpan.</p>
      {error && <Notice tone="error">{error}</Notice>}
      <div className="flex gap-2"><Button onClick={submit}>Masukkan ke formulir</Button><Button variant="outline" onClick={onCancel}>Batal</Button></div>
    </div>
  );
}
