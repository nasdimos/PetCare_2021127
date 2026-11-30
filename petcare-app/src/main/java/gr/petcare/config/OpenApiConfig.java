package gr.petcare.config;

import io.swagger.v3.oas.models.Components;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.security.SecurityRequirement;
import io.swagger.v3.oas.models.security.SecurityScheme;
import org.springdoc.core.models.GroupedOpenApi;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class OpenApiConfig {

    @Bean
    OpenAPI petcareOpenApi() {
        return new OpenAPI()
                .info(new Info().title("PetCare API").version("v1")
                        .description("""
                                Veterinary appointments and pet medical history.

                                1. Get a token: `POST /api/auth/token` with a demo user (see README).
                                2. Click **Authorize** and paste the `accessToken`.

                                Errors always use the `ApiError` schema. 400 = invalid input, 401 = no/invalid token,
                                403 = wrong role, 404 = not found or not yours, 409 = conflicts with current state,
                                422 = business rule violated, 503/504 = the external pet registry is unavailable/slow."""))
                .components(new Components().addSecuritySchemes("bearerAuth",
                        new SecurityScheme().type(SecurityScheme.Type.HTTP).scheme("bearer").bearerFormat("JWT")))
                .addSecurityItem(new SecurityRequirement().addList("bearerAuth"));
    }

    @Bean
    GroupedOpenApi api() {
        return GroupedOpenApi.builder().group("petcare-api").pathsToMatch("/api/**").build();
    }
}
