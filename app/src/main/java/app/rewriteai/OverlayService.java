package app.rewriteai;

import static app.rewriteai.Ui.C;
import static app.rewriteai.Ui.dp;
import static app.rewriteai.Ui.label;
import static app.rewriteai.Ui.pill;
import static app.rewriteai.Ui.round;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Intent;
import android.content.pm.ServiceInfo;
import android.graphics.PixelFormat;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.os.IBinder;
import android.os.SystemClock;
import android.provider.Settings;
import android.util.DisplayMetrics;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.util.EnumMap;
import java.util.Locale;
import java.util.Map;

/** Foreground service that draws the floating bubble and the rewrite popup over other apps. */
public class OverlayService extends Service {

    private WindowManager wm;
    private Prefs prefs;
    private View bubble;
    private WindowManager.LayoutParams bubbleLp;
    private View popup;
    private int gen = 0;
    private Capture.Found capture;
    private Mode mode = Mode.CORRECT;
    private String resultText;
    private TextView resultView;
    private ProgressBar progress;
    private TextView timeView;
    private final Map<Mode, TextView> chips = new EnumMap<>(Mode.class);
    private TextView replaceBtn;
    private TextView copyBtn;

    public static volatile boolean running = false;
    public static volatile String lastError = null;

    @Override
    public IBinder onBind(Intent i) {
        return null;
    }

    @Override
    public void onCreate() {
        super.onCreate();
        wm = (WindowManager) getSystemService(WINDOW_SERVICE);
        prefs = new Prefs(this);
        startFg();
        if (Settings.canDrawOverlays(this)) {
            try {
                addBubble();
                running = true;
                lastError = null;
                Rewriter.warm(prefs);
            } catch (Exception e) {
                lastError = e.getClass().getSimpleName() + ": " + (e.getMessage() != null ? e.getMessage() : "");
                stopSelf();
            }
        } else {
            lastError = "Display over other apps is not allowed";
            stopSelf();
        }
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        return START_STICKY;
    }

    @Override
    public void onDestroy() {
        running = false;
        gen++;
        closePopup();
        if (bubble != null) {
            try { wm.removeView(bubble); } catch (Exception ignored) {}
        }
        bubble = null;
        super.onDestroy();
    }

    private void startFg() {
        String ch = "rewrite_ai";
        NotificationManager nm = getSystemService(NotificationManager.class);
        nm.createNotificationChannel(new NotificationChannel(ch, "Floating button", NotificationManager.IMPORTANCE_MIN));
        PendingIntent pi = PendingIntent.getActivity(this, 0, new Intent(this, MainActivity.class), PendingIntent.FLAG_IMMUTABLE);
        Notification n = new Notification.Builder(this, ch)
                .setContentTitle("Rewrite AI is ready")
                .setContentText("Tap the floating button in any app. Open this to turn it off.")
                .setSmallIcon(R.drawable.ic_sparkle).setContentIntent(pi).setOngoing(true).build();
        if (Build.VERSION.SDK_INT >= 34) startForeground(1, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE);
        else startForeground(1, n);
    }

    private int overlayType() {
        return WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY;
    }

