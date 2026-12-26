"use client";
import { useState } from "react";
import { Shell } from "@/components/shell";
import { Button } from "@/components/ui/button";
import { Field, Input, Switch } from "@/components/ui/form";
import { Card, Dialog, Notice } from "@/components/ui/surface";
import { rupiah } from "@/lib/format";
import { CATEGORY_NAMES, guessCategory, parseShareText } from "@/lib/product-text";
import { fetchProduct, rpc } from "@/lib/supabase";
import type { Product } from "@/lib/types";
import { useAction, useLoad } from "@/lib/use-load";

type Draft = Omit<Product, "id"> & { id: string | null };
const EMPTY: Draft = { id: null, title: "", price_label: "", image_url: "", affiliate_url: "", is_active: true, category: "" };
const save = (p: Draft) => rpc("admin_save_product", {
  p_id: p.id, p_title: p.title, p_price: p.price_label, p_image: p.image_url, p_url: p.affiliate_url, p_active: p.is_active, p_category: p.category,
});

export default function Page() { return <Shell title="Toko"><Content /></Shell>; }

function Content() {
  const { data, error, reload } = useLoad(() => rpc<Product[]>("admin_products"), "all");
  const [draft, setDraft] = useState<Draft | null>(null);
  const { busy, message, run } = useAction();
  if (error) return <Notice tone="error">{error}</Notice>;
  if (!data) return <p className="text-muted">Memuat...</p>;
  return (
    <>
      <div className="flex flex-wrap items-center justify-between gap-3">
        <p className="text-sm text-muted">Produk yang aktif tampil di tab Toko, yang terbaru di atas. Perubahan terlihat saat tab itu dibuka lagi.</p>
        <Button onClick={() => setDraft(EMPTY)}>Tambah produk</Button>
      </div>
      {message && <Notice tone={message.tone}>{message.text}</Notice>}
      {data.length === 0 ? <Card>Belum ada produk.</Card> : (
        <Card className="divide-y divide-line py-1 sm:py-1">
          {data.map((p) => (
            <div key={p.id} className="flex flex-wrap items-center gap-3 py-3">
              <Picture url={p.image_url} className="size-14" />
              <div className="min-w-40 flex-1">
                <p className="font-semibold">{p.title}</p>
                <p className="text-sm text-muted">{p.category}, {p.price_label}, <a href={p.affiliate_url} target="_blank" rel="noreferrer" className="text-primary underline">buka tautan</a></p>
              </div>
              <span className="text-sm text-muted">{p.is_active ? "Aktif" : "Nonaktif"}</span>
              <Switch label={`Aktifkan ${p.title}`} checked={p.is_active} disabled={busy} onChange={async (v) => { if (await run(() => save({ ...p, is_active: v }), "Tersimpan.")) await reload(); }} />
              <Button variant="outline" disabled={busy} onClick={() => setDraft(p)}>Ubah</Button>
              <Button variant="danger" disabled={busy} onClick={async () => { if (confirm(`Hapus ${p.title}?`) && await run(() => rpc("admin_delete_product", { p_id: p.id }), "Produk dihapus.")) await reload(); }}>Hapus</Button>
            </div>
          ))}
        </Card>
      )}
      <Dialog open={draft !== null} onClose={() => setDraft(null)} title={draft?.id ? "Ubah produk" : "Tambah produk"}>
        {draft && <Editor initial={draft} categories={[...new Set([...data.map((p) => p.category), ...CATEGORY_NAMES])]} onClose={() => setDraft(null)} onSaved={async () => { setDraft(null); await reload(); }} />}
      </Dialog>
    </>
  );
}

type TextField = "title" | "price_label" | "image_url" | "affiliate_url" | "category";

