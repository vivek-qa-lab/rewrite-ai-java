package app.rewriteai;

import static app.rewriteai.Ui.C;
import static app.rewriteai.Ui.dp;
import static app.rewriteai.Ui.label;
import static app.rewriteai.Ui.pill;
import static app.rewriteai.Ui.round;

import android.Manifest;
import android.app.Activity;
import android.app.AlertDialog;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.ComponentName;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.provider.Settings;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.AdapterView;
import android.widget.ArrayAdapter;
import android.widget.EditText;
import android.widget.HorizontalScrollView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Spinner;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;

import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/**
 * Home screen: rewriting is the main thing on it. Setup, diagnostics and usage
 * live in the Advanced section at the bottom, collapsed by default.
 */
public class MainActivity extends Activity {

    private Prefs prefs;
    private ScrollView scroll;

    // hero (rewrite)
    private EditText pasteBox;
    private TextView pasteResult;
    private TextView timeLine;
    private String pasteOut;
    private Mode pasteMode = Mode.CORRECT;
    private final Map<Mode, TextView> chips = new EnumMap<>(Mode.class);

    // floating button
    private Switch toggle;
    private TextView floatStatus;
    private TextView a11yLine;

    // advanced
    private LinearLayout advancedBody;
    private TextView advancedArrow;
    private boolean advancedOpen;
    private TextView aiStatus;
    private TextView stats;

