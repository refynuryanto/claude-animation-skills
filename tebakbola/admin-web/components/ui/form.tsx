import { cn } from "@/lib/utils";

const field = "w-full rounded-lg border border-line bg-white px-3 text-base sm:text-sm disabled:bg-page";
export const Input = ({ className, ...p }: React.ComponentProps<"input">) => <input className={cn(field, "h-10", className)} {...p} />;
export const Textarea = ({ className, ...p }: React.ComponentProps<"textarea">) => <textarea className={cn(field, "py-2 leading-relaxed", className)} {...p} />;
export const Select = ({ className, ...p }: React.ComponentProps<"select">) => <select className={cn(field, "h-10", className)} {...p} />;

export function Field({ label, hint, className, children }: { label: string; hint?: string; className?: string; children: React.ReactNode }) {
  return (
    <label className={cn("block", className)}>
      <span className="mb-1 block text-sm font-semibold">{label}</span>
      {children}
      {hint && <span className="mt-1 block text-xs text-muted">{hint}</span>}
    </label>
  );
}

export function Switch({ checked, onChange, label, disabled }: { checked: boolean; onChange: (v: boolean) => void; label: string; disabled?: boolean }) {
  return (
    <button type="button" role="switch" aria-checked={checked} aria-label={label} disabled={disabled} onClick={() => onChange(!checked)}
      className={cn("relative h-6 w-11 shrink-0 rounded-full transition-colors disabled:opacity-50", checked ? "bg-primary" : "bg-[#8a988f]")}>
      <span className={cn("absolute left-0.5 top-0.5 size-5 rounded-full bg-white transition-transform", checked && "translate-x-5")} />
    </button>
  );
}
