# Rewrite AI (Java)

An Android app that improves your English writing inside any app. A small floating
button sits over apps like WhatsApp or Telegram. You type a message, tap the button, and
the app reads the focused text box, sends the text to a small backend, and shows an
improved version you can copy or put back with Replace. It never sends the message for
you and never reads password fields.

The Android app is written in **Java** (no Kotlin, no XML layouts; views are built in
code). The backend in `backend/` is **Node.js** serverless functions that hold the AI
model key server-side.

## How this project was built

I designed the product, specified the behavior, and tested builds on my own phone. The
code was written with AI assistance. The app was first built in Kotlin, then ported to
Java with the same architecture, and the UI was later simplified.

## Testing status (what is and is not verified)

- Compiles with JDK 17 / Android SDK 34, Android lint reports 0 errors.
- The exact backend request (URL, headers, JSON body) was checked against a live
  deployment and returned a correct rewrite.
- Paste-and-rewrite flow in the app was confirmed working on a physical Android phone.
- The floating button and Replace flow on the Java build, the redesigned home screen
  layout, and other devices are not independently verified.
- There are no automated unit or UI tests yet.

## Architecture (`app/src/main/java/app/rewriteai/`)

| File | Role |
|---|---|
| `MainActivity.java` | Home screen: text box, style chips, result. Floating-button control and an Advanced section. |
| `OverlayService.java` | Foreground service drawing the floating bubble and popup (WindowManager, TYPE_APPLICATION_OVERLAY). |
| `RewriteAccessibilityService.java` | Reads the focused text box only on user tap; writes back with ACTION_SET_TEXT; refuses password fields. |
| `Capture.java` | Result type for reading a text box (Found, NoField, Password, Empty). |
| `Rewriter.java` | HttpURLConnection JSON POST on a 2-thread pool; results returned to the main thread with a Handler. |
| `Prefs.java` | SharedPreferences for settings and per-style usage counts. No message text is stored. |
| `Mode.java` | Enum of 6 styles: Correct, Professional, Simple, Natural, Shorten, Vocabulary. |
| `Ui.java` | Colors and view-building helpers. |
| `RewriteException.java` | Exception with a user-safe message. |

## Backend (`backend/`)

- `api/rewrite.js`: validates the request, checks an `X-App-Token` header, calls the
  Gemini API, and returns the rewrite. The API key is read from an environment variable.
- `api/health.js`: reports whether the key is configured.

Environment variables (set in your hosting dashboard, never committed):
`GEMINI_API_KEY`, `APP_TOKEN` (shared app gate token), optional `GEMINI_MODELS`.

## Build

Requires JDK 17, Android SDK 34, Gradle 8.7.

1. Deploy `backend/` (it is set up for Vercel) with your own `GEMINI_API_KEY` and `APP_TOKEN`.
2. Create a local signing key:

       keytool -genkeypair -keystore ~/rewriteai-java-release.jks -alias rewriteai \
         -keyalg RSA -keysize 2048 -validity 10950

3. Set your values in the shell (use your own, never commit them), then build:

       export BACKEND_URL="https://your-backend.example.com"
       export APP_TOKEN="your-app-gate-token"
       export STORE_PASS="your-keystore-password"

       gradle assembleRelease \
         -PbackendUrl="$BACKEND_URL" \
         -PappToken="$APP_TOKEN" \
         -PstorePass="$STORE_PASS"

The app id is `app.rewriteai.javatest`, so it installs next to any other Rewrite AI build.
Note: the app token is compiled into the APK, so it is a light gate, not a strong secret.
Rate limiting and the server-side key are what protect the model quota.

## Permissions

Internet, display over other apps (floating button), foreground service, notifications,
and an Accessibility service the user enables manually.
