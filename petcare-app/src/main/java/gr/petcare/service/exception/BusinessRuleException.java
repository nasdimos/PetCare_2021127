package gr.petcare.service.exception;

/** 422: the request is well-formed but violates a business rule (lead time, availability, intervals). */
public class BusinessRuleException extends RuntimeException {

    private final String code;

    public BusinessRuleException(String code, String message) {
        super(message);
        this.code = code;
    }

    public String getCode() {
        return code;
    }
}
