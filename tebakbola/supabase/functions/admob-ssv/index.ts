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
    if (!(await verifySignature(rawQuery, findKey))) return new Response("invalid", { status: 403 });
    const reward = parseReward(rawQuery);
    if (!reward) return new Response("ok"); // ping verifikasi URL dari konsol AdMob

    const serviceKey = Deno.env.get("SUPABASE_SERVICE_ROLE_KEY")!;
    const response = await fetch(`${Deno.env.get("SUPABASE_URL")}/rest/v1/rpc/record_ad_reward`, {
      method: "POST",
      headers: {
        "Content-Type": "application/json",
        apikey: serviceKey,
        Authorization: `Bearer ${serviceKey}`,
      },
      body: JSON.stringify({
        p_transaction_id: reward.transactionId,
        p_user_id: reward.userId,
        p_purpose: reward.purpose,
        p_target_id: reward.targetId,
      }),
    });
    if (!response.ok) throw new Error(`record_ad_reward: ${response.status} ${await response.text()}`);
    return new Response("ok");
  } catch (error) {
    console.error(error);
    return new Response("error", { status: 500 }); // AdMob akan mencoba lagi
  }
});
