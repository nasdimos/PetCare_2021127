package gr.petcare.adapter.registry;

import gr.petcare.port.PetRegistryPort;
import gr.petcare.port.RegistryException;
import gr.petcare.port.RegistryRejectedException;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.Timer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.MediaType;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

import java.net.ConnectException;
import java.net.http.HttpClient;
import java.net.http.HttpConnectTimeoutException;
import java.net.http.HttpTimeoutException;
import java.time.LocalDate;
import java.util.Optional;
import java.util.function.Supplier;

/**
 * HTTP adapter for {@link PetRegistryPort}.
 * <ul>
 *   <li>Explicit connect timeout (TCP) and read/request timeout (whole response).</li>
 *   <li>Bounded retries with exponential backoff, only where repeating is safe:
 *     <ul>
 *       <li>GET lookup: retried on connect failure, timeout and 5xx (read-only).</li>
 *       <li>POST vaccination: retried on connect failure and 5xx, because the registry de-duplicates by
 *           Idempotency-Key. NOT retried automatically on read timeout: the outcome is unknown, so we surface it
 *           to the user (status UNKNOWN) and let them re-send with the same key.</li>
 *     </ul></li>
 *   <li>Every response is checked against the contract; anything else is {@code INVALID_RESPONSE}.</li>
 * </ul>
 */
@Component
public class HttpPetRegistryAdapter implements PetRegistryPort {

    private static final Logger log = LoggerFactory.getLogger(HttpPetRegistryAdapter.class);

    private final RestClient client;
    private final RegistryClientProperties props;
    private final MeterRegistry meters;

    public HttpPetRegistryAdapter(RestClient.Builder builder, RegistryClientProperties props, MeterRegistry meters) {
        this.props = props;
        this.meters = meters;
        HttpClient httpClient = HttpClient.newBuilder()
                .connectTimeout(props.connectTimeout())
                .version(HttpClient.Version.HTTP_1_1)
                .build();
        JdkClientHttpRequestFactory factory = new JdkClientHttpRequestFactory(httpClient);
        factory.setReadTimeout(props.readTimeout());
        this.client = builder.baseUrl(props.baseUrl()).requestFactory(factory).build();
    }

    // ---- contract DTOs (what the registry sends) ----
    record ChipResponse(String chipNumber, String species, String breed, String status) {
    }

    record VaccinationBody(String chipNumber, String vaccine, LocalDate administeredOn, String veterinarian) {
    }

    record RegistrationResponse(String registrationId, String chipNumber) {
    }

    record ErrorResponse(Integer status, String code, String message) {
    }

    /** Thrown inside an attempt when the registry answered 5xx. */
    private static final class ServerError extends RuntimeException {
        ServerError(int status) {
            super("registry answered HTTP " + status);
        }
    }

    @Override
    public Optional<MicrochipInfo> lookupMicrochip(String chipNumber) {
        return execute("lookupMicrochip", true, () -> client.get()
                .uri("/api/v1/microchips/{chip}", chipNumber)
                .accept(MediaType.APPLICATION_JSON)
                .headers(h -> requestId().ifPresent(id -> h.set("X-Request-Id", id)))
                .exchange((req, res) -> {
                    HttpStatusCode status = res.getStatusCode();
                    if (status.value() == 404) {
                        return Optional.<MicrochipInfo>empty();
                    }
                    if (status.is5xxServerError()) {
                        throw new ServerError(status.value());
                    }
                    if (status.value() != 200) {
                        throw invalid("unexpected status " + status.value() + " for microchip lookup", null);
                    }
                    ChipResponse body = readBody(() -> res.bodyTo(ChipResponse.class));
                    if (body == null || body.chipNumber() == null || body.species() == null || body.status() == null) {
                        throw invalid("microchip response is missing required fields", null);
                    }
                    return Optional.of(new MicrochipInfo(body.chipNumber(), body.species(), body.breed(), body.status()));
                }));
    }

