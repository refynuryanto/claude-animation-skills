import Anthropic from "npm:@anthropic-ai/sdk@1.25.0";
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

function errorCode(error: unknown): string {
  if (error instanceof Anthropic.APIUserAbortError || error instanceof Anthropic.APIConnectionTimeoutError) return "AI_TIMEOUT";
  if (!(error instanceof Anthropic.APIError)) return "AI_FAILED";
  if (error instanceof Anthropic.AuthenticationError || error instanceof Anthropic.PermissionDeniedError) return "AI_KEY";
  // Saldo habis bisa datang sebagai billing_error, atau sebagai 400 yang menyebut saldo di pesannya.
  if (error.type === "billing_error" || /credit balance/i.test(error.message)) return "AI_CREDIT";
  if (error instanceof Anthropic.RateLimitError || error.type === "overloaded_error") return "AI_BUSY";
  return "AI_FAILED";
}

Deno.serve(async (request) => {
  if (request.method === "OPTIONS") return new Response(null, { headers: CORS });
  const reply = (body: unknown, status = 200) => Response.json(body, { status, headers: CORS });
  try {
    const admin = await rpc(request, "admin_check").catch(() => false);
    if (admin !== true) return reply({ error: "ADMIN_ONLY" }, 403);
    const apiKey = Deno.env.get("ANTHROPIC_API_KEY")?.trim();
    if (!apiKey) return reply({ error: "AI_NO_KEY" }, 503);
    const order = readOrder(await request.json().catch(() => null));
    if (!order) return reply({ error: "INVALID_INPUT" }, 400);

    const used = [...new Set([...order.avoid, ...(await usedQuestions(request))])];
    const client = new Anthropic({ apiKey, maxRetries: 1 });
    const message = await client.beta.messages.stream({
      model: Deno.env.get("ANTHROPIC_MODEL")?.trim() || "claude-opus-5-6",
      max_tokens: 16_000,
      betas: ["server-side-fallback-2026-07-01"],
      fallbacks: "default",
      output_config: { effort: "medium", format: { type: "json_schema", schema: SCHEMA } },
      system: SYSTEM,
      messages: [{ role: "user", content: buildPrompt(order, used) }],
    }, { signal: AbortSignal.timeout(TIME_LIMIT) }).finalMessage();
    console.log("generate-quiz", message.model, message.stop_reason, JSON.stringify(message.usage));

    if (message.stop_reason === "refusal") return reply({ error: "AI_REFUSED" }, 422);
    const text = message.content.findLast((block) => block.type === "text");
    if (message.stop_reason !== "end_turn" || !text) return reply({ error: "AI_FAILED" }, 502);
    const result = JSON.parse(text.text);
    const questions = toQuestions(result.soal, order.count);
    if (!questions.length) return reply({ error: "AI_FAILED" }, 502);
    return reply({ title: String(result.judul).slice(0, 80), category: String(result.kategori).slice(0, 40), questions });
  } catch (error) {
    console.error(error);
    return reply({ error: errorCode(error) }, 502);
  }
});
