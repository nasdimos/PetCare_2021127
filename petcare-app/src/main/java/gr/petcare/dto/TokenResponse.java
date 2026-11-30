package gr.petcare.dto;

public record TokenResponse(String accessToken, String tokenType, long expiresIn, String role) {
}