    @Override
    public VaccinationReceipt registerVaccination(VaccinationCommand cmd) {
        VaccinationBody body = new VaccinationBody(cmd.chipNumber(), cmd.vaccine(), cmd.administeredOn(), cmd.veterinarian());
        return execute("registerVaccination", false, () -> client.post()
                .uri("/api/v1/vaccinations")
                .contentType(MediaType.APPLICATION_JSON)
                .accept(MediaType.APPLICATION_JSON)
                .header("Authorization", "Bearer " + props.apiToken())
                .header("Idempotency-Key", cmd.idempotencyKey())
                .headers(h -> requestId().ifPresent(id -> h.set("X-Request-Id", id)))
                .body(body)
                .exchange((req, res) -> {
                    int status = res.getStatusCode().value();
                    if (status == 200 || status == 201) {
                        RegistrationResponse r = readBody(() -> res.bodyTo(RegistrationResponse.class));
                        if (r == null || r.registrationId() == null) {
                            throw invalid("registration response has no registrationId", null);
                        }
                        return new VaccinationReceipt(r.registrationId(), status == 200);
                    }
                    if (res.getStatusCode().is5xxServerError()) {
                        throw new ServerError(status);
                    }
                    if (status == 401 || status == 403) {
                        throw new RegistryException(RegistryException.Kind.UNAVAILABLE,
                                "registry refused our credentials (HTTP " + status + "); check REGISTRY_API_TOKEN", null);
                    }
                    ErrorResponse err = readErrorQuietly(res);
                    throw new RegistryRejectedException(status,
                            err != null && err.code() != null ? err.code() : "HTTP_" + status,
                            err != null && err.message() != null ? err.message() : "registry rejected the request");
                }));
    }

    private <T> T execute(String operation, boolean retryOnTimeout, Supplier<T> call) {
        int max = Math.max(1, props.maxAttempts());
        long backoff = props.initialBackoff().toMillis();
        Timer.Sample sample = Timer.start(meters);
        String outcome = "success";
        try {
            for (int attempt = 1; ; attempt++) {
                try {
                    T result = call.get();
                    if (attempt > 1) {
                        log.info("registry {} succeeded on attempt {}/{}", operation, attempt, max);
                    }
                    return result;
                } catch (RegistryRejectedException e) {
                    outcome = "rejected";
                    throw e;
                } catch (RegistryException e) {
                    outcome = e.getKind().name().toLowerCase();
                    throw e;
                } catch (ServerError | ResourceAccessException e) {
                    RegistryException mapped = classify(e);
                    boolean timeout = mapped.getKind() == RegistryException.Kind.TIMEOUT;
                    boolean retryable = !timeout || retryOnTimeout;
                    log.warn("registry {} attempt {}/{} failed: {} ({})", operation, attempt, max, mapped.getMessage(),
                            retryable && attempt < max ? "will retry in " + backoff + " ms" : "no retry");
                    if (!retryable || attempt >= max) {
                        outcome = mapped.getKind().name().toLowerCase();
                        throw mapped;
                    }
                    sleep(backoff);
                    backoff *= 2;
                } catch (RestClientException e) {
                    outcome = "invalid_response";
                    throw invalid("could not process registry response: " + e.getMessage(), e);
                }
            }
        } finally {
            sample.stop(meters.timer("petcare.registry.calls", "operation", operation, "outcome", outcome));
        }
    }

    private RegistryException classify(RuntimeException e) {
        if (e instanceof ServerError) {
            return new RegistryException(RegistryException.Kind.UNAVAILABLE, e.getMessage(), e);
        }
        Throwable root = e;
        while (root.getCause() != null) {
            if (root instanceof HttpConnectTimeoutException || root instanceof ConnectException) {
                break;
            }
            root = root.getCause();
        }
        if (root instanceof HttpConnectTimeoutException || root instanceof ConnectException) {
            return new RegistryException(RegistryException.Kind.UNAVAILABLE, "cannot connect to registry", e);
        }
        if (root instanceof HttpTimeoutException) {
            return new RegistryException(RegistryException.Kind.TIMEOUT,
                    "registry did not answer within " + props.readTimeout().toMillis() + " ms", e);
        }
        return new RegistryException(RegistryException.Kind.UNAVAILABLE, "I/O error talking to registry: " + root.getMessage(), e);
    }

    private static <T> T readBody(Supplier<T> reader) {
        try {
            return reader.get();
        } catch (RuntimeException e) {
            throw invalid("registry body does not match the contract", e);
        }
    }

    private static ErrorResponse readErrorQuietly(RestClient.RequestHeadersSpec.ConvertibleClientHttpResponse res) {
        try {
            return res.bodyTo(ErrorResponse.class);
        } catch (RuntimeException e) {
            return null;
        }
    }

    private static RegistryException invalid(String message, Throwable cause) {
        return new RegistryException(RegistryException.Kind.INVALID_RESPONSE, message, cause);
    }

    private static Optional<String> requestId() {
        return Optional.ofNullable(MDC.get("requestId"));
    }

    private static void sleep(long ms) {
        try {
            Thread.sleep(ms);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new RegistryException(RegistryException.Kind.UNAVAILABLE, "interrupted while waiting to retry", e);
        }
    }
}
