"use client";
import { CalendarDays, CircleHelp, LayoutDashboard, ListOrdered, LogOut, ShoppingBag, Trophy } from "lucide-react";
import Link from "next/link";
import { usePathname, useRouter } from "next/navigation";
import { useEffect, useState } from "react";
import { Button } from "@/components/ui/button";
import { rememberLoginError, rpc, supabase } from "@/lib/supabase";
import { cn } from "@/lib/utils";

const MENU = [
  { href: "/dashboard/", label: "Dashboard", icon: LayoutDashboard },
  { href: "/quizzes/", label: "Kuis", icon: CircleHelp },
  { href: "/matches/", label: "Pertandingan", icon: CalendarDays },
  { href: "/league/", label: "Liga 1", icon: ListOrdered },
  { href: "/leaderboard/", label: "Pemenang", icon: Trophy },
  { href: "/shop/", label: "Toko", icon: ShoppingBag },
];

/** Penjaga ini hanya untuk tampilan. Yang benar-benar menolak non-admin adalah database. */
export function Shell({ title, actions, children }: { title: string; actions?: React.ReactNode; children: React.ReactNode }) {
  const [access, setAccess] = useState<"checking" | "ok" | "denied" | { error: string }>("checking");
  const [email, setEmail] = useState("");
  const path = usePathname();
  const router = useRouter();

  useEffect(() => {
    let alive = true;
    const check = async () => {
      const { data } = await supabase.auth.getSession();
      if (!alive) return;
      if (!data.session) {
        await rememberLoginError();
        return router.replace("/login/");
      }
      setEmail(data.session.user.email ?? "");
      try {
        const ok = await rpc<boolean>("admin_check");
        if (alive) setAccess(ok ? "ok" : "denied");
      } catch (e) {
        if (alive) setAccess({ error: (e as Error).message });
      }
    };
    void check();
    const { data } = supabase.auth.onAuthStateChange((event) => { if (event === "SIGNED_OUT") router.replace("/login/"); });
    return () => { alive = false; data.subscription.unsubscribe(); };
  }, [router]);

  if (access !== "ok") {
    return (
      <main className="grid min-h-dvh place-items-center p-6 text-center">
        {access === "checking" ? <p className="text-muted">Memeriksa akses...</p> : (
          <div className="max-w-sm space-y-4">
            <h1 className="text-xl font-semibold">{access === "denied" ? "Akses ditolak" : "Tidak bisa memeriksa akses"}</h1>
            <p className="text-muted">{access === "denied" ? `${email} belum terdaftar sebagai admin.` : access.error}</p>
            <Button variant="outline" onClick={() => supabase.auth.signOut()}>Masuk dengan akun lain</Button>
          </div>
        )}
      </main>
    );
  }
  return (
    <div className="md:grid md:min-h-dvh md:grid-cols-[14rem_1fr]">
      <aside className="bg-pitch text-white md:sticky md:top-0 md:flex md:h-dvh md:flex-col md:p-4">
        <p className="px-4 pt-3 font-(family-name:--font-brand) text-3xl text-lime md:px-2 md:pb-4">SLW Skor</p>
        <nav aria-label="Menu utama" className="flex overflow-x-auto px-2 py-2 md:flex-col md:gap-1 md:p-0">
          {MENU.map(({ href, label, icon: Icon }) => {
            const active = path.startsWith(href.slice(0, -1));
            return (
              <Link key={href} href={href} aria-current={active ? "page" : undefined}
                className={cn("flex min-h-11 shrink-0 items-center gap-2 rounded-lg px-3 text-sm font-semibold focus-visible:outline-lime", active ? "bg-lime text-ink" : "hover:bg-pitch-2")}>
                <Icon className="size-4 max-sm:hidden" aria-hidden />{label}
              </Link>
            );
          })}
        </nav>
        <div className="mt-auto hidden px-2 text-xs md:block">
          <p className="truncate text-white/75" title={email}>{email}</p>
          <button type="button" onClick={() => supabase.auth.signOut()} className="mt-1 flex min-h-10 items-center gap-2 font-semibold hover:text-lime"><LogOut className="size-4" aria-hidden />Keluar</button>
        </div>
      </aside>
      <main className="mx-auto w-full max-w-6xl min-w-0 space-y-5 p-4 sm:p-6">
        <header className="flex flex-wrap items-center justify-between gap-3">
          <h1 className="text-2xl font-semibold">{title}</h1>
          <div className="flex items-center gap-2">{actions}
            <Button variant="ghost" className="md:hidden" onClick={() => supabase.auth.signOut()}>Keluar</Button>
          </div>
        </header>
        {children}
      </main>
    </div>
  );
}
