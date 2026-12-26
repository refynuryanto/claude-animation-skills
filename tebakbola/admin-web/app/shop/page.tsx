"use client";
import { useState } from "react";
import { Shell } from "@/components/shell";
import { Button } from "@/components/ui/button";
import { Field, Input, Switch } from "@/components/ui/form";
import { Card, Dialog, Notice } from "@/components/ui/surface";
import { rpc } from "@/lib/supabase";
import type { Product } from "@/lib/types";
import { useAction, useLoad } from "@/lib/use-load";

type Draft = Omit<Product, "id"> & { id: string | null };
const EMPTY: Draft = { id: null, title: "", price_label: "", image_url: "", affiliate_url: "", is_active: true };
const save = (p: Draft) => rpc("admin_save_product", {
  p_id: p.id, p_title: p.title, p_price: p.price_label, p_image: p.image_url, p_url: p.affiliate_url, p_active: p.is_active,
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
        <p className="text-sm text-muted">Produk yang aktif tampil di tab Toko, yang terbaru di atas. Pemain melihat perubahannya setelah aplikasi ditutup dan dibuka lagi.</p>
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
                <p className="text-sm text-muted">{p.price_label}, <a href={p.affiliate_url} target="_blank" rel="noreferrer" className="text-primary underline">buka tautan</a></p>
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
        {draft && <Editor initial={draft} onClose={() => setDraft(null)} onSaved={async () => { setDraft(null); await reload(); }} />}
      </Dialog>
    </>
  );
}

function Editor({ initial, onClose, onSaved }: { initial: Draft; onClose: () => void; onSaved: () => void }) {
  const [p, setP] = useState(initial);
  const { busy, message, run } = useAction();
  const text = (k: "title" | "price_label" | "image_url" | "affiliate_url", props: React.ComponentProps<"input">) =>
    <Input required value={p[k]} onChange={(e) => setP({ ...p, [k]: e.target.value })} {...props} />;
  const link = { type: "url", pattern: "https://.*", title: "Harus diawali https://" };
  return (
    <form className="space-y-3" onSubmit={async (e) => { e.preventDefault(); if (await run(() => save(p), "Tersimpan.")) onSaved(); }}>
      <Field label="Nama produk">{text("title", { maxLength: 100 })}</Field>
      <Field label="Harga" hint="Ditampilkan apa adanya, misalnya Rp 199.000">{text("price_label", { maxLength: 30 })}</Field>
      <Field label="Tautan afiliasi" hint="Tautan dari program afiliasi Anda, bukan tautan produk biasa.">{text("affiliate_url", link)}</Field>
      <Field label="Alamat gambar" hint="Klik kanan gambar produk, lalu pilih Salin alamat gambar.">{text("image_url", link)}</Field>
      {p.image_url.startsWith("https://") && <Picture key={p.image_url} url={p.image_url} className="size-32" explain />}
      <div className="flex items-center gap-3"><Switch label="Tampilkan di aplikasi" checked={p.is_active} onChange={(v) => setP({ ...p, is_active: v })} /><span className="text-sm">Tampilkan di aplikasi</span></div>
      {message?.tone === "error" && <Notice tone="error">{message.text}</Notice>}
      <div className="flex gap-2"><Button type="submit" disabled={busy}>Simpan produk</Button><Button type="button" variant="outline" onClick={onClose}>Tutup</Button></div>
    </form>
  );
}

function Picture({ url, className, explain }: { url: string; className: string; explain?: boolean }) {
  const [failed, setFailed] = useState(false);
  if (failed) return explain ? <Notice tone="warn">Gambar tidak bisa dimuat. Pastikan yang disalin alamat gambarnya, bukan alamat halaman produk.</Notice> : <div className={`${className} grid place-items-center rounded-lg bg-page text-center text-xs text-muted`}>Gagal</div>;
  // eslint-disable-next-line @next/next/no-img-element -- situs statis, gambar dari toko luar
  return <img src={url} alt="" referrerPolicy="no-referrer" onError={() => setFailed(true)} className={`${className} shrink-0 rounded-lg bg-page object-cover`} />;
}
