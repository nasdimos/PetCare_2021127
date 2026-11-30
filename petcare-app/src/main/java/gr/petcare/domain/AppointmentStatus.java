package gr.petcare.domain;

public enum AppointmentStatus {
    REQUESTED,
    CONFIRMED,
    COMPLETED,
    CANCELLED;

    public boolean isActive() {
        return this == REQUESTED || this == CONFIRMED;
    }
}
