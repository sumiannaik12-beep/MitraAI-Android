const MODEL = "gemini-3.8-flash";
const MAX_MESSAGE_CHARS = 6000;
const MAX_HISTORY = 12;

function json(data, status = 200) {
  return new Response(JSON.stringify(data), {
    status,
    headers: {
      "content-type": "application/json; charset=utf-8",
      "access-control-allow-origin": "*",
      "access-control-allow-methods": "POST, OPTIONS",
      "access-control-allow-headers": "content-type"
    }
  });
}

export default {
  async fetch(request, env) {
    if (request.method === "OPTIONS") {
      return new Response(null, {
        headers: {
          "access-control-allow-origin": "*",
          "access-control-allow-methods": "POST, OPTIONS",
          "access-control-allow-headers": "content-type"
        }
      });
    }

    if (request.method !== "POST") return json({ error: "Use POST." }, 405);
    if (!env.GEMINI_API_KEY) return json({ error: "Server AI key is not configured." }, 503);

    try {
      const body = await request.json();
      const messages = Array.isArray(body.messages) ? body.messages.slice(-MAX_HISTORY) : [];
      const contents = [];

      for (const item of messages) {
        const role = item?.role === "model" ? "model" : "user";
        const text = typeof item?.text === "string" ? item.text.trim() : "";
        if (!text || text.length > MAX_MESSAGE_CHARS) continue;
        contents.push({ role, parts: [{ text }] });
      }

      if (!contents.length || contents[contents.length - 1].role !== "user") {
        return json({ error: "A user message is required." }, 400);
      }

      const response = await fetch(
        `https://generativelanguage.googleapis.com/v1beta/models/${MODEL}:generateContent?key=${encodeURIComponent(env.GEMINI_API_KEY)}`,
        {
          method: "POST",
          headers: { "content-type": "application/json" },
          body: JSON.stringify({
            systemInstruction: {
              parts: [{
                text: "You are Mitra AI, a helpful, respectful and friendly assistant. Reply naturally in the language the user uses. Support Hindi in Roman script, Odia in Roman script, and English. Keep answers clear and age-appropriate. Do not claim to be human. If unsure, say so."
              }]
            },
            contents,
            generationConfig: { maxOutputTokens: 700 }
          })
        }
      );

      const data = await response.json();
      if (!response.ok) {
        return json({ error: data?.error?.message || "AI provider request failed." }, 502);
      }

      const reply = data?.candidates?.[0]?.content?.parts
        ?.map(part => part.text || "")
        .join("")
        .trim();

      if (!reply) return json({ error: "AI returned an empty reply." }, 502);
      return json({ reply });
    } catch (error) {
      return json({ error: "Request could not be processed." }, 400);
    }
  }
};
