import express from "express";
import cors from "cors";
import rateLimit from "express-rate-limit";
import OpenAI from "openai";

const app = express();
app.disable("x-powered-by");
app.use(cors());
app.use(express.json({ limit: "12mb" }));
app.use("/api/", rateLimit({ windowMs: 60_000, limit: 30, standardHeaders: true, legacyHeaders: false }));

const apiKey = process.env.OPENAI_API_KEY;
const model = process.env.OPENAI_MODEL || "gpt-5.4";
const client = apiKey ? new OpenAI({ apiKey }) : null;

app.get("/health", (_req, res) => res.json({ ok: true, service: "TechMind AI", configured: Boolean(client) }));

app.post("/api/chat", async (req, res) => {
  try {
    if (!client) return res.status(503).json({ error: "AI service is not configured yet." });
    const { message, previousResponseId, imageDataUrl, webSearch = false } = req.body ?? {};
    if (typeof message !== "string" || !message.trim()) {
      return res.status(400).json({ error: "A non-empty message is required." });
    }
    if (message.length > 12000) return res.status(413).json({ error: "Message is too long." });

    const content = [{ type: "input_text", text: message.trim() }];
    if (typeof imageDataUrl === "string" && imageDataUrl.startsWith("data:image/")) {
      if (imageDataUrl.length > 10_000_000) return res.status(413).json({ error: "Image is too large." });
      content.push({ type: "input_image", image_url: imageDataUrl, detail: "auto" });
    }

    const request = {
      model,
      instructions: "You are TechMind AI. Be helpful, accurate, friendly, and answer in the language used by the user. Do not claim tools or actions you did not perform.",
      input: [{ role: "user", content }],
      max_output_tokens: 1600
    };
    if (typeof previousResponseId === "string" && previousResponseId.length < 200) {
      request.previous_response_id = previousResponseId;
    }
    if (webSearch === true) request.tools = [{ type: "web_search" }];

    const response = await client.responses.create(request);
    res.json({ answer: response.output_text || "I could not create a text answer.", responseId: response.id, model });
  } catch (error) {
    console.error("TechMind API error:", error?.status || "", error?.message || "unknown");
    res.status(500).json({ error: "AI request failed. Check the server configuration and try again." });
  }
});

const port = Number(process.env.PORT || 8080);
app.listen(port, () => console.log(`TechMind AI backend listening on ${port}`));
