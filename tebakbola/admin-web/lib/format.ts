const WIB = "Asia/Jakarta";
export const number = (n: number) => n.toLocaleString("id-ID");
export const rupiah = (n: number) => `Rp ${Math.round(n).toLocaleString("id-ID")}`;
export const dateTime = (iso: string) =>
  new Date(iso).toLocaleString("id-ID", { timeZone: WIB, weekday: "short", day: "numeric", month: "short", hour: "2-digit", minute: "2-digit" });

/** "2026-12-01" untuk bulan berjalan (WIB), digeser sebanyak offset bulan. */
export function monthKey(offset = 0, now = new Date()): string {
  const [y, m] = now.toLocaleDateString("en-CA", { timeZone: WIB }).split("-").map(Number);
  return new Date(Date.UTC(y, m - 1 + offset, 1)).toISOString().slice(0, 10);
}
export const monthLabel = (key: string) =>
  new Date(`${key}T00:00:00Z`).toLocaleDateString("id-ID", { timeZone: "UTC", month: "long", year: "numeric" });

/** Nilai <input type="datetime-local"> selalu dibaca sebagai WIB, di mana pun admin berada. */
export const wibToIso = (local: string) => new Date(`${local}:00+07:00`).toISOString();
