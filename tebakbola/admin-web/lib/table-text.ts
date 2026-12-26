export interface TableRow { team: string; win: number; draw: number; loss: number; goals_for: number; goals_against: number; adjustment: number }

export const toText = (rows: TableRow[]) => rows.map((r) =>
  [r.team, r.win, r.draw, r.loss, r.goals_for, r.goals_against, ...(r.adjustment ? [r.adjustment] : [])].join("; ")).join("\n");

/** Satu tim per baris: nama; menang; seri; kalah; gol masuk; gol kemasukan; penyesuaian poin (boleh kosong). */
export function parseTable(text: string): { rows: TableRow[]; errors: string[]; warnings: string[] } {
  const rows: TableRow[] = [];
  const errors: string[] = [];
  text.split("\n").forEach((line, i) => {
    if (!line.trim()) return;
    const [team = "", ...cells] = line.split(/[;\t]/).map((c) => c.trim());
    while (cells.length > 5 && cells.at(-1) === "") cells.pop();
    const values = cells.map((c) => (/^[+-]?\d{1,3}$/.test(c) ? Number(c) : NaN));
    if (!team || values.length < 5 || values.length > 6 || values.some(Number.isNaN) || values.slice(0, 5).some((v) => v < 0)) {
      errors.push(`Baris ${i + 1} harus berisi nama tim lalu 5 angka, dipisah titik koma.`);
      return;
    }
    if (rows.some((r) => r.team.toLowerCase() === team.toLowerCase())) { errors.push(`Baris ${i + 1}: ${team} tertulis dua kali.`); return; }
    const [win, draw, loss, goals_for, goals_against, adjustment = 0] = values as [number, number, number, number, number, number?];
    rows.push({ team, win, draw, loss, goals_for, goals_against, adjustment });
  });
  if (!errors.length && (rows.length < 2 || rows.length > 30)) errors.push("Isi 2 sampai 30 tim.");
  const sum = (key: "win" | "loss" | "draw" | "goals_for" | "goals_against") => rows.reduce((n, r) => n + r[key], 0);
  const warnings: string[] = [];
  if (!errors.length) {
    if (sum("win") !== sum("loss")) warnings.push(`Jumlah menang (${sum("win")}) dan kalah (${sum("loss")}) semua tim seharusnya sama.`);
    if (sum("draw") % 2) warnings.push("Jumlah seri semua tim seharusnya genap.");
    if (sum("goals_for") !== sum("goals_against")) warnings.push(`Jumlah gol masuk (${sum("goals_for")}) dan kemasukan (${sum("goals_against")}) seharusnya sama.`);
  }
  return { rows, errors, warnings };
}
