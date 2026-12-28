// Jalankan: node --test tests/quiz.test.ts
import { test } from "node:test";
import assert from "node:assert/strict";
import { buildPrompt, readOrder, toQuestions } from "../functions/generate-quiz/quiz.ts";

const item = (n: number, over = {}) => ({ pertanyaan: `Soal ${n}?`, jawaban_benar: "Benar", salah_1: "X", salah_2: "Y", salah_3: "Z", alasan: "Karena.", perlu_dicek: false, ...over });

test("permintaan yang tidak lengkap ditolak", () => {
  assert.ok(readOrder({ topic: "Liga 1", level: "mudah", count: 10 }));
  for (const bad of [null, {}, { topic: " ", level: "mudah", count: 10 }, { topic: "a", level: "toString", count: 10 }, { topic: "a", level: "mudah", count: 500 }]) {
    assert.equal(readOrder(bad), null, JSON.stringify(bad));
  }
});
test("kunci mengikuti jawaban benar di mana pun letaknya, dan tersebar", () => {
  const letters = new Set<string>();
  for (const q of toQuestions(Array.from({ length: 200 }, (_, n) => item(n)), 200)) {
    letters.add(q.correct_option);
    assert.equal(q[`option_${q.correct_option.toLowerCase()}` as "option_a"], "Benar");
    assert.deepEqual([q.option_a, q.option_b, q.option_c, q.option_d].sort(), ["Benar", "X", "Y", "Z"]);
  }
  assert.equal(letters.size, 4);
});
test("soal cacat dan kembar dibuang, jumlah dibatasi", () => {
  const raw = [item(1), item(1), item(2, { salah_1: "benar" }), item(3, { salah_2: " " }), item(4), item(5)];
  assert.deepEqual(toQuestions(raw, 2).map((q) => q.question_text), ["Soal 1?", "Soal 4?"]);
  assert.deepEqual(toQuestions("rusak", 5), []);
  assert.equal(toQuestions([item(1, { perlu_dicek: undefined })], 1)[0].doubtful, true);
});
test("perintah memuat bahan dan soal lama hanya bila ada", () => {
  const order = readOrder({ topic: "Persib", level: "sulit", count: 5 })!;
  assert.doesNotMatch(buildPrompt(order, []), /bahan|pernah dipakai/);
  assert.match(buildPrompt({ ...order, material: "Artikel" }, ["Lama?"]), /<bahan>\nArtikel\n<\/bahan>[^]*- Lama\?/);
});
