import Anthropic from "npm:@anthropic-ai/sdk@1.25.0";
import type { GeneratedText } from "./quiz.ts";

/** Claude API, berbayar per pemakaian. */
export async function askClaude(apiKey: string, model: string | undefined, system: string, prompt: string, schema: Record<string, unknown>, signal: AbortSignal): Promise<GeneratedText> {
  try {
    const message = await new Anthropic({ apiKey, maxRetries: 1 }).beta.messages.stream({
      model: model ?? "claude-opus-5-6",
      max_tokens: 16_000,
      betas: ["server-side-fallback-2026-07-01"],
      fallbacks: "default",
      output_config: { effort: "medium", format: { type: "json_schema", schema } },
      system,
      messages: [{ role: "user", content: prompt }],
    }, { signal }).finalMessage();
    console.log("generate-quiz", message.model, message.stop_reason, JSON.stringify(message.usage));
    if (message.stop_reason === "refusal") return { error: "AI_REFUSED" };
    const text = message.content.findLast((block) => block.type === "text");
    return message.stop_reason === "end_turn" && text ? { text: text.text } : { error: "AI_FAILED" };
  } catch (error) {
    console.error(error);
    return { error: errorCode(error) };
  }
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
