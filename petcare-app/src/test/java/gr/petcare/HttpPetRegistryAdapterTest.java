package gr.petcare;

import com.sun.net.httpserver.HttpServer;
import gr.petcare.adapter.registry.HttpPetRegistryAdapter;
import gr.petcare.adapter.registry.RegistryClientProperties;
import gr.petcare.port.PetRegistryPort;
import gr.petcare.port.RegistryException;
import gr.petcare.port.RegistryRejectedException;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.web.client.RestClient;

import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.LocalDate;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Controlled failures against a real local HTTP server (separate socket, real timeouts):
 * slow responses, 5xx, connection refused, contract violations, and the retry policy for GET vs POST.
 */
class HttpPetRegistryAdapterTest {

    private HttpServer server;
    private final AtomicInteger hits = new AtomicInteger();
    private volatile Behaviour behaviour = Behaviour.OK;
    private volatile String lastAuth;
    private volatile String lastKey;

    enum Behaviour { OK, SLOW, ERROR_503, GARBAGE, FLAKY_ONCE, REJECT_422 }

    @BeforeEach
    void start() throws IOException {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/", exchange -> {
            int n = hits.incrementAndGet();
            lastAuth = exchange.getRequestHeaders().getFirst("Authorization");
            lastKey = exchange.getRequestHeaders().getFirst("Idempotency-Key");
            exchange.getRequestBody().readAllBytes();
            boolean post = exchange.getRequestMethod().equals("POST");
            String okBody = post
                    ? "{\"registrationId\":\"REG-000001\",\"chipNumber\":\"900000000000001\"}"
                    : "{\"chipNumber\":\"900000000000001\",\"species\":\"DOG\",\"breed\":\"Lab\",\"status\":\"ACTIVE\"}";
            switch (behaviour) {
                case OK -> send(exchange, post ? 201 : 200, okBody);
                case SLOW -> { sleep(1500); send(exchange, post ? 201 : 200, okBody); }
                case ERROR_503 -> send(exchange, 503, "{\"code\":\"DOWN\"}");
                case GARBAGE -> send(exchange, 200, "{\"unexpected\":");
                case FLAKY_ONCE -> { if (n == 1) send(exchange, 503, "{}"); else send(exchange, post ? 201 : 200, okBody); }
                case REJECT_422 -> send(exchange, 422, "{\"status\":422,\"code\":\"CHIP_NOT_ACTIVE\",\"message\":\"lost\"}");
            }
        });
        server.setExecutor(java.util.concurrent.Executors.newCachedThreadPool());
        server.start();
    }

    @AfterEach
    void stop() {
        server.stop(0);
    }

    private HttpPetRegistryAdapter adapter(String baseUrl) {
        var props = new RegistryClientProperties(baseUrl, "secret-token",
                Duration.ofMillis(300), Duration.ofMillis(500), 3, Duration.ofMillis(50));
        return new HttpPetRegistryAdapter(RestClient.builder(), props, new SimpleMeterRegistry());
    }

    private HttpPetRegistryAdapter adapter() {
        return adapter("http://127.0.0.1:" + server.getAddress().getPort());
    }

    private static final PetRegistryPort.VaccinationCommand CMD = new PetRegistryPort.VaccinationCommand(
            "key-123", "900000000000001", "Rabies", LocalDate.of(2026, 12, 7), "Dr. A");

    @Test
    void getReturnsDataUsedByTheFlow() {
        var info = adapter().lookupMicrochip("900000000000001");
        assertThat(info).isPresent();
        assertThat(info.get().species()).isEqualTo("DOG");
    }

    @Test
    void postSendsTokenAndIdempotencyKey() {
        var receipt = adapter().registerVaccination(CMD);
        assertThat(receipt.registrationId()).isEqualTo("REG-000001");
        assertThat(lastAuth).isEqualTo("Bearer secret-token");
        assertThat(lastKey).isEqualTo("key-123");
    }

    @Test
    void slowGetTimesOutAndIsRetriedBoundedTimes() {
        behaviour = Behaviour.SLOW;
        long t0 = System.nanoTime();
        assertThatThrownBy(() -> adapter().lookupMicrochip("900000000000001"))
                .isInstanceOf(RegistryException.class)
                .hasFieldOrPropertyWithValue("kind", RegistryException.Kind.TIMEOUT);
        long ms = (System.nanoTime() - t0) / 1_000_000;
        assertThat(hits.get()).isEqualTo(3);           // bounded: exactly maxAttempts
        assertThat(ms).isLessThan(1500 * 3);           // we did not wait for the slow server each time
    }

    @Test
    void slowPostIsNotRetried_outcomeUnknown() {
        behaviour = Behaviour.SLOW;
        assertThatThrownBy(() -> adapter().registerVaccination(CMD))
                .isInstanceOf(RegistryException.class)
                .hasFieldOrPropertyWithValue("kind", RegistryException.Kind.TIMEOUT);
        assertThat(hits.get()).isEqualTo(1);           // no automatic duplicate POST
    }

    @Test
    void server5xxIsRetriedThenReportedUnavailable() {
        behaviour = Behaviour.ERROR_503;
        assertThatThrownBy(() -> adapter().registerVaccination(CMD))
                .hasFieldOrPropertyWithValue("kind", RegistryException.Kind.UNAVAILABLE);
        assertThat(hits.get()).isEqualTo(3);
    }

    @Test
    void transient5xxRecoversOnRetryWithSameIdempotencyKey() {
        behaviour = Behaviour.FLAKY_ONCE;
        assertThat(adapter().registerVaccination(CMD).registrationId()).isEqualTo("REG-000001");
        assertThat(hits.get()).isEqualTo(2);
        assertThat(lastKey).isEqualTo("key-123");
    }

    @Test
    void connectionRefusedIsUnavailable() {
        int port = server.getAddress().getPort();
        server.stop(0);
        assertThatThrownBy(() -> adapter("http://127.0.0.1:" + port).lookupMicrochip("900000000000001"))
                .hasFieldOrPropertyWithValue("kind", RegistryException.Kind.UNAVAILABLE);
    }

    @Test
    void invalidResponseIsDetectedAndNotRetried() {
        behaviour = Behaviour.GARBAGE;
        assertThatThrownBy(() -> adapter().lookupMicrochip("900000000000001"))
                .hasFieldOrPropertyWithValue("kind", RegistryException.Kind.INVALID_RESPONSE);
        assertThat(hits.get()).isEqualTo(1);
    }

    @Test
    void businessRejectionIsDistinctFromTechnicalFailure() {
        behaviour = Behaviour.REJECT_422;
        assertThatThrownBy(() -> adapter().registerVaccination(CMD))
                .isInstanceOf(RegistryRejectedException.class)
                .hasFieldOrPropertyWithValue("code", "CHIP_NOT_ACTIVE");
        assertThat(hits.get()).isEqualTo(1);
    }

    private static void send(com.sun.net.httpserver.HttpExchange ex, int status, String body) throws IOException {
        byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
        ex.getResponseHeaders().set("Content-Type", "application/json");
        try {
            ex.sendResponseHeaders(status, bytes.length);
            try (OutputStream os = ex.getResponseBody()) {
                os.write(bytes);
            }
        } catch (IOException ignored) {
            // client already gave up (timeout)
        }
    }

    private static void sleep(long ms) {
        try {
            Thread.sleep(ms);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }
}
