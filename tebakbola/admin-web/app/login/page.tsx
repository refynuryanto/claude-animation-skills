"use client";
import { useRouter } from "next/navigation";
import { useEffect, useState } from "react";
import { Button } from "@/components/ui/button";
import { Notice } from "@/components/ui/surface";
import { supabase, takeLoginError } from "@/lib/supabase";

export default function Login() {
  const router = useRouter();
  const [error, setError] = useState("");
  useEffect(() => {
    setError((old) => old || takeLoginError());
    void supabase.auth.getSession().then(({ data }) => { if (data.session) router.replace("/dashboard/"); });
  }, [router]);
  const login = async () => {
    const { error } = await supabase.auth.signInWithOAuth({
      provider: "google",
      options: { redirectTo: `${location.origin}/dashboard/`, queryParams: { prompt: "select_account" } },
    });
    if (error) setError("Login gagal dimulai. Coba lagi.");
  };
  return (
    <main className="grid min-h-dvh place-items-center bg-pitch p-6 text-white">
      <div className="w-full max-w-sm space-y-6">
        <div>
          <p className="font-(family-name:--font-brand) text-6xl text-lime">SLW Skor</p>
          <h1 className="mt-2 text-lg">Panel admin</h1>
        </div>
        {error && <Notice tone="error">{error}</Notice>}
        <Button className="min-h-12 w-full bg-lime text-ink hover:bg-white focus-visible:outline-lime" onClick={login}>Masuk dengan Google</Button>
      </div>
    </main>
  );
}
