export interface Found { url: string | null; title: string | null; price: string | null }

/** Membaca teks "Bagikan" dari aplikasi toko: "Cek Jersey X dengan harga Rp99.000. Dapatkan di Shopee sekarang! https://..." */
export function parseShareText(text: string): Found {
  const url = /https:\/\/[^\s"'<>]+/.exec(text)?.[0].replace(/[.,!)]+$/, "") ?? null;
  const rest = text.replace(/https?:\/\/\S+/g, " ").replace(/\s+/g, " ").trim();
  const price = /Rp\.?\s?\d[\d.]*\d(?:\s?-\s?(?:Rp\.?\s?)?\d[\d.]*\d)?/i.exec(rest)?.[0] ?? null;
  const title = rest
    .replace(/^(?:cek|beli|lihat|yuk cek)\s+/i, "")
    .split(/\s+(?:dengan harga|seharga|hanya|diskon|mulai)\s|\s*Rp\.?\s?\d|[.!]?\s+(?:dapatkan|beli|cek)\s+(?:di|sekarang)\b/i)[0]!
    .replace(/[\s.,!:-]+$/, "").slice(0, 100);
  return { url, title: title || null, price };
}

const CATEGORIES: [string, RegExp][] = [
  ["Sepatu", /sepatu|boots?\b|sneaker|sandal/i],
  ["Jersey", /jersey|jersi|kaos|baju|kostum/i],
  ["Jaket", /jaket|hoodie|sweater/i],
  ["Bola", /\bbola\b(?!.*(?:kaki|sepatu))/i],
  ["Aksesori", /syal|topi|sarung tangan|kaus kaki|botol|tas\b|gantungan|dek?ker/i],
];
export const CATEGORY_NAMES = CATEGORIES.map(([name]) => name);
export const guessCategory = (title: string) => CATEGORIES.find(([, words]) => words.test(title))?.[0] ?? null;
