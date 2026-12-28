import { askClaude } from "./claude.ts";
import { askGemini } from "./gemini.ts";
import { buildPrompt, readOrder, SCHEMA, SYSTEM, toQuestions } from "./quiz.ts";

const CORS = {
  "Access-Control-Allow-Origin": "*",
  "Access-Control-Allow-Headers": "authorization, apikey, content-type, x-client-info",
};
// Supabase memutus permintaan pada detik ke-150; berhenti lebih dulu supaya admin mendapat pesan yang jelas.
const TIME_LIMIT = 135_000;

/** Memakai login admin yang sedang membuka panel; database yang memutuskan haknya. */
async function rpc(request: Request, name: string, params: unknown = {}): Promise<unknown> {
  const response = await fetch(`${Deno.env.get("SUPABASE_URL")}/rest/v1/rpc/${name}`, {
    method: "POST",
    headers: {
      "Content-Type": "application/json",
      apikey: request.headers.get("apikey") ?? "",
      Authorization: request.headers.get("authorization") ?? "",
    },
    body: JSON.stringify(params),
  });
  if (!response.ok) throw new Error(`${name}: ${response.status}`);
  return response.json();
}

/** Pertanyaan dari 15 kuis terbaru, supaya tidak terulang. */
async function usedQuestions(request: Request): Promise<string[]> {
  const quizzes = (await rpc(request, "admin_quizzes")) as { id: string }[];
  const details = await Promise.all(quizzes.slice(0, 15).map((q) => rpc(request, "admin_quiz", { p_id: q.id })));
  return details.flatMap((d) => (d as { questions: { question_text: string }[] }).questions.map((q) => q.question_text)).slice(0, 250);
}

const secret = (name: string) => Deno.env.get(name)?.trim() || undefined;

Deno.serve(async (request) => {
  if (request.method === "OPTIONS") return new Response(null, { headers: CORS });
  const reply = (body: unknown, status = 200) => Response.json(body, { status, headers: CORS });
  try {
    const admin = await rpc(request, "admin_check").catch(() => false);
    if (admin !== true) return reply({ error: "ADMIN_ONLY" }, 403);
    // Yang gratis didahulukan. Bila kuotanya habis, tidak diam-diam pindah ke yang berbayar.
    const gemini = secret("GEMINI_API_KEY");
    const claude = secret("ANTHROPIC_API_KEY");
    if (!gemini && !claude) return reply({ error: "AI_NO_KEY" }, 503);
    const order = readOrder(await request.json().catch(() => null));
    if (!order) return reply({ error: "INVALID_INPUT" }, 400);

    const used = [...new Set([...order.avoid, ...(await usedQuestions(request))])];
    const prompt = buildPrompt(order, used);
    const signal = AbortSignal.timeout(TIME_LIMIT);
    const answer = gemini
      ? await askGemini(gemini, secret("GEMINI_MODEL"), SYSTEM, prompt, SCHEMA, signal)
      : await askClaude(claude!, secret("ANTHROPIC_MODEL"), SYSTEM, prompt, SCHEMA, signal);
    if ("error" in answer) return reply({ error: answer.error }, 502);
    const result = JSON.parse(answer.text);
    const questions = toQuestions(result.soal, order.count);
    if (!questions.length) return reply({ error: "AI_FAILED" }, 502);
    return reply({ title: String(result.judul).slice(0, 80), category: String(result.kategori).slice(0, 40), questions });
  } catch (error) {
    console.error(error);
    return reply({ error: error instanceof DOMException && error.name === "TimeoutError" ? "AI_TIMEOUT" : "AI_FAILED" }, 502);
  }
});
