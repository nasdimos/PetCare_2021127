package gr.petcare;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import gr.petcare.domain.AppUser;
import gr.petcare.domain.Pet;
import gr.petcare.port.PetRegistryPort;
import gr.petcare.port.RegistryException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.util.Optional;

import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** JWT authentication, role and ownership authorization, status codes and structured errors. */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Import(TestFixtures.FixedClock.class)
class ApiSecurityTest {

    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;
    @Autowired TestFixtures fx;
    @MockitoBean PetRegistryPort registry;

    AppUser maria, nikos, vet;
    Pet rex, max;

    @BeforeEach
    void setUp() {
        fx.clear();
        maria = fx.owner("maria");
        nikos = fx.owner("nikos");
        vet = fx.vet("vet1");
        rex = fx.pet(maria, "Rex", null);
        max = fx.pet(nikos, "Max", null);
    }

    private String token(String user) throws Exception {
        String body = mvc.perform(post("/api/auth/token").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"" + user + "\",\"password\":\"" + TestFixtures.PASSWORD + "\"}"))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        return "Bearer " + json.readTree(body).get("accessToken").asText();
    }

    @Test
    void healthIsPublic() throws Exception {
        mvc.perform(get("/api/health")).andExpect(status().isOk()).andExpect(jsonPath("$.status").value("UP"));
    }

    @Test
    void protectedEndpointWithoutTokenIs401() throws Exception {
        mvc.perform(get("/api/pets"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("UNAUTHENTICATED"));
        mvc.perform(get("/api/pets").header("Authorization", "Bearer not-a-jwt"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void wrongPasswordIs401() throws Exception {
        mvc.perform(post("/api/auth/token").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"maria\",\"password\":\"nope\"}"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("BAD_CREDENTIALS"));
    }

    @Test
    void ownerSeesOwnPetsOnly() throws Exception {
        String t = token("maria");
        mvc.perform(get("/api/pets").header("Authorization", t))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].name").value("Rex"));
    }

    @Test
    void ownerCannotReadAnotherOwnersHistory_404_noLeak() throws Exception {
        String t = token("maria");
        mvc.perform(get("/api/pets/" + max.getId() + "/history").header("Authorization", t))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("NOT_FOUND"))
                .andExpect(jsonPath("$.pet").doesNotExist());
    }

    @Test
    void ownerCannotUseVetEndpoints_403() throws Exception {
        String t = token("maria");
        mvc.perform(post("/api/appointments/1/confirm").header("Authorization", t))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("FORBIDDEN"));
    }

    @Test
    void vetCannotRegisterPets_403() throws Exception {
        mvc.perform(post("/api/pets").header("Authorization", token("vet1")).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"X\",\"species\":\"DOG\"}"))
                .andExpect(status().isForbidden());
    }

    @Test
    void invalidInputIs400WithFieldErrors() throws Exception {
        mvc.perform(post("/api/pets").header("Authorization", token("maria")).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"\",\"species\":\"DOG\",\"microchip\":\"123\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"))
                .andExpect(jsonPath("$.fieldErrors.length()").value(2));
    }

    @Test
    void bookThenDoubleBookGives201Then409() throws Exception {
        String body = "{\"petId\":%d,\"vetId\":%d,\"startTime\":\"2026-12-08T10:00:00\",\"reason\":\"x\"}";
        mvc.perform(post("/api/appointments").header("Authorization", token("maria")).contentType(MediaType.APPLICATION_JSON)
                        .content(body.formatted(rex.getId(), vet.getId())))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("REQUESTED"));
        mvc.perform(post("/api/appointments").header("Authorization", token("nikos")).contentType(MediaType.APPLICATION_JSON)
                        .content(body.formatted(max.getId(), vet.getId())))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("SLOT_TAKEN"));
    }

    @Test
    void businessRuleViolationIs422() throws Exception {
        mvc.perform(post("/api/appointments").header("Authorization", token("maria")).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"petId\":%d,\"vetId\":%d,\"startTime\":\"2026-12-07T09:00:00\"}".formatted(rex.getId(), vet.getId())))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.code").value("BOOKING_TOO_LATE"));
    }

    @Test
    void registryTimeoutDuringPetRegistrationIs504AndNothingSaved() throws Exception {
        when(registry.lookupMicrochip(anyString()))
                .thenThrow(new RegistryException(RegistryException.Kind.TIMEOUT, "slow", null));
        String t = token("maria");
        mvc.perform(post("/api/pets").header("Authorization", t).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Luna\",\"species\":\"CAT\",\"microchip\":\"900000000000002\"}"))
                .andExpect(status().isGatewayTimeout())
                .andExpect(jsonPath("$.code").value("REGISTRY_TIMEOUT"));
        mvc.perform(get("/api/pets").header("Authorization", t)).andExpect(jsonPath("$.length()").value(1));
    }

    @Test
    void unknownMicrochipIsBusinessReject422_notTechnicalError() throws Exception {
        when(registry.lookupMicrochip(anyString())).thenReturn(Optional.empty());
        mvc.perform(post("/api/pets").header("Authorization", token("maria")).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Luna\",\"species\":\"CAT\",\"microchip\":\"900000000000099\"}"))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.code").value("MICROCHIP_UNKNOWN"));
    }

    @Test
    void verifiedMicrochipPetIsCreated201() throws Exception {
        when(registry.lookupMicrochip("900000000000002"))
                .thenReturn(Optional.of(new PetRegistryPort.MicrochipInfo("900000000000002", "CAT", "Shorthair", "ACTIVE")));
        JsonNode created = json.readTree(mvc.perform(post("/api/pets").header("Authorization", token("maria"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Luna\",\"species\":\"CAT\",\"microchip\":\"900000000000002\"}"))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString());
        org.assertj.core.api.Assertions.assertThat(created.get("microchip").asText()).isEqualTo("900000000000002");
    }

    @Test
    void openApiSpecIsPublished() throws Exception {
        mvc.perform(get("/v3/api-docs/petcare-api"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.components.securitySchemes.bearerAuth.scheme").value("bearer"));
    }
}
