import { createClient } from "@supabase/supabase-js";

export const supabase = createClient(process.env.NEXT_PUBLIC_SUPABASE_URL!, process.env.NEXT_PUBLIC_SUPABASE_KEY!, {
  auth: { flowType: "pkce" },
});

const MESSAGES: Record<string, string> = {
  ADMIN_ONLY: "Akun ini bukan admin.",
  INVALID_INPUT: "Ada isian yang kosong atau tidak sesuai.",
  INVALID_QUESTION: "Ada soal yang belum lengkap.",
  INVALID_SCORE: "Skor tidak valid.",
  NOT_STARTED: "Pertandingan belum dimulai, skornya belum bisa diisi.",
  MATCH_NOT_FOUND: "Pertandingan tidak ditemukan.",
  QUIZ_NOT_FOUND: "Kuis tidak ditemukan.",
  "check constraint": "Ada isian di luar batas yang diizinkan.",
  "Could not find the function": "Database belum diperbarui. Jalankan berkas SQL kampanye dan admin dulu.",
};

export async function rpc<T>(name: string, params?: Record<string, unknown>): Promise<T> {
  const { data, error } = await supabase.rpc(name, params);
  if (error) {
    const known = Object.keys(MESSAGES).find((k) => error.message.includes(k));
    throw new Error(known ? MESSAGES[known] : /fetch|network/i.test(error.message) ? "Tidak ada koneksi. Coba lagi." : error.message);
  }
  return data as T;
}
