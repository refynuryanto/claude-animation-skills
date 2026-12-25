// Verifikasi callback Server-Side Verification (SSV) AdMob.
// https://developers.google.com/admob/android/ssv

export type Reward = { transactionId: string; userId: string; purpose: string; targetId: string };

const UUID = "[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}";
const CUSTOM_DATA = new RegExp(`^(DOUBLE_POINTS|RETRY_QUIZ|FIFTY_FIFTY)\\.(${UUID})$`);

function base64ToBytes(value: string): Uint8Array<ArrayBuffer> {
  const binary = atob(value.replace(/-/g, "+").replace(/_/g, "/"));
  return Uint8Array.from(binary, (c) => c.charCodeAt(0));
}

/** Google menandatangani dalam format DER; WebCrypto butuh r||s sepanjang 64 byte. */
function derToRaw(der: Uint8Array): Uint8Array<ArrayBuffer> {
  const raw = new Uint8Array(64);
  if (der[0] !== 0x30) throw new Error("DER tidak valid");
  let pos = 2;
  for (const end of [32, 64]) {
    if (der[pos] !== 0x02) throw new Error("DER tidak valid");
    const length = der[pos + 1];
    let int = der.subarray(pos + 2, pos + 2 + length);
    while (int.length > 32 && int[0] === 0) int = int.subarray(1);
    if (int.length > 32) throw new Error("DER tidak valid");
    raw.set(int, end - int.length);
    pos += 2 + length;
  }
  return raw;
}

/** "ok", atau alasan penolakan untuk dicatat di log. */
export type Verdict = "ok" | "tanpa tanda tangan" | "parameter ganda" | "kunci tidak dikenal" | "tanda tangan tidak cocok";

/** Seperti verifikator resmi Google (Tink), yang diperiksa adalah query setelah di-decode. */
function decodeQuery(rawQuery: string): string | null {
  try {
    return decodeURIComponent(rawQuery);
  } catch {
    return null;
  }
}

export async function verifySignature(
  rawQuery: string,
  findKey: (keyId: string) => Promise<string | undefined>,
): Promise<Verdict> {
  const match = decodeQuery(rawQuery)?.match(/^(.+)&signature=([^&]+)&key_id=(\d+)$/s);
  if (!match) return "tanpa tanda tangan";
  const [, content, signature, keyId] = match;
  // custom_data diisi klien. Setelah di-decode, isinya bisa menyelipkan "&transaction_id=..." palsu.
  const names = content.split("&").map((part) => part.split("=")[0]);
  if (new Set(names).size !== names.length) return "parameter ganda";
  const spki = await findKey(keyId);
  if (!spki) return "kunci tidak dikenal";
  try {
    const algorithm = { name: "ECDSA", namedCurve: "P-256" };
    const key = await crypto.subtle.importKey("spki", base64ToBytes(spki), algorithm, false, ["verify"]);
    const valid = await crypto.subtle.verify(
      { name: "ECDSA", hash: "SHA-256" },
      key,
      derToRaw(base64ToBytes(signature)),
      new TextEncoder().encode(content),
    );
    return valid ? "ok" : "tanda tangan tidak cocok";
  } catch {
    return "tanda tangan tidak cocok";
  }
}

/** Null untuk ping uji dari konsol AdMob, yang tidak membawa data pengguna. */
export function parseReward(rawQuery: string): Reward | null {
  const params = new Map((decodeQuery(rawQuery) ?? "").split("&").map((part) => {
    const at = part.indexOf("=");
    return [part.slice(0, at), part.slice(at + 1)] as const;
  }));
  const custom = (params.get("custom_data") ?? "").match(CUSTOM_DATA);
  const userId = params.get("user_id") ?? "";
  const transactionId = params.get("transaction_id");
  if (!custom || !transactionId || !new RegExp(`^${UUID}$`).test(userId)) return null;
  return { transactionId, userId, purpose: custom[1], targetId: custom[2] };
}