    // ---------- floating bubble ----------
    private void addBubble() {
        final int size = dp(this, 54);
        final FrameLayout v = new FrameLayout(this);
        GradientDrawable bg = new GradientDrawable(GradientDrawable.Orientation.TL_BR, new int[]{C.ACCENT, C.ACCENT2});
        bg.setShape(GradientDrawable.OVAL);
        v.setBackground(bg);
        v.setElevation(dp(this, 6));
        ImageView icon = new ImageView(this);
        icon.setImageResource(R.drawable.ic_sparkle);
        int p = dp(this, 14);
        icon.setPadding(p, p, p, p);
        v.addView(icon, new FrameLayout.LayoutParams(size, size));
        v.setContentDescription("Rewrite AI");
        final WindowManager.LayoutParams lp = new WindowManager.LayoutParams(size, size, overlayType(),
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE | WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
                PixelFormat.TRANSLUCENT);
        lp.gravity = Gravity.TOP | Gravity.START;
        final DisplayMetrics dm = getResources().getDisplayMetrics();
        lp.x = prefs.getBubbleX() >= 0 ? prefs.getBubbleX() : dm.widthPixels - size - dp(this, 8);
        lp.y = prefs.getBubbleY() >= 0 ? prefs.getBubbleY() : dm.heightPixels / 3;
        v.setOnTouchListener(new View.OnTouchListener() {
            float downX, downY;
            int startX, startY;
            boolean moved;

            @Override
            public boolean onTouch(View view, MotionEvent e) {
                switch (e.getAction()) {
                    case MotionEvent.ACTION_DOWN:
                        downX = e.getRawX();
                        downY = e.getRawY();
                        startX = lp.x;
                        startY = lp.y;
                        moved = false;
                        return true;
                    case MotionEvent.ACTION_MOVE:
                        float dx = e.getRawX() - downX;
                        float dy = e.getRawY() - downY;
                        if (moved || Math.abs(dx) > dp(OverlayService.this, 8) || Math.abs(dy) > dp(OverlayService.this, 8)) {
                            moved = true;
                            lp.x = clamp((int) (startX + dx), 0, dm.widthPixels - size);
                            lp.y = clamp((int) (startY + dy), 0, dm.heightPixels - size);
                            wm.updateViewLayout(v, lp);
                        }
                        return true;
                    case MotionEvent.ACTION_UP:
                        if (moved) {
                            prefs.setBubbleX(lp.x);
                            prefs.setBubbleY(lp.y);
                        } else {
                            onBubbleTap();
                        }
                        return true;
                    default:
                        return false;
                }
            }
        });
        bubble = v;
        bubbleLp = lp;
        wm.addView(v, lp);
    }

    private static int clamp(int v, int lo, int hi) {
        return Math.max(lo, Math.min(hi, v));
    }

    private void onBubbleTap() {
        if (popup != null) {
            closePopup();
            return;
        }
        mode = prefs.getMode();
        Rewriter.warm(prefs);
        RewriteAccessibilityService svc = RewriteAccessibilityService.getInstance();
        if (svc == null) {
            showMessagePopup("Accessibility is off, so I can't read the text box. Turn it on in Rewrite AI, or use Paste mode.", true);
            return;
        }
        Capture c = svc.capture();
        if (c instanceof Capture.Found) {
            capture = (Capture.Found) c;
            showPopup((Capture.Found) c);
            runRewrite();
        } else if (c instanceof Capture.Password) {
            toast("Rewrite AI never reads password fields.");
        } else if (c instanceof Capture.Empty) {
            showMessagePopup("The text box is empty. Type something first, then tap the button.", false);
        } else {
            showMessagePopup("I can't see a text box here. Tap inside a text box first. Some apps hide their text boxes, then use Paste mode.", true);
        }
    }

    // ---------- popup ----------
    private WindowManager.LayoutParams popupParams() {
        DisplayMetrics dm = getResources().getDisplayMetrics();
        int w = Math.min((int) (dm.widthPixels * 0.94), dp(this, 420));
        WindowManager.LayoutParams lp = new WindowManager.LayoutParams(w, WindowManager.LayoutParams.WRAP_CONTENT,
                overlayType(), WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE, PixelFormat.TRANSLUCENT);
        lp.gravity = Gravity.TOP | Gravity.CENTER_HORIZONTAL;
        lp.y = dp(this, 56);
        return lp;
    }

    private LinearLayout card() {
        LinearLayout l = new LinearLayout(this);
        l.setOrientation(LinearLayout.VERTICAL);
        l.setBackground(round(this, C.CARD, 20, C.CARD2));
        l.setPadding(dp(this, 14), dp(this, 12), dp(this, 14), dp(this, 12));
        l.setElevation(dp(this, 10));
        return l;
    }

    private void header(LinearLayout root) {
        LinearLayout row = new LinearLayout(this);
        row.setGravity(Gravity.CENTER_VERTICAL);
        ImageView dot = new ImageView(this);
        dot.setImageResource(R.drawable.ic_sparkle);
        GradientDrawable dotBg = new GradientDrawable(GradientDrawable.Orientation.TL_BR, new int[]{C.ACCENT, C.ACCENT2});
        dotBg.setShape(GradientDrawable.OVAL);
        dot.setBackground(dotBg);
        int dp5 = dp(this, 5);
        dot.setPadding(dp5, dp5, dp5, dp5);
        row.addView(dot, new LinearLayout.LayoutParams(dp(this, 26), dp(this, 26)));
        TextView title = label(this, "Rewrite AI", 15f, C.TEXT, true);
        title.setPadding(dp(this, 8), 0, 0, 0);
        row.addView(title, new LinearLayout.LayoutParams(0, -2, 1f));
        TextView close = label(this, "Close", 13f, C.MUTED);
        close.setPadding(dp(this, 10), dp(this, 6), dp(this, 4), dp(this, 6));
        close.setContentDescription("Close");
        close.setOnClickListener(v -> closePopup());
        row.addView(close);
        root.addView(row);
    }

