"use client";
import { useEffect, useState } from "react";
import { MonthSelect } from "@/components/month-select";
import { Shell } from "@/components/shell";
import { Button } from "@/components/ui/button";
import { Field, Input, Switch, Textarea } from "@/components/ui/form";
import { Badge, Card, Notice } from "@/components/ui/surface";
import { monthKey, monthLabel, number, rupiah } from "@/lib/format";
import { rpc } from "@/lib/supabase";
import { termsTemplate } from "@/lib/terms";
import type { Campaign, Dashboard } from "@/lib/types";
import { useAction, useLoad } from "@/lib/use-load";

export default function Page() { return <Content />; }

function Content() {
  const [month, setMonth] = useState(() => monthKey());
  return (
    <Shell title="Dashboard" actions={<MonthSelect value={month} onChange={setMonth} ahead={2} />}>
      <Month key={month} month={month} />
    </Shell>
  );
}

function Tile({ label, value, note }: { label: string; value: string; note: string }) {
  return <Card><p className="text-sm text-muted">{label}</p><p className="mt-1 text-2xl font-semibold">{value}</p><p className="mt-1 text-xs text-muted">{note}</p></Card>;
}

function Month({ month }: { month: string }) {
  const { data, error, reload } = useLoad(() => rpc<Dashboard>("admin_dashboard", { p_month: month }), month);
  if (error) return <Notice tone="error">{error}</Notice>;
  if (!data) return <p className="text-muted">Memuat...</p>;
  const c = data.campaign;
  const revenue = (data.ads.total / 1000) * data.ecpm_idr;
  return (
    <>
      {!data.ssv_enabled && <Notice tone="warn">Pemeriksaan iklan sedang mati, jadi tayangan iklan belum tercatat di sini. Nyalakan sebelum rilis umum.</Notice>}
      <div className="grid gap-3 sm:grid-cols-2 xl:grid-cols-4">
        <Tile label="Iklan berhadiah ditonton" value={number(data.ads.total)} note={`2x poin ${data.ads.double}, 50:50 ${data.ads.fifty}, ulang kuis ${data.ads.retry}`} />
        <Tile label="Perkiraan pendapatan iklan" value={rupiah(revenue)} note="Hanya iklan berhadiah. Angka pasti ada di AdMob." />
        <Tile label="Pemain aktif hari ini" value={number(data.users_today)} note={`${number(data.users_month)} pemain aktif di bulan yang dipilih`} />
        <Tile label="Total pemain" value={number(data.users_total)} note="Semua akun terdaftar" />
      </div>
      <Card className="space-y-4">
        <div className="flex flex-wrap items-center gap-3">
          <h2 className="text-lg font-semibold">{c ? c.prize_title : `Belum ada hadiah untuk ${monthLabel(month)}`}</h2>
          {c && (!c.is_published ? <Badge>Draf</Badge> : c.unlocked_at ? <Badge tone="good">Terbuka</Badge> : <Badge tone="warn">Terkunci</Badge>)}
        </div>
        {c ? (
          <>
            <div>
              <div className="mb-1 flex justify-between text-sm"><span>Aktivitas semua pemain</span>
                <span>{number(data.progress)} dari {number(c.target_activity)} ({Math.floor((data.progress / c.target_activity) * 100)}%)</span></div>
              <div role="progressbar" aria-label="Aktivitas semua pemain" aria-valuemin={0} aria-valuemax={c.target_activity} aria-valuenow={Math.min(data.progress, c.target_activity)} className="h-3 overflow-hidden rounded-full bg-[#dcebdf]">
                <div className="h-full rounded-full bg-primary" style={{ width: `${Math.min(100, (data.progress / c.target_activity) * 100)}%` }} />
              </div>
            </div>
            {c.prize_cost_idr > 0 && (
              <Notice tone={revenue >= c.prize_cost_idr ? "success" : "warn"}>
                {revenue >= c.prize_cost_idr
                  ? `Perkiraan pendapatan sudah menutup modal hadiah ${rupiah(c.prize_cost_idr)}.`
                  : `Perkiraan pendapatan masih kurang ${rupiah(c.prize_cost_idr - revenue)} dari modal hadiah ${rupiah(c.prize_cost_idr)}.`}
              </Notice>
            )}
          </>
        ) : <p className="text-sm text-muted">{number(data.progress)} aktivitas tercatat di bulan ini. Isi formulir di bawah untuk membuat hadiah.</p>}
      </Card>
      <Ecpm value={data.ecpm_idr} onSaved={reload} />
      <CampaignForm month={month} campaign={c} onSaved={reload} />
    </>
  );
}

