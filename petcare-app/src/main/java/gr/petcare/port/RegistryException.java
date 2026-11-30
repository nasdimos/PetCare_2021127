package gr.petcare.port;

/** Technical failure talking to the registry (as opposed to a business rejection). */
public class RegistryException extends RuntimeException {

    public enum Kind {
        /** No answer in time. For a mutation, the registry MAY have applied it. */
        TIMEOUT,
        /** Connection refused / 5xx after bounded retries. */
        UNAVAILABLE,
        /** Answered, but not according to the published contract. */
        INVALID_RESPONSE
    }

    private final Kind kind;

    public RegistryException(Kind kind, String message, Throwable cause) {
        super(message, cause);
        this.kind = kind;
    }

    public Kind getKind() {
        return kind;
    }
}