    private void showMessagePopup(String msg, boolean offerFallback) {
        closePopup();
        LinearLayout root = card();
        header(root);
        TextView body = label(this, msg, 14f, C.TEXT);
        body.setPadding(0, dp(this, 10), 0, dp(this, 10));
        root.addView(body);
        LinearLayout row = new LinearLayout(this);
        if (offerFallback) {
            row.addView(pill(this, "Paste mode", true, () -> { closePopup(); openApp(true); }));
            LinearLayout.LayoutParams m = new LinearLayout.LayoutParams(-2, -2);
            m.leftMargin = dp(this, 8);
            row.addView(pill(this, "Open app", false, () -> { closePopup(); openApp(false); }), m);
        } else {
            row.addView(pill(this, "OK", true, this::closePopup));
        }
        root.addView(row);
        attach(root);
    }

    private void showPopup(final Capture.Found c) {
        closePopup();
        capture = c; // closePopup clears it, so set it after
        LinearLayout root = card();
        header(root);
        // style chips
        LinearLayout chipRow = new LinearLayout(this);
        chipRow.setPadding(0, dp(this, 8), 0, dp(this, 8));
        chips.clear();
        for (final Mode m : Mode.values()) {
            TextView t = label(this, m.label, 12f, C.TEXT);
            t.setPadding(dp(this, 10), dp(this, 6), dp(this, 10), dp(this, 6));
            t.setOnClickListener(v -> { mode = m; refreshChips(); runRewrite(); });
            chips.put(m, t);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-2, -2);
            lp.rightMargin = dp(this, 6);
            chipRow.addView(t, lp);
        }
        refreshChips();
        HorizontalScrollView hs = new HorizontalScrollView(this);
        hs.setHorizontalScrollBarEnabled(false);
        hs.addView(chipRow);
        root.addView(hs);
        root.addView(label(this, c.hasSelection ? "Original (selected text)" : "Original", 11f, C.MUTED));
        TextView orig = label(this, c.text, 13f, C.MUTED);
        orig.setPadding(0, dp(this, 2), 0, dp(this, 8));
        ScrollView os = new ScrollView(this);
        os.addView(orig);
        root.addView(os, new LinearLayout.LayoutParams(-1, -2));
        limitHeight(os, dp(this, 70));
        root.addView(label(this, "Improved", 11f, C.ACCENT2));
        TextView res = label(this, "", 15f, C.TEXT);
        res.setPadding(0, dp(this, 2), 0, dp(this, 6));
        res.setTextIsSelectable(false);
        resultView = res;
        ScrollView rs = new ScrollView(this);
        rs.addView(res);
        root.addView(rs);
        limitHeight(rs, dp(this, 130));
        TextView tv = label(this, "", 11f, C.MUTED);
        timeView = tv;
        root.addView(tv);
        ProgressBar pb = new ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal);
        pb.setIndeterminate(true);
        pb.setVisibility(View.GONE);
        progress = pb;
        root.addView(pb, new LinearLayout.LayoutParams(-1, dp(this, 4)));
        LinearLayout row1 = new LinearLayout(this);
        row1.setPadding(0, dp(this, 8), 0, 0);
        row1.addView(pill(this, "Rewrite again", false, this::runRewrite));
        root.addView(row1);
        LinearLayout row2 = new LinearLayout(this);
        row2.setPadding(0, dp(this, 8), 0, 0);
        row2.addView(pill(this, "Cancel", false, this::closePopup));
        Button copy = pill(this, "Copy", false, () -> copyResult(true));
        Button rep = pill(this, "Replace", true, this::doReplace);
        copyBtn = copy;
        replaceBtn = rep;
        LinearLayout.LayoutParams m1 = new LinearLayout.LayoutParams(-2, -2);
        m1.leftMargin = dp(this, 8);
        row2.addView(copy, m1);
        LinearLayout.LayoutParams m2 = new LinearLayout.LayoutParams(-2, -2);
        m2.leftMargin = dp(this, 8);
        row2.addView(rep, m2);
        root.addView(row2);
        setActionsEnabled(false);
        attach(root);
    }

    private void limitHeight(final ScrollView sv, final int max) {
        sv.getViewTreeObserver().addOnGlobalLayoutListener(() -> {
            if (sv.getLayoutParams() != null && sv.getHeight() > max) {
                sv.getLayoutParams().height = max;
                sv.requestLayout();
            }
        });
    }

    private void attach(View v) {
        popup = v;
        wm.addView(v, popupParams());
    }

    private void refreshChips() {
        for (Map.Entry<Mode, TextView> e : chips.entrySet()) {
            if (e.getKey() == mode) {
                GradientDrawable g = new GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT,
                        new int[]{C.ACCENT, C.ACCENT2});
                g.setCornerRadius(dp(this, 14));
                e.getValue().setBackground(g);
            } else {
                e.getValue().setBackground(round(this, C.CARD2, 14));
            }
        }
    }

    private void setActionsEnabled(boolean on) {
        if (replaceBtn != null) replaceBtn.setEnabled(on);
        if (copyBtn != null) copyBtn.setEnabled(on);
        if (replaceBtn != null) replaceBtn.setAlpha(on ? 1f : 0.4f);
        if (copyBtn != null) copyBtn.setAlpha(on ? 1f : 0.4f);
    }

    private void runRewrite() {
        final Capture.Found c = capture;
        if (c == null) {
            if (resultView != null) {
                resultView.setTextColor(C.BAD);
                resultView.setText("Lost the text box. Close and tap the button again.");
            }
            return;
        }
        final int my = ++gen;
        final long t0 = SystemClock.elapsedRealtime();
        resultText = null;
        setActionsEnabled(false);
        if (timeView != null) timeView.setText("");
        if (resultView != null) {
            resultView.setTextColor(C.MUTED);
            resultView.setText("Rewriting...");
        }
        if (progress != null) progress.setVisibility(View.VISIBLE);
        Rewriter.rewrite(prefs, c.text, mode,
                out -> {
                    if (my != gen || popup == null) return;
                    if (progress != null) progress.setVisibility(View.GONE);
                    resultText = out;
                    if (resultView != null) {
                        resultView.setTextColor(C.TEXT);
                        resultView.setText(out);
                    }
                    if (timeView != null) timeView.setText("Done in " + String.format(Locale.US, "%.1f",
                            (SystemClock.elapsedRealtime() - t0) / 1000.0) + "s");
                    setActionsEnabled(true);
                    prefs.countRewrite(mode);
                },
                err -> {
                    if (my != gen || popup == null) return;
                    if (progress != null) progress.setVisibility(View.GONE);
                    if (resultView != null) {
                        resultView.setTextColor(C.BAD);
                        resultView.setText(err);
                    }
                });
    }

    private boolean copyResult(boolean announce) {
        String t = resultText;
        if (t == null) return false;
        ((ClipboardManager) getSystemService(CLIPBOARD_SERVICE)).setPrimaryClip(ClipData.newPlainText("Rewrite AI", t));
        if (announce) toast("Copied");
        return true;
    }

    private void doReplace() {
        String t = resultText;
        if (t == null) return;
        Capture.Found c = capture;
        if (c == null) return;
        RewriteAccessibilityService svc = RewriteAccessibilityService.getInstance();
        boolean ok = svc != null && svc.replace(c, t);
        if (ok) {
            toast("Replaced. Review it, then send yourself.");
            closePopup();
        } else {
            copyResult(false);
            toast("This app doesn't allow replacing. Copied instead, long-press the box and paste.");
        }
    }

    private void closePopup() {
        gen++;
        if (popup != null) {
            try { wm.removeView(popup); } catch (Exception ignored) {}
        }
        popup = null;
        capture = null;
        resultText = null;
        resultView = null;
        progress = null;
        timeView = null;
    }

    private void openApp(boolean paste) {
        Intent i = new Intent(this, MainActivity.class)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_SINGLE_TOP);
        if (paste) i.putExtra("paste", true);
        startActivity(i);
    }

    private void toast(String s) {
        Toast.makeText(this, s, Toast.LENGTH_LONG).show();
    }
}
