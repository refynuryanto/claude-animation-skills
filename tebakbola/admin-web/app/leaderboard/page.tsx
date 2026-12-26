"use client";
import { useState } from "react";
import { MonthSelect } from "@/components/month-select";
import { Shell } from "@/components/shell";
import { Badge, Card, Notice } from "@/components/ui/surface";
import { monthKey, monthLabel, number } from "@/lib/format";
import { rpc } from "@/lib/supabase";
import type { Winners } from "@/lib/types";
import { useLoad } from "@/lib/use-load";

export default function Page() {
  const [month, setMonth] = useState(() => monthKey());
  return <Shell title="Pemenang" actions={<MonthSelect value={month} onChange={setMonth} />}><Content key={month} month={month} /></Shell>;
}

function Content({ month }: { month: string }) {
  const { data, error } = useLoad(() => rpc<Winners>("admin_winners", { p_month: month }), month);
  if (error) return <Notice tone="error">{error}</Notice>;
  if (!data) return <p className="text-muted">Memuat...</p>;
  const winners = data.players.filter((p) => p.winner);
  const prize = data.unlocked ? data.prize_title : data.consolation_title;
  return (
    <>
      {!data.has_campaign ? <Notice tone="warn">Belum ada hadiah untuk {monthLabel(month)}. Atur dulu di Dashboard.</Notice>
        : !data.ended ? <Notice tone="warn">Bulan ini masih berjalan, jadi urutannya bisa berubah. Email pemenang muncul setelah bulan berakhir.</Notice>
        : data.open_matches > 0 ? <Notice tone="warn">Masih ada {data.open_matches} pertandingan tanpa skor akhir. Selesaikan dulu di menu Pertandingan sebelum mengumumkan pemenang.</Notice>
        : <Notice tone="success">{winners.length === 0 ? "Tidak ada pemain yang memenuhi syarat." : prize ? `Pemenang ${prize}: ${winners.map((w) => w.username).join(", ")}.` : "Target aktivitas tidak tercapai dan tidak ada hadiah pengganti."}</Notice>}
      <p className="text-sm text-muted">Peringkat memakai poin hadiah, yaitu poin tanpa bonus iklan. Klasemen baru dimulai otomatis setiap tanggal 1, jadi tidak perlu direset.</p>
      {data.players.length === 0 ? <Card>Belum ada poin di bulan ini.</Card> : (
        <div className="overflow-x-auto rounded-xl border border-line bg-white">
          <table className="w-full text-sm tabular-nums">
            <thead><tr className="border-b border-line text-left [&>th]:px-3 [&>th]:py-3 [&>th]:font-semibold">
              <th>Peringkat</th><th>Username</th><th className="text-right">Poin hadiah</th><th className="text-right">Poin klasemen</th><th className="text-right">Hari aktif</th><th className="text-right">Aktivitas</th><th>Status</th>
            </tr></thead>
            <tbody>
              {data.players.map((p) => (
                <tr key={p.rank} className="border-b border-line last:border-0 [&>td]:px-3 [&>td]:py-2.5">
                  <td>{p.rank}</td>
                  <td className="font-semibold">{p.username}{p.email && <a className="block font-normal text-primary underline" href={`mailto:${p.email}`}>{p.email}</a>}</td>
                  <td className="text-right font-semibold">{number(p.base_points)}</td><td className="text-right">{number(p.points)}</td>
                  <td className="whitespace-nowrap text-right">{p.active_days}{data.has_campaign && ` / ${data.min_active_days}`}</td>
                  <td className="whitespace-nowrap text-right">{number(p.activity)}{data.has_campaign && ` / ${data.min_activity}`}</td>
                  <td>{!data.has_campaign ? "-" : p.winner ? <Badge tone="good">{data.ended ? "Pemenang" : "Calon pemenang"}</Badge> : p.eligible ? <Badge tone="good">Layak klaim</Badge> : <Badge tone="bad">Belum memenuhi syarat</Badge>}</td>
                </tr>
              ))}
            </tbody>
          </table>
        </div>
      )}
    </>
  );
}
