import express from "express";
import cors from "cors";
import rateLimit from "express-rate-limit";
import OpenAI from "openai";

const app = express();
app.disable("x-powered-by");
const allowedOrigins = (process.env.ALLOWED_ORIGINS || "").split(",").map(v => v.trim()).filter(Boolean);
app.use(cors({ origin(origin, callback) {
  if (!origin || allowedOrigins.length === 0 || allowedOrigins.includes(origin)) return callback(null, true);
  return callback(new Error("Origin not allowed"));
} }));
app.use(express.json({ limit: "12mb" }));
app.use("/api/", rateLimit({ windowMs: 60_000, limit: 20, standardHeaders: true, legacyHeaders: false }));

const apiKey = process.env.OPENAI_API_KEY;
const model = process.env.OPENAI_MODEL || "gpt-5.4";
const configuredModels = (process.env.OPENAI_MODELS || model).split(",").map(v => v.trim()).filter(Boolean);
const allowedModels = [...new Set([model, ...configuredModels])];
const imageModel = process.env.OPENAI_IMAGE_MODEL || "gpt-image-1";
const client = apiKey ? new OpenAI({ apiKey }) : null;

app.get("/health", (_req, res) => res.json({
  ok: true, service: "TechMind AI", configured: Boolean(client),
  capabilities: { chat: true, imageUnderstanding: true, webSearch: true, imageGeneration: Boolean(client) }
}));
app.get("/api/models", (_req, res) => res.json({
  defaultModel: model, imageModel,
  models: allowedModels.map((id, index) => ({ id, label: index === 0 ? "Default AI" : id, type: "chat" })),
  capabilities: ["chat", "image-understanding", "web-search", "image-generation"]
}));

app.post("/api/chat", async (req, res) => {
  try {
    if (!client) return res.status(503).json({ error: "AI service is not configured yet." });
    const { message, previousResponseId, imageDataUrl, webSearch = false } = req.body ?? {};
    const requestedModel = typeof req.body?.model === "string" && req.body.model.trim() ? req.body.model.trim() : model;
    if (!allowedModels.includes(requestedModel)) return res.status(400).json({ error: "This AI model is not enabled on the server." });
    if (typeof message !== "string" || !message.trim()) return res.status(400).json({ error: "A non-empty message is required." });
    if (message.length > 12000) return res.status(413).json({ error: "Message is too long." });
    const content = [{ type: "input_text", text: message.trim() }];
    if (typeof imageDataUrl === "string") {
      if (!/^data:image\/(png|jpeg|jpg|webp|gif);base64,/.test(imageDataUrl)) return res.status(400).json({ error: "Only supported image data URLs are accepted." });
      if (imageDataUrl.length > 10_000_000) return res.status(413).json({ error: "Image is too large." });
      content.push({ type: "input_image", image_url: imageDataUrl, detail: "auto" });
    }
    const request = {
      model: requestedModel,
      instructions: "You are TechMind AI. Be helpful, accurate, friendly, and answer in the language used by the user. Do not claim tools or actions you did not perform.",
      input: [{ role: "user", content }], max_output_tokens: 1600
    };
    if (typeof previousResponseId === "string" && previousResponseId.length < 200) request.previous_response_id = previousResponseId;
    if (webSearch === true) request.tools = [{ type: "web_search" }];
    const response = await client.responses.create(request);
    res.json({ answer: response.output_text || "I could not create a text answer.", responseId: response.id, model: requestedModel });
  } catch (error) {
    console.error("TechMind chat error:", error?.status || "", error?.message || "unknown");
    res.status(500).json({ error: "AI request failed. Check the server configuration and try again." });
  }
});

app.post("/api/images", rateLimit({ windowMs: 60_000, limit: 3, standardHeaders: true, legacyHeaders: false }), async (req, res) => {
  try {
    if (!client) return res.status(503).json({ error: "AI service is not configured yet." });
    const prompt = typeof req.body?.prompt === "string" ? req.body.prompt.trim() : "";
    if (!prompt) return res.status(400).json({ error: "An image prompt is required." });
    if (prompt.length > 4000) return res.status(413).json({ error: "Image prompt is too long." });
    const result = await client.images.generate({ model: imageModel, prompt, size: "1024x1024" });
    const imageBase64 = result.data?.[0]?.b64_json;
    if (!imageBase64) return res.status(502).json({ error: "The image service returned no image." });
    res.json({ imageDataUrl: "data:image/png;base64," + imageBase64, model: imageModel });
  } catch (error) {
    console.error("TechMind image error:", error?.status || "", error?.message || "unknown");
    res.status(500).json({ error: "Image generation failed. Check model access and billing on the API account." });
  }
});

const port = Number(process.env.PORT || 8080);
app.listen(port, () => console.log(`TechMind AI backend listening on ${port}`));
