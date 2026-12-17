# TechMind AI

Android AI assistant project. The Android app talks to a separate backend; the OpenAI API key is kept only on the backend.

## Backend deployment (Render / Railway / any Node 20 host)
1. Create a Node web service using the `backend` folder as its root directory.
2. Build command: `npm install`; start command: `npm start`.
3. Add environment variables in the hosting dashboard:
   - `OPENAI_API_KEY`: your API key (secret; never commit it)
   - `OPENAI_MODEL`: a chat model enabled for your API account (default: `gpt-5.4`)
   - `OPENAI_IMAGE_MODEL`: an image model enabled for your API account (default: `gpt-image-1`)
   - `ALLOWED_ORIGINS`: optional comma-separated browser origins; native Android requests do not send an Origin header
4. Deploy and check `https://YOUR-SERVICE/health`. It should return `ok: true` and `configured: true`.
5. In the Android app, open Settings and enter the service's HTTPS URL.

## Backend endpoints
- `GET /health`: service configuration and capability check.
- `GET /api/models`: configured chat/image model metadata.
- `POST /api/chat`: text chat, optional previous response continuation, web search, and image understanding.
- `POST /api/images`: image generation. JSON body: `{"prompt":"describe the image" }`; returns a PNG data URL.

## Security and cost controls
Never place the OpenAI API key in Android source, APK, or a public GitHub file. Set it only as a private environment secret on the backend host. The backend applies per-IP rate limits (chat/API and a stricter image-generation limit). Before public release, add user authentication, per-user quotas, monitoring, abuse controls, and a privacy policy. Image generation may incur separate API charges.

## Current app status
The Android client currently includes basic chat, server URL settings, web-search toggle, photo input, voice dictation, chat history, and text-to-speech. Image generation endpoint is present on the backend but still needs to be connected to the Android UI. Model/provider selection and video generation/editing tools are not yet implemented. Do not treat the current debug APK as a final public release.

## Build
Pushes to `main` trigger the GitHub Actions debug APK workflow. Download the `TechMindAI-debug-apk` artifact ZIP from the successful run and extract `app-debug.apk`.
