export interface Campaign {
  prize_title: string; prize_image_url: string | null; consolation_title: string | null; terms: string;
  target_activity: number; min_active_days: number; min_activity: number; winner_count: number;
  prize_cost_idr: number; is_published: boolean; unlocked_at: string | null;
}
export interface Dashboard {
  progress: number; campaign: Campaign | null;
  ads: { total: number; double: number; fifty: number; retry: number };
  ecpm_idr: number; ssv_enabled: boolean; users_total: number; users_today: number; users_month: number;
}
export interface QuizRow { id: string; title: string; category: string | null; is_active: boolean; questions: number; players: number }
export type Letter = "A" | "B" | "C" | "D";
export interface Question {
  id?: string; question_text: string; option_a: string; option_b: string; option_c: string; option_d: string;
  correct_option: Letter; points: number;
}
/** reason dan doubtful hanya untuk pemeriksaan di panel; tidak ikut disimpan. */
export interface GeneratedQuestion extends Question { reason: string; doubtful: boolean }
export interface QuizDetail { id: string; title: string; category: string | null; is_active: boolean; questions: Question[] }
export interface MatchRow {
  id: string; league_name: string; home_team: string; away_team: string; kickoff_time: string;
  status: "UPCOMING" | "LIVE" | "FINISHED" | "CANCELLED"; home_score: number | null; away_score: number | null;
  from_api: boolean; is_manual: boolean; predictions: number;
}
export interface Player {
  rank: number; username: string; points: number; base_points: number; active_days: number; activity: number;
  eligible: boolean; winner: boolean; email: string | null;
}
export interface Winners {
  ended: boolean; unlocked: boolean; has_campaign: boolean; open_matches: number; min_active_days: number | null;
  min_activity: number | null; winner_count: number | null; prize_title: string | null; consolation_title: string | null;
  players: Player[];
}
export interface League {
  label: string | null; source: "API" | "MANUAL" | null; updated_at: string | null; checked_at: string | null;
  error: string | null; unknown: string[];
  standings: (import("./table-text.ts").TableRow & { position: number; played: number; points: number })[];
}
export interface Product { id: string; title: string; price_label: string; image_url: string; affiliate_url: string; is_active: boolean; category: string }
