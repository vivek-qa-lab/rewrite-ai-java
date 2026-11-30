package app.rewriteai;

import android.os.Handler;
import android.os.Looper;

import org.json.JSONException;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.SocketTimeoutException;
import java.net.URL;
import java.net.UnknownHostException;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Talks to the Rewrite AI backend. Text leaves the phone only when rewrite() is called. */
public final class Rewriter {
    private static final ExecutorService pool = Executors.newFixedThreadPool(2);
    private static final Handler main = new Handler(Looper.getMainLooper());

    public interface OkCallback { void onOk(String out); }
    public interface FailCallback { void onFail(String message); }
    public interface HealthCallback { void onResult(boolean ok, String message); }

    private Rewriter() {}

    public static boolean isConfigured(Prefs p) {
        return p.getBackend().startsWith("https://");
    }

    /** Runs on a background thread, calls back on the main thread. Text is sent only when this is called. */
    public static void rewrite(final Prefs p, final String text, final Mode mode,
                               final OkCallback onOk, final FailCallback onFail) {
        pool.execute(() -> {
            try {
                final String out = call(p, text, mode);
                main.post(() -> onOk.onOk(out));
            } catch (RewriteException e) {
                main.post(() -> onFail.onFail(e.getUserMessage()));
            } catch (Exception e) {
                main.post(() -> onFail.onFail("Something went wrong. Please try again."));
            }
        });
    }

    /** Opens the connection early so the first rewrite skips the TLS handshake and cold start. Sends no user text. */
    public static void warm(final Prefs p) {
        if (!isConfigured(p)) return;
        pool.execute(() -> {
            try {
                HttpURLConnection c = open(p, "/api/health", "GET");
                c.getResponseCode();
                c.getInputStream().close();
            } catch (Exception ignored) {}
        });
    }

    public static void health(final Prefs p, final HealthCallback cb) {
        pool.execute(() -> {
            boolean ok;
            String msg;
            try {
                if (!isConfigured(p)) throw new RewriteException("No backend set. Add the backend address in Settings.");
                HttpURLConnection c = open(p, "/api/health", "GET");
                int code = c.getResponseCode();
                if (code == 200) { ok = true; msg = "Connected. Ready to rewrite."; }
                else { ok = false; msg = "Backend answered with error " + code + "."; }
            } catch (RewriteException e) { ok = false; msg = e.getUserMessage();
            } catch (UnknownHostException e) { ok = false; msg = "No internet connection.";
            } catch (SocketTimeoutException e) { ok = false; msg = "Backend timed out.";
            } catch (IOException e) { ok = false; msg = "Could not reach the backend."; }
            final boolean fOk = ok;
            final String fMsg = msg;
            main.post(() -> cb.onResult(fOk, fMsg));
        });
    }

    private static HttpURLConnection open(Prefs p, String path, String method) throws IOException {
        HttpURLConnection c = (HttpURLConnection) new URL(p.getBackend() + path).openConnection();
        c.setRequestMethod(method);
        c.setConnectTimeout(8000);
        c.setReadTimeout(25000);
        if (!BuildConfig.APP_TOKEN.isEmpty()) c.setRequestProperty("X-App-Token", BuildConfig.APP_TOKEN);
        return c;
    }

    private static String call(Prefs p, String text, Mode mode) throws RewriteException {
        if (!isConfigured(p)) throw new RewriteException("AI is not connected yet. Add the backend address in Settings.");
        if (text.length() > 2000) throw new RewriteException("Text is too long. Keep it under 2000 characters.");
        try {
            HttpURLConnection c = open(p, "/api/rewrite", "POST");
            c.setDoOutput(true);
            c.setRequestProperty("Content-Type", "application/json; charset=utf-8");
            String body = new JSONObject()
                    .put("text", text)
                    .put("mode", mode.id)
                    .put("language", p.getLanguage())
                    .toString();
            OutputStream os = c.getOutputStream();
            try {
                os.write(body.getBytes(StandardCharsets.UTF_8));
            } finally {
                os.close();
            }
            int code = c.getResponseCode();
            InputStream stream = (code >= 200 && code < 300) ? c.getInputStream() : c.getErrorStream();
            String resp = readAll(stream);
            if (code == 429) throw new RewriteException("Too many requests. Wait a few seconds and try again.");
            if (code < 200 || code >= 300) throw new RewriteException("The AI service had a problem (error " + code + "). Try again.");
            String out = new JSONObject(resp).optString("text", "").trim();
            if (out.isEmpty()) throw new RewriteException("The AI returned nothing. Try again.");
            return out;
        } catch (UnknownHostException e) {
            throw new RewriteException("No internet connection.");
        } catch (SocketTimeoutException e) {
            throw new RewriteException("The request timed out. Check your connection and try again.");
        } catch (IOException e) {
            throw new RewriteException("Could not reach the AI service. Check your connection.");
        } catch (JSONException e) {
            throw new RewriteException("The AI service had a problem. Try again.");
        }
    }

    private static String readAll(InputStream in) throws IOException {
        if (in == null) return "";
        StringBuilder sb = new StringBuilder();
        BufferedReader r = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8));
        try {
            String line;
            while ((line = r.readLine()) != null) sb.append(line).append('\n');
        } finally {
            r.close();
        }
        return sb.toString();
    }
}
