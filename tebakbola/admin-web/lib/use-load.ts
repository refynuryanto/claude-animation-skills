"use client";
import { useCallback, useEffect, useRef, useState } from "react";

/** Memuat data dan memuat ulang saat key berubah. Jawaban yang sudah basi diabaikan. */
export function useLoad<T>(load: () => Promise<T>, key: string) {
  const [data, setData] = useState<T | null>(null);
  const [error, setError] = useState<string | null>(null);
  const latest = useRef(0);
  const loader = useRef(load);
  loader.current = load;
  const reload = useCallback(async () => {
    const id = ++latest.current;
    try {
      const next = await loader.current();
      if (id === latest.current) { setData(next); setError(null); }
    } catch (e) {
      if (id === latest.current) setError((e as Error).message);
    }
  }, []);
  useEffect(() => { setData(null); setError(null); void reload(); }, [key, reload]);
  return { data, error, reload };
}

/** Menjalankan satu aksi: mencegah klik ganda dan menyimpan pesan hasilnya. */
export function useAction() {
  const [busy, setBusy] = useState(false);
  const [message, setMessage] = useState<{ tone: "error" | "success"; text: string } | null>(null);
  const run = async (action: () => Promise<unknown>, success: string) => {
    if (busy) return false;
    setBusy(true); setMessage(null);
    try {
      await action(); setMessage({ tone: "success", text: success }); return true;
    } catch (e) {
      setMessage({ tone: "error", text: (e as Error).message }); return false;
    } finally { setBusy(false); }
  };
  return { busy, message, setMessage, run };
}
