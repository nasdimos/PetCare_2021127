package gr.petcare.registry;

import org.springframework.stereotype.Component;

import java.util.concurrent.atomic.AtomicReference;

/**
 * Controllable failure modes so the client's timeout/retry behaviour can be demonstrated live.
 */
@Component
public class FaultInjection {

    public enum Mode {
        /** Normal behaviour. */
        NONE,
        /** Sleep {@code delayMs} before handling the request (nothing has happened yet). */
        DELAY_BEFORE,
        /** Handle the request, then sleep {@code delayMs} before answering (the write HAS happened). */
        DELAY_AFTER,
        /** Answer 503 without handling the request. */
        ERROR_503,
        /** Answer 200 with a body that does not match the contract. */
        GARBAGE
    }

    /**
     * @param remaining how many requests the fault applies to; -1 means until reset.
     */
    public record Fault(Mode mode, long delayMs, int remaining) {
        public static final Fault NONE = new Fault(Mode.NONE, 0, -1);
    }

    private final AtomicReference<Fault> current = new AtomicReference<>(Fault.NONE);

    public Fault get() {
        return current.get();
    }

    public void set(Fault fault) {
        current.set(fault);
    }

    /** Returns the fault to apply to the next request and consumes one use of it. */
    public Fault consume() {
        while (true) {
            Fault f = current.get();
            if (f.mode() == Mode.NONE || f.remaining() < 0) {
                return f;
            }
            Fault next = f.remaining() <= 1 ? Fault.NONE : new Fault(f.mode(), f.delayMs(), f.remaining() - 1);
            if (current.compareAndSet(f, next)) {
                return f;
            }
        }
    }
}