function Editor({ initial, categories, onClose, onSaved }: { initial: Draft; categories: string[]; onClose: () => void; onSaved: () => void }) {
  const [p, setP] = useState(initial);
  const [lookup, setLookup] = useState<"idle" | "busy" | { tone: "success" | "warn"; text: string }>("idle");
  const { busy, message, run } = useAction();
  const text = (k: TextField, props: React.ComponentProps<"input">) =>
    <Input required value={p[k]} onChange={(e) => setP({ ...p, [k]: e.target.value })} {...props} />;
  const link = { type: "url", pattern: "https://.*", title: "Harus diawali https://" };

  /** Nilai yang ditemukan mengganti isian; yang tidak ditemukan dibiarkan. */
  const fill = (found: { title?: string | null; price?: string | null; image?: string | null; url?: string | null }) =>
    setP((old) => ({
      ...old,
      affiliate_url: found.url ?? old.affiliate_url, title: found.title ?? old.title,
      price_label: found.price ? (/^\d+$/.test(found.price) ? rupiah(Number(found.price)) : found.price) : old.price_label,
      image_url: found.image ?? old.image_url,
      category: old.category || guessCategory(found.title ?? "") || "",
    }));
  const autofill = async (pasted: string) => {
    const shared = parseShareText(pasted);
    if (!shared.url || lookup === "busy") return;
    fill(shared);
    setLookup("busy");
    const { info, reason } = await fetchProduct(shared.url);
    if (info) fill(info);
    const missing = [!(info?.title ?? shared.title) && "nama", !(info?.price ?? shared.price) && "harga", !info?.image && "gambar"].filter(Boolean);
    setLookup(missing.length === 0 ? { tone: "success", text: "Data produk terisi. Periksa dulu sebelum menyimpan." }
      : { tone: "warn", text: `Belum terisi otomatis: ${missing.join(", ")}. Isi sendiri di bawah. ${reason}` });
  };

  return (
    <form className="space-y-3" onSubmit={async (e) => { e.preventDefault(); if (await run(() => save(p), "Tersimpan.")) onSaved(); }}>
      <Field label="Tautan afiliasi" hint="Tempel tautan atau seluruh teks Bagikan dari Shopee. Isian di bawah diisi otomatis bila datanya terbaca.">
        {text("affiliate_url", { ...link, autoFocus: !initial.id, onPaste: (e) => {
          const pasted = e.clipboardData.getData("text");
          if (parseShareText(pasted).url) { e.preventDefault(); void autofill(pasted); }
        } })}
      </Field>
      <Button variant="outline" disabled={lookup === "busy" || !p.affiliate_url.startsWith("https://")} onClick={() => autofill(p.affiliate_url)}>
        {lookup === "busy" ? "Mengambil data..." : "Ambil data produk"}
      </Button>
      {typeof lookup === "object" && <Notice tone={lookup.tone}>{lookup.text}</Notice>}
      <Field label="Nama produk">{text("title", { maxLength: 100 })}</Field>
      <div className="grid gap-3 sm:grid-cols-2">
        <Field label="Harga" hint="Boleh angka saja. Rp dan titik ditambahkan otomatis.">{text("price_label", { maxLength: 30 })}</Field>
        <Field label="Kategori" hint="Pilih yang ada atau ketik yang baru.">{text("category", { maxLength: 30, list: "kategori" })}</Field>
      </div>
      <datalist id="kategori">{categories.map((c) => <option key={c} value={c} />)}</datalist>
      <Field label="Alamat gambar" hint="Klik kanan gambar produk, lalu pilih Salin alamat gambar.">{text("image_url", link)}</Field>
      {p.image_url.startsWith("https://") && <Picture key={p.image_url} url={p.image_url} className="size-32" explain />}
      <div className="flex items-center gap-3"><Switch label="Tampilkan di aplikasi" checked={p.is_active} onChange={(v) => setP({ ...p, is_active: v })} /><span className="text-sm">Tampilkan di aplikasi</span></div>
      {message?.tone === "error" && <Notice tone="error">{message.text}</Notice>}
      <div className="flex gap-2"><Button type="submit" disabled={busy || lookup === "busy"}>Simpan produk</Button><Button variant="outline" onClick={onClose}>Tutup</Button></div>
    </form>
  );
}

function Picture({ url, className, explain }: { url: string; className: string; explain?: boolean }) {
  const [failed, setFailed] = useState(false);
  if (failed) return explain ? <Notice tone="warn">Gambar tidak bisa dimuat. Pastikan yang disalin alamat gambarnya, bukan alamat halaman produk.</Notice> : <div className={`${className} grid place-items-center rounded-lg bg-page text-center text-xs text-muted`}>Gagal</div>;
  // eslint-disable-next-line @next/next/no-img-element -- situs statis, gambar dari toko luar
  return <img src={url} alt="" referrerPolicy="no-referrer" onError={() => setFailed(true)} className={`${className} shrink-0 rounded-lg bg-page object-cover`} />;
}
