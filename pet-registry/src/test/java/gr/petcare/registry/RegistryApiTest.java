package gr.petcare.registry;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(properties = "registry.api-token=test-token")
@AutoConfigureMockMvc
class RegistryApiTest {

    private static final String BODY = """
            {"chipNumber":"900000000000001","vaccine":"Rabies","administeredOn":"2026-11-30","veterinarian":"Dr. A"}""";

    @Autowired MockMvc mvc;
    @Autowired RegistryStore store;
    @Autowired FaultInjection faults;

    @AfterEach
    void reset() {
        faults.set(FaultInjection.Fault.NONE);
    }

    @Test
    void microchipLookupIsPublic() throws Exception {
        mvc.perform(get("/api/v1/microchips/900000000000001"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.species").value("DOG"));
        mvc.perform(get("/api/v1/microchips/123456789012345"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("CHIP_NOT_FOUND"));
    }

    @Test
    void vaccinationRequiresToken() throws Exception {
        mvc.perform(post("/api/v1/vaccinations").header("Idempotency-Key", "k0")
                        .contentType(MediaType.APPLICATION_JSON).content(BODY))
                .andExpect(status().isUnauthorized());
        mvc.perform(post("/api/v1/vaccinations").header("Idempotency-Key", "k0")
                        .header("Authorization", "Bearer wrong")
                        .contentType(MediaType.APPLICATION_JSON).content(BODY))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void sameIdempotencyKeyDoesNotCreateSecondRegistration() throws Exception {
        int before = store.registrationCount();
        String first = mvc.perform(post("/api/v1/vaccinations").header("Idempotency-Key", "k1")
                        .header("Authorization", "Bearer test-token")
                        .contentType(MediaType.APPLICATION_JSON).content(BODY))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        String second = mvc.perform(post("/api/v1/vaccinations").header("Idempotency-Key", "k1")
                        .header("Authorization", "Bearer test-token")
                        .contentType(MediaType.APPLICATION_JSON).content(BODY))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        assertThat(second).isEqualTo(first);
        assertThat(store.registrationCount()).isEqualTo(before + 1);

        mvc.perform(post("/api/v1/vaccinations").header("Idempotency-Key", "k1")
                        .header("Authorization", "Bearer test-token")
                        .contentType(MediaType.APPLICATION_JSON).content(BODY.replace("Rabies", "Parvo")))
                .andExpect(status().isConflict());
    }

    @Test
    void lostChipIsRejected() throws Exception {
        mvc.perform(post("/api/v1/vaccinations").header("Idempotency-Key", "k2")
                        .header("Authorization", "Bearer test-token")
                        .contentType(MediaType.APPLICATION_JSON).content(BODY.replace("900000000000001", "900000000000009")))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.code").value("CHIP_NOT_ACTIVE"));
    }

    @Test
    void injectedServiceUnavailable() throws Exception {
        faults.set(new FaultInjection.Fault(FaultInjection.Mode.ERROR_503, 0, 1));
        mvc.perform(get("/api/v1/microchips/900000000000001")).andExpect(status().isServiceUnavailable());
        mvc.perform(get("/api/v1/microchips/900000000000001")).andExpect(status().isOk());
    }
}
