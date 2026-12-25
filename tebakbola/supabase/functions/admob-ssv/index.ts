import { rpc } from "../_shared/rpc.ts";
import { parseReward, verifySignature } from "./verify.ts";

const KEYS_URL = "https://www.gstatic.com/admob/reward/verifier-keys.json";
let keys = new Map<string, string>();
let fetchedAt = 0;

async function findKey(keyId: string): Promise<string | undefined> {
  const age = Date.now() - fetchedAt;
  // Google merotasi kunci: segarkan harian, atau saat muncul kunci tak dikenal (maks. 1x/menit).
  if (age > 86_400_000 || (!keys.has(keyId) && age > 60_000)) {
    const response = await fetch(KEYS_URL);
    if (!response.ok) throw new Error(`Gagal mengambil kunci AdMob: ${response.status}`);
    const body: { keys: { keyId: number; base64: string }[] } = await response.json();
    keys = new Map(body.keys.map((k) => [String(k.keyId), k.base64]));
    fetchedAt = Date.now();
  }
  return keys.get(keyId);
}

Deno.serve(async (request) => {
  const queryStart = request.url.indexOf("?");
  const rawQuery = queryStart < 0 ? "" : request.url.slice(queryStart + 1);
  try {
    const verdict = await verifySignature(rawQuery, findKey);
    if (verdict !== "ok") {
      // Tetap 200: konsol AdMob mensyaratkannya saat URL diuji. Tidak ada hadiah yang diberikan.
      console.warn(`Diabaikan (${verdict}):`, rawQuery);
      return new Response("ignored");
    }
    const reward = parseReward(rawQuery);
    if (!reward) return new Response("ok"); // ping verifikasi URL dari konsol AdMob

    await rpc("record_ad_reward", {
      p_transaction_id: reward.transactionId,
      p_user_id: reward.userId,
      p_purpose: reward.purpose,
      p_target_id: reward.targetId,
    });
    return new Response("ok");
  } catch (error) {
    console.error(error);
    return new Response("error", { status: 500 }); // AdMob akan mencoba lagi
  }
});
