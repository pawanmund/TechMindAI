# TechMind AI

Android AI assistant project. The Android app talks to a separate backend; the OpenAI API key is kept only on the backend.

## Backend deployment (Render / Railway / any Node 20 host)
1. Create a Node web service using the `backend` folder as its root directory.
2. Build command: `npm install`; start command: `npm start`.
3. Add environment variables in the hosting dashboard:
   - `OPENAI_API_KEY`: your API key (secret; never commit it)
   - `OPENAI_MODEL`: default chat model enabled for your API account (default: `gpt-5.4`)
   - `OPENAI_MODELS`: optional comma-separated list of additional chat model IDs enabled for your API account; these appear in the Android model picker
   - `OPENAI_IMAGE_MODEL`: an image model enabled for your API account (default: `gpt-image-1`)
   - `ALLOWED_ORIGINS`: optional comma-separated browser origins; native Android requests do not send an Origin header
4. Deploy and check `https://YOUR-SERVICE/health`. It should return `ok: true` and `configured: true`.
5. In the Android app, open Settings and enter the service's HTTPS URL.

## Backend endpoints
- `GET /health`: service configuration and capability check.
- `GET /api/models`: configured chat model choices and image model metadata.
- `POST /api/chat`: text chat, optional previous response continuation, web search, and image understanding.
- `POST /api/images`: image generation. JSON body: `{"prompt":"describe the image"}`; returns a PNG data URL.

## Current Android app features
- Hindi/English AI chat through the configured backend
- Server-configured AI model picker with backend-side allow-list validation
- Optional web search
- Photo attachment for image understanding
- Voice dictation (uses the Android speech recognizer)
- Spoken answers (Android text-to-speech)
- Local chat history and clear-chat control
- AI image generation UI connected to `POST /api/images`

## Not yet implemented / release limitations
- Multiple AI providers (only the configured OpenAI backend is supported; model choices depend on `OPENAI_MODELS`)
- Video generation/editing tools
- User accounts, per-user quotas, and production abuse monitoring
- Full end-to-end testing against a deployed OpenAI API backend on a physical device

Do not treat a successful APK build as proof that the live AI service is configured. The backend must be deployed and supplied with a valid API key, and the app must be pointed at its HTTPS URL. Never place the OpenAI API key in Android source, APK, or a public GitHub file. Image generation may incur separate API charges.

## Build
Pushes to `main` trigger the GitHub Actions debug APK workflow. Download the `TechMindAI-debug-apk` artifact ZIP from the successful run and extract `app-debug.apk`.
