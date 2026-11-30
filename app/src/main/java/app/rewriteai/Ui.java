package app.rewriteai;

import android.content.Context;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.TextView;

/** Colors and small view builders shared by the activity and the overlay. Views are built in code, no XML layouts. */
public final class Ui {

    public static final class C {
        public static final int BG = 0xFF0A0C17;
        public static final int CARD = 0xFF141834;
        public static final int CARD2 = 0xFF1E2344;
        public static final int ACCENT = 0xFF7A6CFF;
        public static final int ACCENT2 = 0xFFB18CFF;
        public static final int TEXT = 0xFFF5F6FA;
        public static final int MUTED = 0xFF979CBE;
        public static final int GOOD = 0xFF3FD598;
        public static final int BAD = 0xFFFF7070;
    }

    private Ui() {}

    public static int dp(Context ctx, int v) {
        return (int) (v * ctx.getResources().getDisplayMetrics().density);
    }

    public static GradientDrawable round(Context ctx, int color, int r, int stroke) {
        GradientDrawable d = new GradientDrawable();
        d.setColor(color);
        d.setCornerRadius(dp(ctx, r));
        if (stroke != 0) d.setStroke(dp(ctx, 1), stroke);
        return d;
    }

    public static GradientDrawable round(Context ctx, int color, int r) {
        return round(ctx, color, r, 0);
    }

    public static TextView label(Context ctx, String text, float size, int color, boolean bold) {
        TextView t = new TextView(ctx);
        t.setText(text);
        t.setTextSize(size);
        t.setTextColor(color);
        if (bold) t.setTypeface(t.getTypeface(), Typeface.BOLD);
        return t;
    }

    public static TextView label(Context ctx, String text, float size, int color) {
        return label(ctx, text, size, color, false);
    }

    public static TextView label(Context ctx, String text, float size) {
        return label(ctx, text, size, C.TEXT, false);
    }

    public static Button pill(Context ctx, String text, boolean filled, final Runnable onClick) {
        Button b = new Button(ctx);
        b.setText(text);
        b.setAllCaps(false);
        b.setTextSize(13f);
        b.setTextColor(filled ? Color.WHITE : C.TEXT);
        if (filled) {
            GradientDrawable g = new GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT,
                    new int[]{C.ACCENT, C.ACCENT2});
            g.setCornerRadius(dp(ctx, 20));
            b.setBackground(g);
        } else {
            b.setBackground(round(ctx, C.CARD2, 20));
        }
        b.setMinHeight(0);
        b.setMinimumHeight(dp(ctx, 40));
        b.setMinWidth(0);
        b.setMinimumWidth(0);
        b.setPadding(dp(ctx, 14), 0, dp(ctx, 14), 0);
        b.setStateListAnimator(null);
        b.setOnClickListener(v -> onClick.run());
        return b;
    }

    public static void centered(View v) {
        if (v instanceof TextView) ((TextView) v).setGravity(Gravity.CENTER);
    }
}
