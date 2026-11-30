package app.rewriteai;

/** The 6 rewrite styles shown as chips in the popup and in the app's default-style picker. */
public enum Mode {
    CORRECT("correct", "Correct"),
    PROFESSIONAL("professional", "Professional"),
    SIMPLE("simple", "Simple"),
    NATURAL("natural", "Natural"),
    SHORTEN("shorten", "Shorten"),
    VOCAB("vocabulary", "Vocabulary");

    public final String id;
    public final String label;

    Mode(String id, String label) {
        this.id = id;
        this.label = label;
    }

    public static Mode from(String id) {
        if (id != null) {
            for (Mode m : values()) {
                if (m.id.equals(id)) return m;
            }
        }
        return CORRECT;
    }

    public static String[] labels() {
        Mode[] all = values();
        String[] out = new String[all.length];
        for (int i = 0; i < all.length; i++) out[i] = all[i].label;
        return out;
    }
}
