package app.rewriteai;

import android.content.Context;
import android.content.SharedPreferences;

import java.text.SimpleDateFormat;
import java.util.Arrays;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/** Settings and counters only. No message text is ever stored. */
public class Prefs {
    public static final List<String> LANGUAGES =
            Arrays.asList("English (US)", "English (UK)", "English (India)");

    private final SharedPreferences sp;

    public Prefs(Context ctx) {
        sp = ctx.getApplicationContext().getSharedPreferences("rewriteai", Context.MODE_PRIVATE);
    }

    public boolean getFloatingEnabled() {
        return sp.getBoolean("floating", false);
    }

    public void setFloatingEnabled(boolean v) {
        sp.edit().putBoolean("floating", v).apply();
    }

    public Mode getMode() {
        return Mode.from(sp.getString("mode", null));
    }

    public void setMode(Mode v) {
        sp.edit().putString("mode", v.id).apply();
    }

    public String getLanguage() {
        String v = sp.getString("lang", LANGUAGES.get(0));
        return v != null ? v : LANGUAGES.get(0);
    }

    public void setLanguage(String v) {
        sp.edit().putString("lang", v).apply();
    }

    public String getBackend() {
        String v = sp.getString("backend", null);
        return v != null ? v : BuildConfig.DEFAULT_BACKEND;
    }

    public void setBackend(String v) {
        String trimmed = v.trim();
        while (trimmed.endsWith("/")) trimmed = trimmed.substring(0, trimmed.length() - 1);
        sp.edit().putString("backend", trimmed).apply();
    }

    public int getBubbleX() {
        return sp.getInt("bx", -1);
    }

    public void setBubbleX(int v) {
        sp.edit().putInt("bx", v).apply();
    }

    public int getBubbleY() {
        return sp.getInt("by", -1);
    }

    public void setBubbleY(int v) {
        sp.edit().putInt("by", v).apply();
    }

    public int getTotal() {
        return sp.getInt("total", 0);
    }

    public int today() {
        return day().equals(sp.getString("day", "")) ? sp.getInt("today", 0) : 0;
    }

    public void countRewrite(Mode mode) {
        String d = day();
        SharedPreferences.Editor e = sp.edit();
        e.putInt("total", getTotal() + 1);
        e.putInt("today", today() + 1).putString("day", d);
        e.putInt("m_" + mode.id, sp.getInt("m_" + mode.id, 0) + 1);
        e.apply();
    }

    public int modeCount(Mode m) {
        return sp.getInt("m_" + m.id, 0);
    }

    private String day() {
        return new SimpleDateFormat("yyyy-MM-dd", Locale.US).format(new Date());
    }
}
