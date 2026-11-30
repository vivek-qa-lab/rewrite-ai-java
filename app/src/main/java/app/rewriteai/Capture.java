package app.rewriteai;

/** Result of reading the focused text box. Exactly one subtype is returned by capture(). */
public abstract class Capture {

    /** Text was found: the text itself, its range in the field, and whether the user had a selection. */
    public static final class Found extends Capture {
        public final String text;
        public final int start;
        public final int end;
        public final boolean hasSelection;

        public Found(String text, int start, int end, boolean hasSelection) {
            this.text = text;
            this.start = start;
            this.end = end;
            this.hasSelection = hasSelection;
        }
    }

    /** No editable text box is focused. */
    public static final class NoField extends Capture {
        public static final NoField INSTANCE = new NoField();
        private NoField() {}
    }

    /** The focused box is a password field. Never read. */
    public static final class Password extends Capture {
        public static final Password INSTANCE = new Password();
        private Password() {}
    }

    /** The focused box is empty. */
    public static final class Empty extends Capture {
        public static final Empty INSTANCE = new Empty();
        private Empty() {}
    }

    private Capture() {}
}