    private interface IntCallback { void onSelected(int position); }

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        prefs = new Prefs(this);
        pasteMode = prefs.getMode();
        getWindow().setStatusBarColor(C.BG);
        getWindow().setNavigationBarColor(C.BG);
        scroll = new ScrollView(this);
        scroll.setBackgroundColor(C.BG);
        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setPadding(dp(this, 20), dp(this, 32), dp(this, 20), dp(this, 48));
        scroll.addView(col);
        setContentView(scroll);
        build(col);
        if (Build.VERSION.SDK_INT >= 33 && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED)
            requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, 1);
        handle(getIntent());
    }

    @Override
    protected void onNewIntent(Intent i) {
        super.onNewIntent(i);
        handle(i);
    }

    private void handle(Intent i) {
        if (i != null && i.getBooleanExtra("paste", false)) {
            i.removeExtra("paste");
            scroll.post(() -> {
                scroll.smoothScrollTo(0, 0);
                pasteBox.requestFocus();
            });
            pasteBox.postDelayed(this::pasteFromClipboard, 400);
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        reconcileFloatingState();
        refresh();
        // Start the floating icon once the user has allowed it
        if (prefs.getFloatingEnabled() && Settings.canDrawOverlays(this) && !OverlayService.running) startOverlay();
        scroll.postDelayed(this::refresh, 900);
        checkBackend();
    }

    /** A service that cannot draw over apps is not really running; stop it so status and reality agree. */
    private void reconcileFloatingState() {
        if (OverlayService.running && !Settings.canDrawOverlays(this))
            stopService(new Intent(this, OverlayService.class));
    }

    private void build(LinearLayout col) {
        buildHeader(col);
        buildHero(col);
        buildFloatingCard(col);
        buildAdvanced(col);
    }

    // ---------- header ----------
    private void buildHeader(LinearLayout col) {
        LinearLayout h = new LinearLayout(this);
        h.setGravity(Gravity.CENTER_VERTICAL);
        h.setPadding(0, 0, 0, dp(this, 20));
        ImageView logo = new ImageView(this);
        logo.setImageResource(R.drawable.ic_sparkle);
        GradientDrawable logoBg = new GradientDrawable(GradientDrawable.Orientation.TL_BR, new int[]{C.ACCENT, C.ACCENT2});
        logoBg.setCornerRadius(dp(this, 14));
        logo.setBackground(logoBg);
        int dp10 = dp(this, 10);
        logo.setPadding(dp10, dp10, dp10, dp10);
        h.addView(logo, new LinearLayout.LayoutParams(dp(this, 42), dp(this, 42)));
        TextView title = label(this, "Rewrite AI", 22f, C.TEXT, true);
        title.setPadding(dp(this, 14), 0, 0, 0);
        h.addView(title, new LinearLayout.LayoutParams(0, -2, 1f));
        col.addView(h);
    }

    // ---------- hero: rewrite ----------
    private void buildHero(LinearLayout col) {
        LinearLayout hero = card(col);
        int dp12 = dp(this, 12);

        pasteBox = new EditText(this);
        pasteBox.setHint("Type or paste your text");
        pasteBox.setHintTextColor(C.MUTED);
        pasteBox.setTextColor(C.TEXT);
        pasteBox.setTextSize(16f);
        pasteBox.setBackground(round(this, C.CARD2, 16));
        pasteBox.setPadding(dp(this, 14), dp12, dp(this, 14), dp12);
        pasteBox.setMinLines(4);
        pasteBox.setGravity(Gravity.TOP);
        pasteBox.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
        hero.addView(pasteBox, new LinearLayout.LayoutParams(-1, -2));

        // style chips
        LinearLayout chipRow = new LinearLayout(this);
        chips.clear();
        for (final Mode m : Mode.values()) {
            TextView t = label(this, m.label, 12f, C.TEXT);
            t.setPadding(dp(this, 12), dp(this, 7), dp(this, 12), dp(this, 7));
            t.setOnClickListener(v -> { pasteMode = m; prefs.setMode(m); refreshChips(); });
            chips.put(m, t);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-2, -2);
            lp.rightMargin = dp(this, 8);
            chipRow.addView(t, lp);
        }
        refreshChips();
        HorizontalScrollView hs = new HorizontalScrollView(this);
        hs.setHorizontalScrollBarEnabled(false);
        hs.addView(chipRow);
        LinearLayout.LayoutParams hsLp = new LinearLayout.LayoutParams(-1, -2);
        hsLp.topMargin = dp12;
        hero.addView(hs, hsLp);

        // language, quiet row
        LinearLayout langRow = new LinearLayout(this);
        langRow.setGravity(Gravity.CENTER_VERTICAL);
        langRow.setPadding(0, dp(this, 10), 0, 0);
        langRow.addView(label(this, "Language", 12f, C.MUTED), new LinearLayout.LayoutParams(0, -2, 1f));
        int langSel = Math.max(0, Prefs.LANGUAGES.indexOf(prefs.getLanguage()));
        langRow.addView(spinner(Prefs.LANGUAGES, langSel, pos -> prefs.setLanguage(Prefs.LANGUAGES.get(pos))));
        hero.addView(langRow);

        // actions
        LinearLayout actions = new LinearLayout(this);
        actions.setPadding(0, dp(this, 14), 0, 0);
        actions.addView(pill(this, "Paste", false, this::pasteFromClipboard), new LinearLayout.LayoutParams(0, -2, 1f));
        LinearLayout.LayoutParams rw = new LinearLayout.LayoutParams(0, -2, 2f);
        rw.leftMargin = dp(this, 10);
        actions.addView(pill(this, "Rewrite", true, this::pasteRewrite), rw);
        hero.addView(actions);

        // result
        TextView imp = label(this, "IMPROVED", 11f, C.ACCENT2, true);
        imp.setPadding(0, dp(this, 18), 0, dp(this, 6));
        hero.addView(imp);
        pasteResult = label(this, "Your rewritten text appears here", 16f, C.MUTED);
        hero.addView(pasteResult);
        timeLine = label(this, "", 11f, C.MUTED);
        timeLine.setPadding(0, dp(this, 4), 0, 0);
        hero.addView(timeLine);
        LinearLayout copyRow = new LinearLayout(this);
        copyRow.setPadding(0, dp(this, 12), 0, 0);
        copyRow.addView(pill(this, "Copy", false, () -> {
            String t = pasteOut;
            if (t == null) {
                toast("Nothing to copy yet");
            } else {
                ((ClipboardManager) getSystemService(CLIPBOARD_SERVICE)).setPrimaryClip(ClipData.newPlainText("Rewrite AI", t));
                toast("Copied");
            }
        }), new LinearLayout.LayoutParams(-1, -2));
        hero.addView(copyRow);
    }

    private void refreshChips() {
        for (Map.Entry<Mode, TextView> e : chips.entrySet()) {
            if (e.getKey() == pasteMode) {
                GradientDrawable g = new GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT,
                        new int[]{C.ACCENT, C.ACCENT2});
                g.setCornerRadius(dp(this, 14));
                e.getValue().setBackground(g);
            } else {
                e.getValue().setBackground(round(this, C.CARD2, 14));
            }
        }
    }

    // ---------- floating button card ----------
    private void buildFloatingCard(LinearLayout col) {
        LinearLayout su = card(col);
        LinearLayout row = new LinearLayout(this);
        row.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout tt = new LinearLayout(this);
        tt.setOrientation(LinearLayout.VERTICAL);
        tt.addView(label(this, "Floating button", 16f, C.TEXT, true));
        TextView sub = label(this, "Rewrite inside any app", 12f, C.MUTED);
        sub.setPadding(0, dp(this, 2), 0, 0);
        tt.addView(sub);
        row.addView(tt, new LinearLayout.LayoutParams(0, -2, 1f));
        toggle = new Switch(this);
        toggle.setOnCheckedChangeListener((btn, on) -> { if (on != prefs.getFloatingEnabled()) onToggle(on); });
        row.addView(toggle);
        su.addView(row);

        floatStatus = label(this, "", 13f, C.MUTED);
        floatStatus.setPadding(0, dp(this, 10), 0, 0);
        su.addView(floatStatus);
        a11yLine = label(this, "", 13f, C.MUTED);
        a11yLine.setPadding(0, dp(this, 6), 0, 0);
        a11yLine.setOnClickListener(v -> showA11yDisclosure());
        su.addView(a11yLine);

        TextView help = label(this, "Permission help", 13f, C.ACCENT2);
        help.setPadding(0, dp(this, 10), 0, 0);
        help.setOnClickListener(v -> showTrouble());
        su.addView(help);
    }

    // ---------- advanced ----------
    private void buildAdvanced(LinearLayout col) {
        LinearLayout wrap = card(col);
        LinearLayout head = new LinearLayout(this);
        head.setGravity(Gravity.CENTER_VERTICAL);
        head.addView(label(this, "Advanced", 14f, C.MUTED, true), new LinearLayout.LayoutParams(0, -2, 1f));
        advancedArrow = label(this, ">", 14f, C.MUTED);
        head.addView(advancedArrow);
        head.setOnClickListener(v -> toggleAdvanced());
        wrap.addView(head);

        advancedBody = new LinearLayout(this);
        advancedBody.setOrientation(LinearLayout.VERTICAL);
        advancedBody.setVisibility(View.GONE);
        wrap.addView(advancedBody);

        // AI connection
        TextView aiT = label(this, "AI CONNECTION", 11f, C.ACCENT2, true);
        aiT.setPadding(0, dp(this, 16), 0, dp(this, 6));
        advancedBody.addView(aiT);
        aiStatus = label(this, "Checking...", 14f, C.TEXT);
        advancedBody.addView(aiStatus);
        advancedBody.addView(pill(this, "Test connection", false, this::checkBackend), topMargin(8));

        // usage
        TextView uT = label(this, "USAGE", 11f, C.ACCENT2, true);
        uT.setPadding(0, dp(this, 16), 0, dp(this, 6));
        advancedBody.addView(uT);
        stats = label(this, "", 14f, C.TEXT);
        advancedBody.addView(stats);
        TextView note = label(this, "Only counts are stored on this phone. Your messages are never saved.", 12f, C.MUTED);
        note.setPadding(0, dp(this, 6), 0, 0);
        advancedBody.addView(note);

        // settings
        TextView sT = label(this, "SETTINGS", 11f, C.ACCENT2, true);
        sT.setPadding(0, dp(this, 16), 0, dp(this, 6));
        advancedBody.addView(sT);
        advancedBody.addView(label(this, "Backend address", 12f, C.MUTED));
        final EditText be = new EditText(this);
        be.setText(prefs.getBackend());
        be.setHint("https://...");
        be.setHintTextColor(C.MUTED);
        be.setTextColor(C.TEXT);
        be.setTextSize(14f);
        be.setBackground(round(this, C.CARD2, 12));
        int dp10 = dp(this, 10);
        be.setPadding(dp(this, 12), dp10, dp(this, 12), dp10);
        be.setSingleLine(true);
        be.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_URI);
        LinearLayout.LayoutParams tm4 = new LinearLayout.LayoutParams(-1, -2);
        tm4.topMargin = dp(this, 4);
        advancedBody.addView(be, tm4);
        advancedBody.addView(pill(this, "Save address", false, () -> {
            prefs.setBackend(be.getText().toString());
            toast("Saved");
            checkBackend();
        }), topMargin(8));
        LinearLayout sr = new LinearLayout(this);
        sr.setPadding(0, dp(this, 10), 0, 0);
        sr.addView(pill(this, "Privacy policy", false, this::showPrivacy));
        sr.addView(pill(this, "App permissions", false, () ->
                startActivity(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:" + getPackageName())))), leftMargin(8));
        advancedBody.addView(sr);
        TextView footer = label(this, "Rewrite AI never sends a message for you. You always review and press send yourself.", 12f, C.MUTED);
        footer.setPadding(0, dp(this, 14), 0, 0);
        advancedBody.addView(footer);
    }

    private void toggleAdvanced() {
        advancedOpen = !advancedOpen;
        advancedBody.setVisibility(advancedOpen ? View.VISIBLE : View.GONE);
        advancedArrow.setText(advancedOpen ? "v" : ">");
    }

    private LinearLayout card(LinearLayout parent) {
        LinearLayout c = new LinearLayout(this);
        c.setOrientation(LinearLayout.VERTICAL);
        c.setBackground(round(this, C.CARD, 22));
        c.setPadding(dp(this, 18), dp(this, 16), dp(this, 18), dp(this, 16));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.topMargin = dp(this, 16);
        parent.addView(c, lp);
        return c;
    }

    private LinearLayout.LayoutParams topMargin(int dpv) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-2, -2);
        lp.topMargin = dp(this, dpv);
        return lp;
    }

    private LinearLayout.LayoutParams leftMargin(int dpv) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-2, -2);
        lp.leftMargin = dp(this, dpv);
        return lp;
    }

    private Spinner spinner(List<String> items, int sel, final IntCallback onSel) {
        Spinner sp = new Spinner(this);
        ArrayAdapter<String> adapter = new ArrayAdapter<String>(this, android.R.layout.simple_spinner_item, items) {
            @Override
            public View getView(int p, View v, ViewGroup g) {
                TextView t = (TextView) super.getView(p, v, g);
                t.setTextColor(C.TEXT);
                t.setTextSize(13f);
                t.setGravity(Gravity.END);
                return t;
            }

            @Override
            public View getDropDownView(int p, View v, ViewGroup g) {
                TextView t = (TextView) super.getDropDownView(p, v, g);
                t.setTextColor(C.TEXT);
                t.setBackgroundColor(C.CARD2);
                t.setPadding(dp(MainActivity.this, 14), dp(MainActivity.this, 12), dp(MainActivity.this, 14), dp(MainActivity.this, 12));
                return t;
            }
        };
        sp.setAdapter(adapter);
        sp.setSelection(sel);
        sp.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            @Override
            public void onItemSelected(AdapterView<?> a, View v, int p, long id) {
                onSel.onSelected(p);
            }

            @Override
            public void onNothingSelected(AdapterView<?> a) {}
        });
        return sp;
    }

    // ---------- status ----------
    private boolean a11yEnabled() {
        String s = Settings.Secure.getString(getContentResolver(), Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES);
        if (s == null) return false;
        String me = new ComponentName(this, RewriteAccessibilityService.class).flattenToString();
        for (String entry : s.split(":")) {
            if (entry.equalsIgnoreCase(me)) return true;
        }
        return false;
    }

    private void refresh() {
        boolean overlayOk = Settings.canDrawOverlays(this);
        boolean on = OverlayService.running && overlayOk;
        toggle.setChecked(prefs.getFloatingEnabled());
        if (on) {
            floatStatus.setText("On. Look for the sparkle button on your screen.");
            floatStatus.setTextColor(C.GOOD);
        } else if (!overlayOk) {
            floatStatus.setText("Needs permission: Display over other apps");
            floatStatus.setTextColor(C.BAD);
        } else {
            floatStatus.setText("Off");
            floatStatus.setTextColor(C.MUTED);
        }
        boolean a11y = a11yEnabled();
        a11yLine.setText(a11y ? "Text reading: on" : "Text reading: off. Tap to turn on (needed for the floating button)");
        a11yLine.setTextColor(a11y ? C.GOOD : C.MUTED);

        StringBuilder sb = new StringBuilder();
        sb.append("Rewrites today: ").append(prefs.today())
          .append("\nRewrites total: ").append(prefs.getTotal()).append("\n");
        boolean first = true;
        for (Mode m : Mode.values()) {
            if (prefs.modeCount(m) > 0) {
                if (!first) sb.append("  ");
                sb.append(m.label).append(' ').append(prefs.modeCount(m));
                first = false;
            }
        }
        stats.setText(sb.toString());
    }

    private void onToggle(boolean on) {
        prefs.setFloatingEnabled(on);
        if (!on) {
            stopService(new Intent(this, OverlayService.class));
            toast("Floating button off");
            refresh();
            return;
        }
        if (!Settings.canDrawOverlays(this)) {
            openOverlaySettings();
            return;
        }
        startOverlay();
    }

    private void startNow() {
        if (!Settings.canDrawOverlays(this)) {
            openOverlaySettings();
            return;
        }
        prefs.setFloatingEnabled(true);
        if (OverlayService.running) stopService(new Intent(this, OverlayService.class));
        startOverlay();
        scroll.postDelayed(() -> {
            reconcileFloatingState();
            refresh();
            if (!OverlayService.running) showTrouble();
        }, 1200);
    }

    private void showTrouble() {
        new AlertDialog.Builder(this).setTitle("Floating button help")
                .setMessage("1. Turn the floating button on above and check the status line.\n\n" +
                        "2. Phone settings > Apps > Rewrite AI > Permissions: 'Display over other apps' must be ON. On iQOO/vivo also allow 'Display pop-ups while running in the background' (shown as Background pop-ups).\n\n" +
                        "3. Battery: Apps > Rewrite AI > Battery (or Background power consumption) > set to Allow / Unrestricted, and allow Auto-start. Otherwise the phone stops the button.\n\n" +
                        "4. Pull down notifications: you should see 'Rewrite AI is ready'. If not, allow notifications for Rewrite AI.\n\n" +
                        "5. Open the app, turn the button off and on once more.")
                .setPositiveButton("Open app settings", (d, w) ->
                        startActivity(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:" + getPackageName()))))
                .setNegativeButton("Close", null).show();
    }

    private void startOverlay() {
        try {
            startForegroundService(new Intent(this, OverlayService.class));
        } catch (Exception e) {
            OverlayService.lastError = e.getClass().getSimpleName();
            toast("Could not start the floating button");
        }
    }

    private void openOverlaySettings() {
        new AlertDialog.Builder(this)
                .setTitle("Display over other apps")
                .setMessage("Rewrite AI needs this to show its floating button and small popup above other apps. It does not read anything with this permission.")
                .setPositiveButton("Continue", (d, w) -> {
                    prefs.setFloatingEnabled(true);
                    startActivity(new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:" + getPackageName())));
                }).setNegativeButton("Not now", null).show();
    }

    private void showA11yDisclosure() {
        if (a11yEnabled()) {
            startActivity(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS));
            return;
        }
        new AlertDialog.Builder(this)
                .setTitle("Allow text reading?")
                .setMessage("Rewrite AI uses Android's Accessibility service for one purpose: when you tap the floating button, it reads the text in the box you are typing in, and puts the improved text back if you tap Replace.\n\n" +
                        "It does not watch or record what you type. It never reads password fields. It does not send anything until you tap the button. It never presses send for you.\n\n" +
                        "Next, Android will open its Accessibility settings. Find Rewrite AI and switch it on.")
                .setPositiveButton("I agree, continue", (d, w) -> startActivity(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)))
                .setNegativeButton("No thanks", null).show();
    }

    private void showPrivacy() {
        TextView tv = new TextView(this);
        tv.setPadding(dp(this, 20), dp(this, 10), dp(this, 20), dp(this, 10));
        tv.setTextSize(14f);
        tv.setText("Rewrite AI privacy policy\n\n" +
                "What it reads: only the text in the box you are typing in, and only at the moment you tap the floating button (or paste text here).\n\n" +
                "What it sends: that text, your chosen style and language, to the Rewrite AI service over HTTPS, so an AI model can rewrite it. Nothing is sent in the background.\n\n" +
                "What it stores: settings and usage counts on your phone. It does not store your messages, on the phone or on the service.\n\n" +
                "What it never does: read password fields, send messages for you, or record what you type.\n\n" +
                "Permissions: Display over other apps (floating button and popup), Accessibility (read and replace the text box you tap on), Internet (reach the AI service), Notifications (keeps the floating button running). You can remove any of them in Android settings at any time.");
        ScrollView sv = new ScrollView(this);
        sv.addView(tv);
        new AlertDialog.Builder(this).setView(sv).setPositiveButton("Close", null).show();
    }

    // ---------- backend + rewrite ----------
    private void checkBackend() {
        aiStatus.setText("Checking...");
        aiStatus.setTextColor(C.MUTED);
        Rewriter.health(prefs, (ok, msg) -> {
            aiStatus.setText(msg);
            aiStatus.setTextColor(ok ? C.GOOD : C.BAD);
        });
    }

    private void pasteFromClipboard() {
        ClipboardManager cm = (ClipboardManager) getSystemService(CLIPBOARD_SERVICE);
        ClipData clip = cm.getPrimaryClip();
        String t = null;
        if (clip != null && clip.getItemCount() > 0) {
            CharSequence cs = clip.getItemAt(0).coerceToText(this);
            if (cs != null) t = cs.toString();
        }
        if (t == null || t.trim().isEmpty()) toast("Clipboard is empty");
        else pasteBox.setText(t);
    }

    private void pasteRewrite() {
        String t = pasteBox.getText().toString().trim();
        if (t.isEmpty()) {
            toast("Type or paste some text first");
            return;
        }
        pasteResult.setTextColor(C.MUTED);
        pasteResult.setText("Rewriting...");
        timeLine.setText("");
        pasteOut = null;
        final long t0 = android.os.SystemClock.elapsedRealtime();
        Rewriter.rewrite(prefs, t, pasteMode,
                out -> {
                    pasteOut = out;
                    pasteResult.setTextColor(C.TEXT);
                    pasteResult.setText(out);
                    timeLine.setText("Done in " + String.format(java.util.Locale.US, "%.1f",
                            (android.os.SystemClock.elapsedRealtime() - t0) / 1000.0) + "s  ·  " + pasteMode.label + " style");
                    prefs.countRewrite(pasteMode);
                    refresh();
                },
                err -> {
                    pasteResult.setTextColor(C.BAD);
                    pasteResult.setText(err);
                });
    }

    private void toast(String s) {
        Toast.makeText(this, s, Toast.LENGTH_SHORT).show();
    }
}
