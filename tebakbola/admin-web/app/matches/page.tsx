"use client";
import { useState } from "react";
import { Shell } from "@/components/shell";
import { Button } from "@/components/ui/button";
import { Field, Input } from "@/components/ui/form";
import { Badge, Card, Notice } from "@/components/ui/surface";
import { dateTime, number, wibToIso } from "@/lib/format";
import { rpc } from "@/lib/supabase";
import type { MatchRow } from "@/lib/types";
import { useAction, useLoad } from "@/lib/use-load";

export default function Page() { return <Shell title="Pertandingan"><Content /></Shell>; }

function Content() {
  const { data, error, reload } = useLoad(() => rpc<MatchRow[]>("admin_matches"), "all");
  if (error) return <Notice tone="error">{error}</Notice>;
  if (!data) return <p className="text-muted">Memuat...</p>;
  const now = Date.now();
  const open = data.filter((m) => m.status === "UPCOMING" || m.status === "LIVE");
  const groups = [
    { title: "Menunggu skor", rows: open.filter((m) => Date.parse(m.kickoff_time) <= now) },
    { title: "Akan datang", rows: open.filter((m) => Date.parse(m.kickoff_time) > now).reverse() },
    { title: "Selesai atau batal, 14 hari terakhir", rows: data.filter((m) => !open.includes(m)) },
  ];
  return (
    <>
      <p className="text-sm text-muted">Pertandingan dari API-Football dan skornya terisi otomatis. Isi skor sendiri hanya bila otomatisnya keliru atau untuk pertandingan yang Anda buat. Pertandingan otomatis yang Anda ubah tidak akan diperbarui robot lagi.</p>
      <AddMatch onSaved={reload} />
      {groups.map((g) => (
        <section key={g.title} className="space-y-2">
          <h2 className="font-semibold">{g.title} ({g.rows.length})</h2>
          {g.rows.length > 0 && <Card className="divide-y divide-line py-1 sm:py-1">{g.rows.map((m) => <Row key={`${m.id}${m.status}${m.home_score}${m.away_score}`} m={m} started={Date.parse(m.kickoff_time) <= now} onSaved={reload} />)}</Card>}
        </section>
      ))}
    </>
  );
}

function AddMatch({ onSaved }: { onSaved: () => void }) {
  const empty = { league: "", home: "", away: "", kickoff: "" };
  const [f, setF] = useState(empty);
  const { busy, message, run } = useAction();
  const input = (k: keyof typeof empty, type = "text") => <Input required type={type} maxLength={type === "text" ? 60 : undefined} value={f[k]} onChange={(e) => setF({ ...f, [k]: e.target.value })} />;
  return (
    <Card>
      <form className="space-y-3" onSubmit={async (e) => {
        e.preventDefault();
        if (await run(() => rpc("admin_add_match", { p_league: f.league, p_home: f.home, p_away: f.away, p_kickoff: wibToIso(f.kickoff) }), "Pertandingan ditambahkan.")) { setF(empty); onSaved(); }
      }}>
        <h2 className="font-semibold">Tambah pertandingan</h2>
        <div className="grid gap-3 sm:grid-cols-2 lg:grid-cols-4">
          <Field label="Liga">{input("league")}</Field><Field label="Tuan rumah">{input("home")}</Field>
          <Field label="Tim tamu">{input("away")}</Field><Field label="Kickoff (WIB)">{input("kickoff", "datetime-local")}</Field>
        </div>
        {message && <Notice tone={message.tone}>{message.text}</Notice>}
        <Button type="submit" disabled={busy}>Tambah</Button>
      </form>
    </Card>
  );
}

function Row({ m, started, onSaved }: { m: MatchRow; started: boolean; onSaved: () => void }) {
  const [home, setHome] = useState(m.home_score?.toString() ?? "");
  const [away, setAway] = useState(m.away_score?.toString() ?? "");
  const { busy, message, run } = useAction();
  const name = `${m.home_team} vs ${m.away_team}`;
  const act = async (question: string, action: () => Promise<unknown>) => { if (confirm(question) && await run(action, "Tersimpan.")) onSaved(); };
  const score = (label: string, value: string, set: (v: string) => void) =>
    <Input type="number" min={0} max={99} required aria-label={`Skor ${label}`} className="w-16 text-center" value={value} onChange={(e) => set(e.target.value)} />;
  return (
    <div className="space-y-2 py-3">
      <div className="flex flex-wrap items-center gap-3">
        <div className="min-w-56 flex-1">
          <p className="font-semibold">{name}</p>
          <p className="text-sm text-muted">{m.league_name}, {dateTime(m.kickoff_time)} WIB, {number(m.predictions)} tebakan</p>
        </div>
        {m.status === "CANCELLED" ? <Badge tone="bad">Batal</Badge> : m.from_api && !m.is_manual ? <Badge>Otomatis</Badge> : <Badge tone="warn">Manual</Badge>}
        {started && m.status !== "CANCELLED" && (
          <form className="flex items-center gap-2" onSubmit={(e) => { e.preventDefault(); void act(`Simpan skor ${name}: ${home}-${away} dan hitung poin semua pemain?`, () => rpc("admin_finish_match", { p_id: m.id, p_home: Number(home), p_away: Number(away) })); }}>
            {score(m.home_team, home, setHome)}<span aria-hidden>-</span>{score(m.away_team, away, setAway)}
            <Button type="submit" variant="outline" disabled={busy}>Simpan skor</Button>
          </form>
        )}
        {m.status !== "CANCELLED" && m.status !== "FINISHED" && <Button variant="danger" disabled={busy} onClick={() => act(`Batalkan ${name}? Tebakannya tidak akan mendapat poin.`, () => rpc("admin_cancel_match", { p_id: m.id }))}>Batalkan</Button>}
      </div>
      {message?.tone === "error" && <Notice tone="error">{message.text}</Notice>}
    </div>
  );
}
