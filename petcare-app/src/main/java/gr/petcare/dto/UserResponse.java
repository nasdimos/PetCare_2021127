package gr.petcare.dto;

public record UserResponse(Long id, String username, String fullName, String email, String role) {
}
