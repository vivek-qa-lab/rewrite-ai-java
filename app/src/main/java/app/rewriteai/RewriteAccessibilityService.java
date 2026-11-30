package app.rewriteai;

import android.accessibilityservice.AccessibilityService;
import android.content.Intent;
import android.os.Bundle;
import android.text.InputType;
import android.view.accessibility.AccessibilityEvent;
import android.view.accessibility.AccessibilityNodeInfo;

/**
 * Reads the focused text box only when capture() is called (after the user taps the floating icon).
 * Events are ignored; only a reference to the last focused editable box is kept, never its text.
 */
public class RewriteAccessibilityService extends AccessibilityService {

    private static volatile RewriteAccessibilityService instance;

    public static RewriteAccessibilityService getInstance() {
        return instance;
    }

    private AccessibilityNodeInfo lastEditable;
    private AccessibilityNodeInfo target;

    @Override
    public void onServiceConnected() {
        instance = this;
    }

    @Override
    public boolean onUnbind(Intent intent) {
        if (instance == this) instance = null;
        return super.onUnbind(intent);
    }

    @Override
    public void onInterrupt() {}

    @Override
    public void onAccessibilityEvent(AccessibilityEvent event) {
        if (event == null) return;
        AccessibilityNodeInfo n = event.getSource();
        if (n == null) return;
        if (n.isEditable() && !getPackageName().equals(n.getPackageName())) lastEditable = n;
    }

    private AccessibilityNodeInfo focusedInput() {
        AccessibilityNodeInfo root = getRootInActiveWindow();
        AccessibilityNodeInfo fresh = root != null ? root.findFocus(AccessibilityNodeInfo.FOCUS_INPUT) : null;
        if (fresh != null && fresh.isEditable()) return fresh;
        AccessibilityNodeInfo l = lastEditable;
        if (l != null && l.refresh() && l.isEditable()) return l;
        return null;
    }

    private boolean isSensitive(AccessibilityNodeInfo n) {
        if (n.isPassword()) return true;
        int v = n.getInputType() & InputType.TYPE_MASK_VARIATION;
        int cls = n.getInputType() & InputType.TYPE_MASK_CLASS;
        return (cls == InputType.TYPE_CLASS_TEXT && (v == InputType.TYPE_TEXT_VARIATION_PASSWORD ||
                v == InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD ||
                v == InputType.TYPE_TEXT_VARIATION_WEB_PASSWORD)) ||
                (cls == InputType.TYPE_CLASS_NUMBER && v == InputType.TYPE_NUMBER_VARIATION_PASSWORD);
    }

    public Capture capture() {
        AccessibilityNodeInfo n = focusedInput();
        if (n == null) return Capture.NoField.INSTANCE;
        if (isSensitive(n)) return Capture.Password.INSTANCE;
        target = n;
        CharSequence raw = n.getText();
        String t = n.isShowingHintText() ? "" : (raw != null ? raw.toString() : "");
        if (t.trim().isEmpty()) return Capture.Empty.INSTANCE;
        int s = n.getTextSelectionStart();
        int e = n.getTextSelectionEnd();
        boolean sel = s >= 0 && e >= 0 && s != e;
        if (!sel) { s = 0; e = t.length(); }
        else if (s > e) { int x = s; s = e; e = x; }
        if (e > t.length()) e = t.length();
        if (sel) return new Capture.Found(t.substring(s, e), s, e, true);
        return new Capture.Found(t, 0, t.length(), false);
    }

    /** Replaces the captured text (or selection) in the same box. Never presses send. */
    public boolean replace(Capture.Found c, String newText) {
        AccessibilityNodeInfo n = target;
        if (n == null) return false;
        n.refresh();
        if (!n.isEditable() || isSensitive(n)) return false;
        CharSequence cur = n.getText();
        String current = cur != null ? cur.toString() : "";
        String full = (c.hasSelection && c.end <= current.length())
                ? current.substring(0, c.start) + newText + current.substring(c.end)
                : newText;
        Bundle args = putTextArg(new Bundle(), full);
        boolean ok = n.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, args);
        if (ok) {
            int pos = c.hasSelection ? c.start + newText.length() : full.length();
            Bundle sel = new Bundle();
            sel.putInt(AccessibilityNodeInfo.ACTION_ARGUMENT_SELECTION_START_INT, pos);
            sel.putInt(AccessibilityNodeInfo.ACTION_ARGUMENT_SELECTION_END_INT, pos);
            n.performAction(AccessibilityNodeInfo.ACTION_SET_SELECTION, sel);
        }
        return ok;
    }

    private Bundle putTextArg(Bundle b, String s) {
        b.putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, s);
        return b;
    }
}
