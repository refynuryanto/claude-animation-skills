// Membaca nama, harga, dan gambar produk dari halaman toko.

export type ProductInfo = { title: string | null; price: string | null; image: string | null };

const STORES = ["shopee.co.id", "shope.ee", "tokopedia.com", "tokopedia.link", "lazada.co.id", "tiktok.com"];

/** Hanya toko yang dikenal yang boleh dibuka, supaya fungsi ini tidak bisa dipakai menjelajah alamat lain. */
export function storeUrl(text: string): URL | null {
  if (!URL.canParse(text)) return null;
  const url = new URL(text);
  const known = STORES.some((s) => url.hostname === s || url.hostname.endsWith(`.${s}`));
  return url.protocol === "https:" && !url.port && !url.username && known ? url : null;
}

/** Nomor toko dan produk Shopee, dari bentuk alamat yang memuat keduanya. */
export function shopeeIds(url: URL): { shop: string; item: string } | null {
  if (!url.hostname.endsWith("shopee.co.id")) return null;
  const found = /-i\.(\d+)\.(\d+)/.exec(url.pathname) ?? /\/(?:product|opaanlp)\/(\d+)\/(\d+)/.exec(url.pathname);
  return found ? { shop: found[1]!, item: found[2]! } : null;
}

const decode = (text: string) =>
  text.replace(/&#x([\da-f]+);/gi, (_, n) => String.fromCodePoint(parseInt(n, 16)))
    .replace(/&#(\d+);/g, (_, n) => String.fromCodePoint(Number(n)))
    .replace(/&quot;/g, '"').replace(/&apos;/g, "'").replace(/&lt;/g, "<").replace(/&gt;/g, ">").replace(/&amp;/g, "&").trim();

function meta(html: string, ...names: string[]): string | null {
  for (const [tag] of html.matchAll(/<meta\b[^>]*>/gi)) {
    const name = /\b(?:property|name|itemprop)\s*=\s*["']([^"']+)["']/i.exec(tag)?.[1]?.toLowerCase();
    const content = /\bcontent\s*=\s*(?:"([^"]*)"|'([^']*)')/i.exec(tag);
    const value = decode(content?.[1] ?? content?.[2] ?? "");
    if (name && names.includes(name) && value) return value;
  }
  return null;
}

type Json = { [key: string]: unknown };
function productData(html: string): Json | null {
  for (const [, body] of html.matchAll(/<script[^>]*application\/ld\+json[^>]*>([\s\S]*?)<\/script>/gi)) {
    try {
      const parsed = JSON.parse(body!);
      const items: Json[] = [parsed, ...(Array.isArray(parsed) ? parsed : []), ...(parsed?.["@graph"] ?? [])];
      const product = items.find((i) => i?.["@type"] === "Product");
      if (product) return product;
    } catch { /* blok rusak: coba berikutnya */ }
  }
  return null;
}

/** "199000.00" dan 199000 menjadi "199000". Awalan Rp dan titik ribuan ditambahkan database. */
export function wholePrice(value: unknown): string | null {
  const amount = Math.round(Number(value));
  return value !== null && value !== "" && amount > 0 ? String(amount) : null;
}

const cleanTitle = (title: string) =>
  title.replace(/\s*[|–-]\s*(?:Shopee Indonesia|Shopee|Tokopedia|Lazada).*$/i, "").replace(/^(?:Jual|Promo)\s+/i, "").trim().slice(0, 100);

const GENERIC = /^(?:shopee|tokopedia|lazada|tiktok|login|verify|captcha|just a moment|access denied)\b/i;

export function readPage(html: string, url: URL): ProductInfo {
  const data = productData(html);
  const offers = (Array.isArray(data?.offers) ? data.offers[0] : data?.offers) as Json | undefined;
  const slug = /^\/([^/]+)-i\.\d+\.\d+/.exec(url.pathname)?.[1];
  let slugTitle: string | null = null;
  try { slugTitle = slug ? decodeURIComponent(slug).replaceAll("-", " ") : null; } catch { /* alamat janggal */ }
  const titles = [data?.name, meta(html, "og:title", "twitter:title"), slugTitle];
  const title = titles.filter((t): t is string => typeof t === "string").map((t) => cleanTitle(decode(t))).find((t) => t && !GENERIC.test(t)) ?? null;
  const picture = Array.isArray(data?.image) ? data.image[0] : data?.image;
  const image = [picture, meta(html, "og:image", "og:image:secure_url", "twitter:image")]
    .find((i): i is string => typeof i === "string" && i.startsWith("https://")) ?? null;
  return {
    title,
    price: wholePrice(offers?.price ?? offers?.lowPrice ?? meta(html, "product:price:amount", "og:price:amount", "price")),
    // Tanpa judul produk, gambarnya hampir pasti hanya logo toko.
    image: title ? image : null,
  };
}
