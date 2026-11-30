package gr.petcare;

import gr.petcare.model.Owner;
import gr.petcare.model.Pet;
import gr.petcare.repository.OwnerRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.web.servlet.MockMvc;

import java.time.LocalDate;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
class PetCareApplicationTests {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private OwnerRepository ownerRepository;

    @Test
    void healthEndpointReturnsUp() throws Exception {
        mockMvc.perform(get("/api/health"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("UP"));
    }

    @Test
    void ownerWithPetIsPersisted() {
        Owner owner = new Owner("Maria", "Papadopoulou", "maria@example.com", "6900000000");
        owner.addPet(new Pet("Rex", "Dog", "Labrador", LocalDate.of(2020, 5, 1)));

        Owner saved = ownerRepository.save(owner);

        assertThat(saved.getId()).isNotNull();
        assertThat(saved.getPets()).hasSize(1);
        assertThat(saved.getPets().get(0).getOwner()).isSameAs(saved);
    }
}
