package bloodbank;

/** A problem the user can fix (bad input, not enough stock...). Sent back to the browser as JSON. */
public class HttpError extends RuntimeException {

    private static final long serialVersionUID = 1L;

    public final int status;

    public HttpError(int status, String message) {
        super(message);
        this.status = status;
    }
}