function Ecpm({ value, onSaved }: { value: number; onSaved: () => void }) {
  const [text, setText] = useState(String(value));
  const { busy, message, run } = useAction();
  return (
    <Card className="space-y-3">
      <form className="flex flex-wrap items-end gap-3" onSubmit={async (e) => { e.preventDefault(); if (await run(() => rpc("admin_set_ecpm", { p_ecpm_idr: Number(text) }), "eCPM tersimpan.")) onSaved(); }}>
        <Field label="eCPM iklan berhadiah (Rp)" hint="Pendapatan per 1.000 tayangan. Salin dari laporan AdMob untuk unit Rewarded." className="min-w-64 flex-1">
          <Input type="number" min={0} step="any" required value={text} onChange={(e) => setText(e.target.value)} />
        </Field>
        <Button type="submit" variant="outline" disabled={busy} className="sm:mb-5">Simpan eCPM</Button>
      </form>
      {message && <Notice tone={message.tone}>{message.text}</Notice>}
    </Card>
  );
}

const EMPTY = { prize_title: "", prize_image_url: "", consolation_title: "", terms: "", target_activity: 5000, min_active_days: 15, min_activity: 20, winner_count: 1, prize_cost_idr: 0, is_published: false };

function CampaignForm({ month, campaign, onSaved }: { month: string; campaign: Campaign | null; onSaved: () => void }) {
  const from = (c: Campaign | null) => c ? { ...EMPTY, ...c, prize_image_url: c.prize_image_url ?? "", consolation_title: c.consolation_title ?? "" } : EMPTY;
  const [f, setF] = useState(() => from(campaign));
  const { busy, message, setMessage, run } = useAction();
  useEffect(() => setF(from(campaign)), [campaign]);
  const set = (patch: Partial<typeof f>) => setF((old) => ({ ...old, ...patch }));
  const num = (key: "target_activity" | "min_active_days" | "min_activity" | "winner_count" | "prize_cost_idr", min: number, max?: number) =>
    <Input type="number" required min={min} max={max} value={Number.isNaN(f[key]) ? "" : f[key]} onChange={(e) => set({ [key]: e.target.valueAsNumber })} />;
  const live = campaign?.is_published && month <= monthKey();

  const save = async (e: React.FormEvent) => {
    e.preventDefault();
    if (f.is_published && f.terms.length < 100) return setMessage({ tone: "error", text: "Isi syarat & ketentuan dulu sebelum menampilkan hadiah." });
    if (f.is_published && f.terms.includes("[")) return setMessage({ tone: "error", text: "Masih ada bagian dalam [kurung siku] di syarat & ketentuan. Putuskan isinya, lalu hapus kurungnya." });
    if (await run(() => rpc("admin_save_campaign", { p_month: month, p: f }), f.is_published ? "Tersimpan dan tampil di aplikasi." : "Tersimpan sebagai draf.")) onSaved();
  };
  return (
    <Card>
      <form onSubmit={save} className="space-y-4">
        <h2 className="text-lg font-semibold">Pengaturan hadiah {monthLabel(month)}</h2>
        {live && <Notice tone="warn">Hadiah ini sudah tampil ke pemain. Hindari memperberat syarat di tengah bulan, dan samakan teks syarat & ketentuan bila angkanya berubah.</Notice>}
        <div className="grid gap-4 md:grid-cols-2">
          <Field label="Hadiah utama"><Input required minLength={3} maxLength={80} value={f.prize_title} onChange={(e) => set({ prize_title: e.target.value })} /></Field>
          <Field label="Hadiah pengganti (opsional)" hint="Diberikan bila target aktivitas tidak tercapai."><Input maxLength={80} value={f.consolation_title} onChange={(e) => set({ consolation_title: e.target.value })} /></Field>
          <Field label="Target aktivitas semua pemain" hint="Tebakan skor ditambah kuis yang pertama kali diselesaikan.">{num("target_activity", 1)}</Field>
          <Field label="Jumlah pemenang">{num("winner_count", 1, 10)}</Field>
          <Field label="Minimal hari aktif per pemain">{num("min_active_days", 0, 28)}</Field>
          <Field label="Minimal aktivitas per pemain">{num("min_activity", 0)}</Field>
          <Field label="Modal hadiah (Rp)" hint="Hanya terlihat di panel ini.">{num("prize_cost_idr", 0)}</Field>
          <Field label="Alamat gambar hadiah (opsional)" hint="Diawali https://"><Input type="url" pattern="https://.*" value={f.prize_image_url} onChange={(e) => set({ prize_image_url: e.target.value })} /></Field>
        </div>
        <Field label="Syarat & ketentuan"><Textarea rows={10} value={f.terms} onChange={(e) => set({ terms: e.target.value })} /></Field>
        <Button variant="outline" onClick={() => { if (!f.terms || confirm("Ganti teks yang ada dengan templat baru?")) set({ terms: termsTemplate(month, f) }); }}>Isi dari templat</Button>
        <div className="flex items-center gap-3"><Switch label="Tampilkan di aplikasi" checked={f.is_published} onChange={(v) => set({ is_published: v })} /><span className="text-sm font-semibold">Tampilkan di aplikasi</span></div>
        {message && <Notice tone={message.tone}>{message.text}</Notice>}
        <Button type="submit" disabled={busy}>{busy ? "Menyimpan..." : "Simpan hadiah"}</Button>
      </form>
    </Card>
  );
}
