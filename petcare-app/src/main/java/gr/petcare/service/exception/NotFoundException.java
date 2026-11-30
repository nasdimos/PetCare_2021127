package gr.petcare.service.exception;

/** 404. Also used when a resource exists but belongs to someone else, so its existence is not leaked. */
public class NotFoundException extends RuntimeException {
    public NotFoundException(String message) {
        super(message);
    }
}
