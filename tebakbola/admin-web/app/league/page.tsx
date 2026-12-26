"use client";
import { useState } from "react";
import { Shell } from "@/components/shell";
import { Button } from "@/components/ui/button";
import { Field, Textarea } from "@/components/ui/form";
import { Card, Notice } from "@/components/ui/surface";
import { dateTime } from "@/lib/format";
import { rpc } from "@/lib/supabase";
import { parseTable, toText } from "@/lib/table-text";
import type { League } from "@/lib/types";
import { useAction, useLoad } from "@/lib/use-load";

export default function Page() { return <Shell title="Klasemen Liga 1"><Content /></Shell>; }

function Content() {
  const { data, error, reload } = useLoad(() => rpc<League>("admin_league"), "all");
  if (error) return <Notice tone="error">{error}</Notice>;
  if (!data) return <p className="text-muted">Memuat...</p>;
  const automatic = data.source === "API" && !data.error;
  return (
    <>
      <Status data={data} automatic={automatic} />
      {data.standings.length > 0 && <Table data={data} />}
      {!automatic && <Editor key={data.updated_at} data={data} onSaved={reload} />}
    </>
  );
}

function Status({ data, automatic }: { data: League; automatic: boolean }) {
  if (automatic) return <Notice tone="success">Klasemen diambil otomatis dari API-Football. Tidak ada yang perlu diisi.</Notice>;
  if (!data.checked_at) return <Notice tone="warn">Robot belum mencoba mengambil klasemen. Pasang kode robot yang baru, lalu tunggu sekitar 5 menit.</Notice>;
  return (
    <Notice tone="warn">
      <p>{data.standings.length ? "Klasemen dihitung dari tabel yang Anda isi ditambah hasil pertandingan sesudahnya." : "Klasemen belum tampil di aplikasi. Isi tabelnya sekali di bawah."}</p>
      {data.error && <p className="mt-1">Klasemen otomatis tidak tersedia. Jawaban API: {data.error}</p>}
    </Notice>
  );
}

function Table({ data }: { data: League }) {
  return (
    <Card className="overflow-x-auto">
      <table className="w-full min-w-md text-sm tabular-nums">
        <caption className="mb-2 text-left text-muted">Yang tampil di aplikasi. Tabel terakhir disimpan {data.updated_at ? `${dateTime(data.updated_at)} WIB` : "-"}.</caption>
        <thead><tr className="border-b border-line text-right text-muted"><th className="py-2 text-left">#</th><th className="text-left">Klub</th>{["Main", "M", "S", "K", "Gol", "Poin"].map((h) => <th key={h} className="px-2">{h}</th>)}</tr></thead>
        <tbody>{data.standings.map((r) => (
          <tr key={r.team} className="border-b border-line text-right last:border-0">
            <td className="py-2 text-left">{r.position}</td><td className="text-left font-semibold">{r.team}</td>
            {[r.played, r.win, r.draw, r.loss, `${r.goals_for}-${r.goals_against}`].map((v, i) => <td key={i} className="px-2">{v}</td>)}
            <td className="px-2 font-semibold">{r.points}{r.adjustment !== 0 && <span className="font-normal text-muted"> ({r.adjustment > 0 ? "+" : ""}{r.adjustment})</span>}</td>
          </tr>
        ))}</tbody>
      </table>
    </Card>
  );
}

function Editor({ data, onSaved }: { data: League; onSaved: () => void }) {
  const [text, setText] = useState(() => toText(data.standings));
  const { busy, message, run } = useAction();
  const { rows, errors, warnings } = parseTable(text);
  return (
    <Card>
      <form className="space-y-3" onSubmit={async (e) => {
        e.preventDefault();
        if (confirm(`Simpan klasemen ${rows.length} tim? Pastikan semua hasil yang sudah selesai termasuk di dalamnya.`) && await run(() => rpc("admin_save_league", { p_rows: rows }), "Klasemen tersimpan.")) onSaved();
      }}>
        <h2 className="font-semibold">Isi atau perbaiki klasemen</h2>
        <p className="text-sm text-muted">Satu tim per baris: <b>nama; menang; seri; kalah; gol masuk; gol kemasukan</b>. Bila ada sanksi, tambahkan angka ketujuh, misalnya <b>-3</b>. Isi saat tidak ada pertandingan Liga 1 yang sedang berjalan. Hasil sesudahnya ditambahkan otomatis.</p>
        {data.unknown.length > 0 && <Notice tone="warn">Robot memakai nama ini, tetapi belum ada di tabel: <b>{data.unknown.join(", ")}</b>. Tulis namanya persis seperti itu supaya hasilnya ikut dihitung.</Notice>}
        <Field label="Tabel klasemen"><Textarea rows={18} spellCheck={false} className="font-mono" placeholder="Persija Jakarta; 9; 3; 2; 24; 10" value={text} onChange={(e) => setText(e.target.value)} /></Field>
        {text.trim() !== "" && [...errors, ...warnings].length > 0 && <Notice tone={errors.length ? "error" : "warn"}>{[...errors, ...warnings].map((m) => <p key={m}>{m}</p>)}</Notice>}
        {message && <Notice tone={message.tone}>{message.text}</Notice>}
        <Button type="submit" disabled={busy || errors.length > 0}>Simpan klasemen</Button>
      </form>
    </Card>
  );
}
