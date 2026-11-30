package gr.petcare.domain;

/** Where a vaccination stands with respect to the external pet registry. */
public enum RegistrySyncStatus {
    /** Saved locally, not yet sent (or the pet has no microchip and is never sent). */
    PENDING,
    /** The registry confirmed it and gave us a registration id. */
    SYNCED,
    /**
     * The request may or may not have reached the registry (timeout / lost response).
     * Re-sending is safe because the same Idempotency-Key is used.
     */
    UNKNOWN,
    /** The registry was unreachable / answered 5xx after bounded retries. Nothing was recorded there. */
    FAILED,
    /** The registry rejected it as a business error (e.g. chip reported lost). Re-sending will not help. */
    REJECTED,
    /** Pet has no microchip, so the vaccination is kept only locally. */
    NOT_APPLICABLE
}
