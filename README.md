# TechMind AI

Android AI assistant project. The Android app talks to a separate backend; the OpenAI API key is kept only on the backend.

## Backend deployment (Render / Railway / any Node 20 host)
1. Create a Node web service using the `backend` folder as its root directory.
2. Build command: `npm install`; start command: `npm start`.
3. Add environment variables in the hosting dashboard:
   - `OPENAI_API_KEY`: your API key (secret; never commit it)
   - `OPENAI_MODEL`: `gpt-5.4` (or a model enabled for your API account)
4. Deploy and check `https://YOUR-SERVICE/health`. It should return `ok: true` and `configured: true`.
5. In the Android app, open Settings and enter the service's HTTPS URL.

## Included backend endpoints
- `GET /health`: service configuration check.
- `POST /api/chat`: text chat, optional previous response continuation, optional web search, and optional image input data URL.

## Security
Never place the OpenAI API key in Android source, APK, or a public GitHub file. Set it only as a private environment secret on the backend host. The backend applies basic per-IP rate limiting; production deployments should also add user authentication, quotas, monitoring, and abuse controls before public release.

## Build
Pushes to `main` trigger the GitHub Actions debug APK workflow. Download the `TechMindAI-debug-apk` artifact ZIP from the successful run and extract `app-debug.apk`.
