# DriveDeck Android Launcher

DriveDeck is a native Kotlin Android home launcher designed for Android 13 car infotainment head units.

## Features
- Landscape automotive dashboard
- Live clock and date
- Navigation shortcut (Google Maps / Waze)
- Music app shortcuts
- Phone dialer
- Android settings
- Installed applications browser
- Weather search shortcut
- Large touch-friendly controls
- Repository assistant for GitHub questions and reviewed code changes

## Build
The project uses Android Gradle Plugin 8.7.3, Kotlin 2.0.21 and Java 17.

Build the debug APK using:

    gradle assembleDebug

APK output:

    app/build/outputs/apk/debug/app-debug.apk

## Repository assistant

The `REPO AI` button opens an in-app assistant for asking questions about a GitHub repository and proposing code edits. The app sends repository context and prompts to the configured backend, which calls OpenAI. Review generated content carefully: GitHub commits are made directly to the selected branch only after you confirm the in-app commit prompt.

### Backend setup

1. Create an OpenAI API key at [OpenAI API keys](https://platform.openai.com/api-keys).
2. Create a GitHub OAuth App under your account's **Developer settings** and enable **Device flow** for it. The app requests the `repo` scope so it can read repository files and write commits to branches your GitHub account can access; that classic OAuth scope is broad and may include all repositories available to your account.
3. Deploy `server/` to a Node.js 20 host, or build its Dockerfile. Set `OPENAI_API_KEY` on the host. Optionally set `OPENAI_MODEL` (defaults to `gpt-4.1-mini`) and `PORT` (defaults to `8080`). Keep the API key only in the backend's secret settings; never put it in the Android app.
4. Configure the backend with HTTPS. Its health endpoint is `/api/health`.
5. Build and install the Android app, open **REPO AI**, enter the backend HTTPS URL and the GitHub OAuth App's client ID, and save settings. Connect GitHub, complete the one-time device authorization shown on screen, select a branch, and chat.

The OAuth access token stays in app memory and is not saved by DriveDeck. The backend validates it with GitHub for each request. The model receives selected text files from the chosen branch; do not use this assistant with repositories whose contents you do not want sent to OpenAI. Proposed changes are limited to eight text files per request and are committed as one commit after explicit confirmation. If the branch changes while a proposal is open, the backend rejects the stale proposal.

### Run the backend locally

From `server/`, install dependencies and start the service:

    npm install
    OPENAI_API_KEY=your-key npm start

Check the local service at `http://localhost:8080/api/health`. The Android app intentionally requires HTTPS because it sends a GitHub access token to the backend; deploy it behind HTTPS before connecting the app. Configure `OPENAI_API_KEY` through the host's secret manager instead of committing it to the repository.
