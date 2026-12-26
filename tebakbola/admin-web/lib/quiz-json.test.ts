import assert from "node:assert/strict";
import { test } from "node:test";
import { monthKey, wibToIso } from "./format.ts";
import { JSON_EXAMPLE, parseQuestions } from "./quiz-json.ts";
import { termsTemplate } from "./terms.ts";

test("contoh dan bentuk lain diterima", () => {
  assert.equal(parseQuestions(JSON_EXAMPLE)[0].correct_option, "C");
  const q = parseQuestions('```json\n{"questions":[{"question":"x","options":{"A":"satu","B":"dua","C":"tiga","D":"empat"},"answer":"dua"}]}\n```');
  assert.equal(q[0].correct_option, "B");
  assert.equal(q[0].points, 10);
  assert.equal(parseQuestions('[{"question_text":"x","option_a":1,"option_b":2,"option_c":3,"option_d":4,"correct_option":"d"}]')[0].option_a, "1");
});
test("kesalahan menyebut nomor soal", () => {
  const ok = '{"pertanyaan":"x","opsi":["1","2","3","4"],"jawaban":"A"}';
  assert.throws(() => parseQuestions("halo"), /bukan JSON/);
  assert.throws(() => parseQuestions(`[${ok},{"pertanyaan":"x","opsi":["1","2","3"],"jawaban":"A"}]`), /Soal 2.*4 pilihan/);
  assert.throws(() => parseQuestions(`[${ok.replace('"A"', '"Z"')}]`), /Soal 1.*jawaban/);
  assert.throws(() => parseQuestions(`[${ok.replace('"2"', '"1"')}]`), /pilihan yang sama/);
});
test("bulan dan jam memakai WIB", () => {
  assert.equal(monthKey(0, new Date("2026-12-31T18:00:00Z")), "2027-01-01");
  assert.equal(monthKey(-1, new Date("2027-01-15T00:00:00Z")), "2026-12-01");
  assert.equal(wibToIso("2027-01-02T19:30"), "2027-01-02T12:30:00.000Z");
});
test("templat syarat memuat angka kampanye dan bagian yang harus diisi", () => {
  const t = termsTemplate("2027-01-01", { prize_title: "Jersey", consolation_title: "", target_activity: 5000, min_active_days: 15, min_activity: 30, winner_count: 1 });
  assert.match(t, /Januari 2027/); assert.match(t, /5\.000/); assert.match(t, /\[/);
});
