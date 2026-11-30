package gr.petcare.port;

/** The registry understood the request and refused it (4xx business error). Retrying will not help. */
public class RegistryRejectedException extends RuntimeException {

    private final int status;
    private final String code;

    public RegistryRejectedException(int status, String code, String message) {
        super(message);
        this.status = status;
        this.code = code;
    }

    public int getStatus() {
        return status;
    }

    public String getCode() {
        return code;
    }
}
