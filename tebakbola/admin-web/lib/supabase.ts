import { createClient } from "@supabase/supabase-js";
import type { GeneratedQuestion } from "./types";

// Dibaca sebelum createClient, karena supabase-js bisa membersihkan alamatnya.
const returned = typeof location === "undefined" ? null : new URLSearchParams(location.search);
const urlError = returned?.get("error_description") ?? returned?.get("error") ?? null;

export const supabase = createClient(process.env.NEXT_PUBLIC_SUPABASE_URL!, process.env.NEXT_PUBLIC_SUPABASE_KEY!, {
  auth: { flowType: "pkce" },
});

const LOGIN_ERROR = "login-error";
/** Simpan alasan login gagal supaya bisa ditampilkan di halaman login. */
export async function rememberLoginError() {
  const { error } = await supabase.auth.initialize();
  const text = urlError ?? error?.message;
  if (text) sessionStorage.setItem(LOGIN_ERROR, text);
}
export function takeLoginError(): string {
  const text = sessionStorage.getItem(LOGIN_ERROR) ?? "";
  sessionStorage.removeItem(LOGIN_ERROR);
  if (!text) return "";
  if (text.includes("Unable to exchange external code")) return "Google menolak Client Secret yang tersimpan di Supabase. Isi ulang Client ID dan Client Secret dari client SLW Skor Web.";
  if (text.includes("access_denied")) return "Login dibatalkan, atau akun ini belum diizinkan di Google Cloud.";
  return `Login gagal: ${text}`;
}

const MESSAGES: Record<string, string> = {
  ADMIN_ONLY: "Akun ini bukan admin.",
  INVALID_INPUT: "Ada isian yang kosong atau tidak sesuai.",
  INVALID_QUESTION: "Ada soal yang belum lengkap.",
  INVALID_SCORE: "Skor tidak valid.",
  NOT_STARTED: "Pertandingan belum dimulai, skornya belum bisa diisi.",
  MATCH_NOT_FOUND: "Pertandingan tidak ditemukan.",
  QUIZ_NOT_FOUND: "Kuis tidak ditemukan.",
  PRODUCT_NOT_FOUND: "Produk tidak ditemukan.",
  "check constraint": "Ada isian di luar batas yang diizinkan.",
  "Could not find the function": "Database belum diperbarui. Jalankan berkas SQL terbaru dulu.",
};

export async function rpc<T>(name: string, params?: Record<string, unknown>): Promise<T> {
  const { data, error } = await supabase.rpc(name, params);
  if (error) {
    const known = Object.keys(MESSAGES).find((k) => error.message.includes(k));
    throw new Error(known ? MESSAGES[known] : /fetch|network/i.test(error.message) ? "Tidak ada koneksi. Coba lagi." : error.message);
  }
  return data as T;
}

export interface ProductInfo { title: string | null; price: string | null; image: string | null; note: string | null }

/** Edge Function product-info. Null = tidak ada yang bisa dibaca, dengan alasannya. */
export async function fetchProduct(url: string): Promise<{ info: ProductInfo | null; reason: string }> {
  const { data, error } = await supabase.functions.invoke<ProductInfo>("product-info", { body: { url } });
  if (!error && data) return { info: data, reason: data.note ?? "" };
  const response = (error as { context?: unknown } | null)?.context;
  if (!(response instanceof Response)) return { info: null, reason: "Pengisian otomatis belum terpasang atau tidak ada koneksi." };
  const code = await response.json().then((b) => b.error as string, () => "");
  if (code === "UNKNOWN_STORE") return { info: null, reason: "Toko ini belum didukung untuk pengisian otomatis." };
  if (code === "ADMIN_ONLY") return { info: null, reason: MESSAGES.ADMIN_ONLY! };
  return { info: null, reason: response.status === 404 ? "Function product-info belum dipasang di Supabase." : "Halaman toko tidak bisa dibuka." };
}

const AI_MESSAGES: Record<string, string> = {
  AI_NO_KEY: "Kunci AI belum disimpan. Isi GEMINI_API_KEY (gratis) atau ANTHROPIC_API_KEY di Supabase, menu Edge Functions, Secrets.",
  AI_KEY: "Kunci AI ditolak. Periksa lagi GEMINI_API_KEY atau ANTHROPIC_API_KEY di Supabase Secrets.",
  AI_CREDIT: "Saldo Claude habis. Isi saldonya di platform.claude.com, menu Billing.",
  AI_BUSY: "Layanan AI sedang sibuk atau kuotanya habis. Coba lagi beberapa menit lagi, atau besok.",
  AI_TIMEOUT: "Pembuatan soal terlalu lama. Coba dengan jumlah soal yang lebih sedikit.",
  AI_REFUSED: "AI menolak topik ini. Coba tulis topiknya dengan kalimat lain.",
  AI_FAILED: "Soal gagal dibuat. Coba lagi.",
  INVALID_INPUT: "Isi topiknya dulu.",
};
export interface QuizOrder { topic: string; level: string; count: number; material: string; avoid: string[] }
export interface GeneratedQuiz { title: string; category: string; questions: GeneratedQuestion[] }

/** Edge Function generate-quiz. Hasilnya belum tersimpan. */
export async function generateQuiz(order: QuizOrder): Promise<GeneratedQuiz> {
  const { data, error } = await supabase.functions.invoke<GeneratedQuiz>("generate-quiz", { body: order });
  if (!error && data) return data;
  const response = (error as { context?: unknown } | null)?.context;
  if (!(response instanceof Response)) throw new Error("Function generate-quiz belum dipasang di Supabase, atau tidak ada koneksi.");
  const code = await response.json().then((b) => String(b.error), () => "");
  if (response.status === 404) throw new Error("Function generate-quiz belum dipasang di Supabase.");
  if (response.status === 504 || response.status === 546) throw new Error(AI_MESSAGES.AI_TIMEOUT);
  throw new Error(AI_MESSAGES[code] ?? MESSAGES[code] ?? AI_MESSAGES.AI_FAILED);
}
