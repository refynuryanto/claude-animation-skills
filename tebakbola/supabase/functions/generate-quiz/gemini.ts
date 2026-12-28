import type { GeneratedText } from "./quiz.ts";

// Dicoba berurutan: Google kadang memindahkan model keluar dari paket gratis (jawabannya 404 atau 429).
const MODELS = ["gemini-3.8-flash", "gemini-flash-latest", "gemini-flash-lite-latest"];

/** Google Gemini. Tanpa akun penagihan, kunci dari AI Studio memakai paket gratis. */
export async function askGemini(key: string, model: string | undefined, system: string, prompt: string, schema: unknown, signal: AbortSignal): Promise<GeneratedText> {
  let error = "AI_FAILED";
  for (const name of model ? [model] : MODELS) {
    const response = await fetch(`https://generativelanguage.googleapis.com/v1beta/models/${encodeURIComponent(name)}:generateContent`, {
      method: "POST",
      headers: { "Content-Type": "application/json", "x-goog-api-key": key },
      body: JSON.stringify({
        systemInstruction: { parts: [{ text: system }] },
        contents: [{ role: "user", parts: [{ text: prompt }] }],
        generationConfig: { maxOutputTokens: 16_000, responseFormat: { text: { mimeType: "APPLICATION_JSON", schema } } },
      }),
      signal,
    });
    if (!response.ok) {
      const detail = await response.text();
      console.error(name, response.status, detail.slice(0, 500));
      if (response.status === 401 || response.status === 403 || detail.includes("API_KEY_INVALID")) return { error: "AI_KEY" };
      if (response.status === 429 || response.status === 503) error = "AI_BUSY";
      else if (response.status !== 404) return { error: "AI_FAILED" };
      continue;
    }
    const data = await response.json();
    const candidate = data.candidates?.[0];
    console.log("generate-quiz", data.modelVersion, candidate?.finishReason, JSON.stringify(data.usageMetadata));
    if (data.promptFeedback?.blockReason || ["SAFETY", "PROHIBITED_CONTENT", "BLOCKLIST"].includes(candidate?.finishReason)) return { error: "AI_REFUSED" };
    if (candidate?.finishReason !== "STOP") return { error: "AI_FAILED" };
    const parts: { text?: string; thought?: boolean }[] = candidate.content?.parts ?? [];
    return { text: parts.filter((p) => !p.thought).map((p) => p.text ?? "").join("") };
  }
  return { error };
}
