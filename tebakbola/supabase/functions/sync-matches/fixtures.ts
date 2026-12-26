// Menerjemahkan jawaban API-Football v3 (/fixtures) ke bentuk tabel matches.
// https://www.api-football.com/documentation-v3

export type Source = { label: string; league_id: number | null; team_name: string | null };

export type ApiFixture = {
  fixture: { id: number; date: string; status: { short: string } };
  league: { id: number };
  teams: { home: { name: string; logo?: string | null }; away: { name: string; logo?: string | null } };
  goals: { home: number | null; away: number | null };
  score: { fulltime: { home: number | null; away: number | null } };
};

export type MatchRow = {
  external_id: number;
  league_name: string;
  home_team: string;
  away_team: string;
  home_logo_url: string | null;
  away_logo_url: string | null;
  kickoff_time: string;
  status: "UPCOMING" | "LIVE" | "FINISHED" | "CANCELLED";
  home_score: number | null;
  away_score: number | null;
};

const FINISHED = new Set(["FT", "AET", "PEN"]);
const AFTER_90 = new Set(["ET", "BT", "P"]);
const LIVE = new Set(["1H", "HT", "2H", "ET", "BT", "P", "SUSP", "INT", "LIVE"]);
const CANCELLED = new Set(["PST", "CANC", "ABD", "AWD", "WO"]);

/** Null bila bukan liga/tim yang diikuti, atau statusnya belum bisa dipakai. */
export function toMatchRow(item: ApiFixture, sources: Source[]): MatchRow | null {
  const { fixture, league, teams, goals, score } = item;
  const source = sources.find((s) =>
    s.team_name ? teams.home.name === s.team_name || teams.away.name === s.team_name : s.league_id === league.id
  );
  if (!source) return null;

  const base = {
    external_id: fixture.id,
    league_name: source.label,
    home_team: teams.home.name,
    away_team: teams.away.name,
    home_logo_url: teams.home.logo ?? null,
    away_logo_url: teams.away.logo ?? null,
    kickoff_time: fixture.date,
  };
  const code = fixture.status.short;
  if (code === "NS") return { ...base, status: "UPCOMING", home_score: null, away_score: null };
  if (CANCELLED.has(code)) return { ...base, status: "CANCELLED", home_score: null, away_score: null };
  if (FINISHED.has(code)) {
    // Skor 90 menit: gol perpanjangan waktu dan adu penalti tidak dihitung.
    const { home, away } = score.fulltime;
    if (home === null || away === null) return null; // belum lengkap, coba lagi putaran berikutnya
    return { ...base, status: "FINISHED", home_score: home, away_score: away };
  }
  if (LIVE.has(code)) {
    const now = AFTER_90.has(code) ? score.fulltime : goals;
    return { ...base, status: "LIVE", home_score: now.home, away_score: now.away };
  }
  return null; // TBD (jam belum pasti) dan kode baru yang tidak dikenal
}

type ApiStanding = {
  rank: number;
  points: number;
  team: { name: string; logo?: string | null };
  all: { win: number; draw: number; lose: number; goals: { for: number; against: number } };
};
export type ApiStandings = { league: { standings: ApiStanding[][] } };

/** Bila ada beberapa grup (misalnya babak juara), yang dipakai adalah tabel terbesar. */
export function toTableRows(response: ApiStandings[]) {
  const groups = response[0]?.league.standings ?? [];
  const table = groups.reduce<ApiStanding[]>((best, group) => group.length > best.length ? group : best, []);
  return table.map(({ rank, points, team, all }) => ({
    rank,
    points,
    team: team.name,
    logo_url: team.logo ?? null,
    win: all.win,
    draw: all.draw,
    loss: all.lose,
    goals_for: all.goals.for,
    goals_against: all.goals.against,
  }));
}

/** API ini membalas HTTP 200 walau gagal; kesalahannya ada di field `errors` (array atau objek). */
export function apiError(body: { errors?: unknown }): string | null {
  const errors = Object.values((body.errors ?? {}) as Record<string, unknown>);
  return errors.length ? errors.map(String).join("; ") : null;
}
