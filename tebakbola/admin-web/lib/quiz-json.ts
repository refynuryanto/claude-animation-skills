import type { Letter, Question } from "./types.ts";

const LETTERS: Letter[] = ["A", "B", "C", "D"];
export const JSON_EXAMPLE = `[
  {
    "pertanyaan": "Berapa pemain satu tim di lapangan?",
    "opsi": ["9", "10", "11", "12"],
    "jawaban": "C",
    "poin": 10
  }
]`;

const pick = (o: Record<string, unknown>, ...keys: string[]) => {
  for (const k of keys) if (o[k] !== undefined && o[k] !== null) return o[k];
};
const text = (v: unknown) => (typeof v === "string" || typeof v === "number" ? String(v).trim() : "");

/** Menerima array soal hasil AI, dengan atau tanpa pagar ```json. Kesalahan menyebut nomor soalnya. */
export function parseQuestions(raw: string): Question[] {
  let data: unknown;
  try {
    data = JSON.parse(raw.trim().replace(/^```\w*\s*|\s*```$/g, ""));
  } catch {
    throw new Error("Teks ini bukan JSON yang valid. Pastikan tersalin utuh, dari [ sampai ].");
  }
  if (data && typeof data === "object" && !Array.isArray(data)) data = pick(data as Record<string, unknown>, "questions", "soal");
  if (!Array.isArray(data) || data.length === 0) throw new Error("Tidak ada soal di dalam JSON ini.");

  return data.map((item, i) => {
    const fail = (why: string) => new Error(`Soal ${i + 1}: ${why}`);
    if (!item || typeof item !== "object") throw fail("bentuknya tidak dikenali.");
    const o = item as Record<string, unknown>;
    const question_text = text(pick(o, "question_text", "question", "pertanyaan", "soal"));
    if (!question_text) throw fail("pertanyaannya kosong.");

    const list = pick(o, "options", "opsi", "pilihan");
    const options = LETTERS.map((l, n) => {
      if (Array.isArray(list)) return text(list[n]);
      const from = list && typeof list === "object" ? (list as Record<string, unknown>) : o;
      return text(pick(from, l, l.toLowerCase(), `option_${l.toLowerCase()}`, `opsi_${l.toLowerCase()}`));
    });
    if (options.some((x) => !x) || (Array.isArray(list) && list.length !== 4)) throw fail("harus punya tepat 4 pilihan.");
    if (new Set(options.map((x) => x.toLowerCase())).size < 4) throw fail("ada pilihan yang sama.");

    const answer = text(pick(o, "correct_option", "answer", "correct", "correct_answer", "jawaban", "jawaban_benar"));
    // Teks jawaban didahulukan: pilihan seperti "A" bisa saja memang teksnya.
    const byText = options.findIndex((x) => x.toLowerCase() === answer.toLowerCase());
    const index = byText >= 0 ? byText : LETTERS.indexOf(answer.toUpperCase() as Letter);
    if (index < 0) throw fail("jawaban benarnya harus A, B, C, D, atau sama persis dengan salah satu pilihan.");

    const points = Number(pick(o, "points", "poin") ?? 10);
    if (!Number.isInteger(points) || points < 1 || points > 100) throw fail("poin harus 1 sampai 100.");
    return { question_text, option_a: options[0], option_b: options[1], option_c: options[2], option_d: options[3], correct_option: LETTERS[index], points };
  });
}
