// Jalankan: node --test tests/sync.test.ts
import { test } from "node:test";
import assert from "node:assert/strict";
import { type ApiFixture, apiError, type Source, toMatchRow, toTableRows } from "../functions/sync-matches/fixtures.ts";

const sources: Source[] = [
  { label: "Timnas Indonesia", league_id: null, team_name: "Indonesia" },
  { label: "Liga Inggris", league_id: 39, team_name: null },
];
const make = (short: string, o: { league?: number; home?: string; goals?: number[]; ft?: (number | null)[] } = {}): ApiFixture => ({
  fixture: { id: 1, date: "2026-12-26T12:30:00+00:00", status: { short } },
  league: { id: o.league ?? 39 },
  teams: { home: { name: o.home ?? "Arsenal", logo: "https://media.api-sports.io/football/teams/42.png" }, away: { name: "Chelsea" } },
  goals: { home: o.goals?.[0] ?? null, away: o.goals?.[1] ?? null },
  score: { fulltime: { home: o.ft?.[0] ?? null, away: o.ft?.[1] ?? null } },
});

test("menyaring liga dan tim", () => {
  assert.equal(toMatchRow(make("NS"), sources)?.league_name, "Liga Inggris");
  assert.equal(toMatchRow(make("NS", { league: 999, home: "Indonesia" }), sources)?.league_name, "Timnas Indonesia");
  assert.equal(toMatchRow(make("NS", { league: 999, home: "Indonesia U23" }), sources), null);
  assert.equal(toMatchRow(make("NS", { league: 999 }), sources), null);
});
test("logo ikut disimpan, null bila tidak ada", () => {
  const row = toMatchRow(make("NS"), sources)!;
  assert.deepEqual([row.home_logo_url, row.away_logo_url], ["https://media.api-sports.io/football/teams/42.png", null]);
});
test("memakai skor 90 menit untuk perpanjangan waktu dan penalti", () => {
  for (const code of ["AET", "PEN"]) {
    const row = toMatchRow(make(code, { goals: [3, 2], ft: [1, 1] }), sources)!;
    assert.deepEqual([row.status, row.home_score, row.away_score], ["FINISHED", 1, 1]);
  }
  assert.equal(toMatchRow(make("ET", { goals: [2, 1], ft: [1, 1] }), sources)!.home_score, 1);
});
test("status lain", () => {
  assert.equal(toMatchRow(make("1H", { goals: [1, 0] }), sources)!.home_score, 1);
  assert.equal(toMatchRow(make("PST"), sources)!.status, "CANCELLED");
  assert.equal(toMatchRow(make("TBD"), sources), null);
  assert.equal(toMatchRow(make("FT", { goals: [1, 0] }), sources), null);
});
test("membaca kesalahan yang dibalas dengan HTTP 200", () => {
  assert.equal(apiError({ errors: [] }), null);
  assert.equal(apiError({ errors: { plan: "Free plans do not have access" } }), "Free plans do not have access");
});
test("klasemen memakai grup terbesar, kosong bila tidak ada", () => {
  const team = (rank: number, name: string) => ({
    rank, points: 7, team: { name }, all: { win: 2, draw: 1, lose: 0, goals: { for: 5, against: 1 } },
  });
  const rows = toTableRows([{ league: { standings: [[team(1, "A")], [team(1, "B"), team(2, "C")]] } }]);
  assert.deepEqual(rows.map((r) => r.team), ["B", "C"]);
  assert.deepEqual(rows[0], { rank: 1, points: 7, team: "B", logo_url: null, win: 2, draw: 1, loss: 0, goals_for: 5, goals_against: 1 });
  assert.deepEqual(toTableRows([]), []);
});
