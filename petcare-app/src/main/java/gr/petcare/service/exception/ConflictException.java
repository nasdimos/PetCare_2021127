package gr.petcare.service.exception;

/** 409: the request clashes with the current state (slot already taken, wrong appointment status, duplicate). */
public class ConflictException extends RuntimeException {

    private final String code;

    public ConflictException(String code, String message) {
        super(message);
        this.code = code;
    }

    public String getCode() {
        return code;
    }
}
