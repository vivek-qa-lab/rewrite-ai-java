package app.rewriteai;

/** An error whose message is safe to show to the user directly. */
public class RewriteException extends Exception {
    public RewriteException(String userMessage) {
        super(userMessage);
    }

    public String getUserMessage() {
        return getMessage();
    }
}
