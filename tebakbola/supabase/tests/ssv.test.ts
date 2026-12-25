// Jalankan: node --test tests/ssv.test.ts   (Node 24+)
import { test } from "node:test";
import assert from "node:assert/strict";
import { generateKeyPairSync, sign } from "node:crypto";
import { parseReward, verifySignature } from "../functions/admob-ssv/verify.ts";

const { privateKey, publicKey } = generateKeyPairSync("ec", { namedCurve: "P-256" });
const spki = publicKey.export({ type: "spki", format: "der" }).toString("base64");
const findKey = async (id: string) => (id === "42" ? spki : undefined);
const user = "11111111-1111-4111-8111-111111111111";
const target = "22222222-2222-4222-8222-222222222222";
const content = `ad_network=1&ad_unit=2&custom_data=RETRY_QUIZ.${target}&reward_amount=1` +
  `&reward_item=reward&timestamp=1&transaction_id=abc&user_id=${user}`;
const signed = (c: string, key = "42") =>
  `${c}&signature=${sign("sha256", Buffer.from(c), privateKey).toString("base64url")}&key_id=${key}`;

test("menerima tanda tangan asli (berulang: panjang DER bervariasi)", async () => {
  for (let i = 0; i < 300; i++) assert.equal(await verifySignature(signed(`${content}&n=${i}`), findKey), "ok");
});
test("menolak data yang diubah, kunci asing, dan query kosong", async () => {
  assert.notEqual(await verifySignature(signed(content).replace("transaction_id=abc", "transaction_id=abd"), findKey), "ok");
  assert.notEqual(await verifySignature(signed(content, "7"), findKey), "ok");
  assert.notEqual(await verifySignature(`${content}&signature=AAAA&key_id=42`, findKey), "ok");
  assert.notEqual(await verifySignature("", findKey), "ok");
});
test("menerima query ter-encode: yang ditandatangani bentuk decode", async () => {
  const plain = content.replace("reward_item=reward", "reward_item=Poin Ganda");
  assert.equal(await verifySignature(signed(plain).replace("Poin Ganda", "Poin%20Ganda"), findKey), "ok");
});
test("menolak parameter selundupan lewat custom_data", async () => {
  const forged = content.replace(`.${target}`, `.${target}&transaction_id=palsu`);
  assert.equal(await verifySignature(signed(forged), findKey), "parameter ganda");
  assert.equal(await verifySignature(signed(forged).replace("&transaction_id=palsu", "%26transaction_id%3Dpalsu"), findKey), "parameter ganda");
});
test("membaca reward dan mengabaikan ping konsol", () => {
  assert.deepEqual(parseReward(content), { transactionId: "abc", userId: user, purpose: "RETRY_QUIZ", targetId: target });
  assert.equal(parseReward("ad_network=1&transaction_id=abc"), null);
  assert.equal(parseReward(content.replace("RETRY_QUIZ", "LAINNYA")), null);
});
