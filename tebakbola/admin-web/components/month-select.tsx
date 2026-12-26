"use client";
import { Select } from "@/components/ui/form";
import { monthKey, monthLabel } from "@/lib/format";

export function MonthSelect({ value, onChange, ahead = 0 }: { value: string; onChange: (v: string) => void; ahead?: number }) {
  const months = Array.from({ length: 7 + ahead }, (_, i) => monthKey(ahead - i));
  return (
    <Select aria-label="Bulan" className="w-auto" value={value} onChange={(e) => onChange(e.target.value)}>
      {months.map((m) => <option key={m} value={m}>{monthLabel(m)}</option>)}
    </Select>
  );
}
