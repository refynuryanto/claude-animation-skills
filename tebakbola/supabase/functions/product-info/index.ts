import { type ProductInfo, readPage, shopeeIds, storeUrl, wholePrice } from "./parse.ts";

const CORS = {
  "Access-Control-Allow-Origin": "*",
  "Access-Control-Allow-Headers": "authorization, apikey, content-type, x-client-info",
};
const SHOPEE_API = "https://open-api.affiliate.shopee.co.id/graphql";
const MAX_BYTES = 1_500_000;

/** Yang boleh memakai hanya admin panel; database yang memutuskan. */
async function isAdmin(request: Request): Promise<boolean> {
  const response = await fetch(`${Deno.env.get("SUPABASE_URL")}/rest/v1/rpc/admin_check`, {
    method: "POST",
    headers: {
      "Content-Type": "application/json",
      apikey: request.headers.get("apikey") ?? "",
      Authorization: request.headers.get("authorization") ?? "",
    },
    body: "{}",
  });
  return response.ok && (await response.json()) === true;
}

async function readText(response: Response): Promise<string> {
  const decoder = new TextDecoder();
  let text = "";
  for await (const chunk of response.body ?? []) {
    text += decoder.decode(chunk, { stream: true });
    if (text.length > MAX_BYTES) break;
  }
  return text;
}

/** Mengikuti tautan pendek selangkah demi selangkah, dan berhenti bila keluar dari toko yang dikenal. */
async function open(start: URL): Promise<{ url: URL; html: string }> {
  let url = start;
  for (let step = 0; step < 6; step++) {
    const response = await fetch(url, {
      redirect: "manual",
      headers: { "User-Agent": "SLWSkorPanel/1.0", "Accept-Language": "id-ID,id" },
      signal: AbortSignal.timeout(10_000),
    });
    const location = response.headers.get("location");
    if (response.status >= 300 && response.status < 400 && location) {
      await response.body?.cancel();
      const next = storeUrl(new URL(location, url).href);
      if (!next) return { url, html: "" };
      url = next;
      continue;
    }
    if (!response.ok) await response.body?.cancel();
    return { url, html: response.ok ? await readText(response) : "" };
  }
  return { url, html: "" };
}

/** API resmi Shopee Affiliate. Dipakai hanya bila App ID dan Secret-nya disimpan di Secrets. */
async function fromShopee(item: string): Promise<ProductInfo | null> {
  const id = Deno.env.get("SHOPEE_APP_ID");
  const secret = Deno.env.get("SHOPEE_APP_SECRET");
  if (!id || !secret) return null;
  const body = JSON.stringify({ query: `{ productOfferV2(itemId: ${item}, limit: 1) { nodes { productName priceMin imageUrl } } }` });
  const time = Math.floor(Date.now() / 1000);
  const digest = await crypto.subtle.digest("SHA-256", new TextEncoder().encode(`${id}${time}${body}${secret}`));
  const signature = [...new Uint8Array(digest)].map((b) => b.toString(16).padStart(2, "0")).join("");
  const response = await fetch(SHOPEE_API, {
    method: "POST",
    headers: { "Content-Type": "application/json", Authorization: `SHA256 Credential=${id}, Timestamp=${time}, Signature=${signature}` },
    body,
    signal: AbortSignal.timeout(10_000),
  });
  const result = await response.json();
  if (result.errors?.length) throw new Error(`Shopee: ${result.errors[0].message}`);
  const node = result.data?.productOfferV2?.nodes?.[0];
  return node ? { title: String(node.productName).slice(0, 100), price: wholePrice(node.priceMin), image: node.imageUrl ?? null } : null;
}

Deno.serve(async (request) => {
  if (request.method === "OPTIONS") return new Response(null, { headers: CORS });
  const reply = (body: unknown, status = 200) => Response.json(body, { status, headers: CORS });
  try {
    if (!(await isAdmin(request))) return reply({ error: "ADMIN_ONLY" }, 403);
    const { url: text } = await request.json();
    const start = storeUrl(String(text));
    if (!start) return reply({ error: "UNKNOWN_STORE" }, 400);
    const { url, html } = await open(start);
    const page = readPage(html, url);
    const ids = shopeeIds(url);
    let official: ProductInfo | null = null;
    // Halaman Shopee tidak memuat data produk (dicek 27 Des 2026); hanya API resminya yang memberikannya.
    let note: string | null = ids && !Deno.env.get("SHOPEE_APP_ID")
      ? "Shopee hanya membuka harga dan gambar lewat Open API, yang belum disambungkan."
      : null;
    try {
      if (ids) official = await fromShopee(ids.item);
    } catch (error) {
      console.error(error);
      note = String(error);
    }
    return reply({
      title: official?.title ?? page.title,
      price: official?.price ?? page.price,
      image: official?.image ?? page.image,
      note,
    });
  } catch (error) {
    console.error(error);
    return reply({ error: "UNREACHABLE" }, 502);
  }
});
