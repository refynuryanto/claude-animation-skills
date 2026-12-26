import { rpc } from "../_shared/rpc.ts";
import { type ApiFixture, type ApiStandings, apiError, type MatchRow, type Source, toMatchRow, toTableRows } from "./fixtures.ts";

const API = "https://v3.football.api-sports.io";

async function callApi<T>(path: string): Promise<T[]> {
  const response = await fetch(`${API}${path}`, {
    headers: { "x-apisports-key": Deno.env.get("API_FOOTBALL_KEY")! },
    signal: AbortSignal.timeout(20_000),
  });
  if (!response.ok) throw new Error(`API-Football HTTP ${response.status}`);
  const body = await response.json();
  const error = apiError(body);
  if (error) throw new Error(error);
  return body.response;
}

async function sync() {
  const plan = await rpc<{
    days: string[];
    fixture_ids: number[];
    sources: Source[];
    standings: { league_id: number; season: number } | null;
  }>("sync_plan");
  const pull = async (path: string): Promise<MatchRow[]> =>
    (await callApi<ApiFixture>(path)).map((f) => toMatchRow(f, plan.sources)).filter((row) => row !== null);

  const report: Record<string, unknown> = {};
  if (plan.fixture_ids.length) {
    try {
      const rows = await pull(`/fixtures?ids=${plan.fixture_ids.join("-")}`);
      report.scores = await rpc("sync_apply", { p_day: null, p_fixtures: rows });
    } catch (error) {
      console.error("skor", error);
      report.scores = String(error);
    }
  }
  for (const day of plan.days) {
    let rows: MatchRow[] = [];
    let failure: string | null = null;
    try {
      rows = await pull(`/fixtures?date=${day}`);
    } catch (error) {
      console.error(day, error);
      failure = String(error);
    }
    // Kegagalan ikut dicatat (private.sync_days.error) agar tanggal itu tidak diulang terus-menerus.
    const saved = await rpc("sync_apply", { p_day: day, p_fixtures: rows, p_error: failure });
    report[day] = failure ?? saved;
  }
  if (plan.standings) {
    const { league_id, season } = plan.standings;
    try {
      const rows = toTableRows(await callApi<ApiStandings>(`/standings?league=${league_id}&season=${season}`));
      report.standings = await rpc("sync_standings", { p_rows: rows });
    } catch (error) {
      console.error("klasemen", error);
      report.standings = String(error);
      await rpc("sync_standings", { p_rows: [], p_error: String(error) });
    }
  }
  return report;
}

/** Untuk mencocokkan private.sync_sources dengan data API. Memakai 2 permintaan. */
async function check() {
  type League = {
    league: { id: number; name: string };
    seasons: { year: number; current: boolean; end: string }[];
  };
  const summary = (l: League) => ({
    id: l.league.id,
    name: l.league.name,
    current: l.seasons.find((s) => s.current) ?? null,
  });
  const teams = await callApi<{ team: { id: number; name: string } }>("/teams?country=Indonesia");
  return {
    indonesian_leagues: (await callApi<League>("/leagues?country=Indonesia")).map(summary),
    national_teams: teams.map((t) => t.team).filter((t) => t.name.startsWith("Indonesia")),
  };
}

Deno.serve(async (request) => {
  try {
    const secret = request.headers.get("x-sync-secret");
    if (!secret || !(await rpc<boolean>("check_sync_secret", { p_secret: secret }))) {
      return new Response("forbidden", { status: 403 });
    }
    if (!Deno.env.get("API_FOOTBALL_KEY")) throw new Error("Secret API_FOOTBALL_KEY belum diisi");
    const mode = new URL(request.url).searchParams.get("mode");
    return Response.json(mode === "check" ? await check() : await sync());
  } catch (error) {
    console.error(error);
    return Response.json({ error: String(error) }, { status: 500 });
  }
});
