package gr.petcare.web.mvc;

import gr.petcare.dto.CompleteVisitRequest;
import gr.petcare.dto.VaccinationInput;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import org.springframework.format.annotation.DateTimeFormat;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

public class CompleteForm {
    @NotBlank @Size(max = 2000) private String notes;
    @Size(max = 1000) private String treatment;
    @Size(max = 80) private String vaccine1;
    @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) private LocalDate nextDue1;
    @Size(max = 80) private String vaccine2;
    @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) private LocalDate nextDue2;

    public CompleteVisitRequest toRequest() {
        List<VaccinationInput> v = new ArrayList<>();
        if (vaccine1 != null && !vaccine1.isBlank()) v.add(new VaccinationInput(vaccine1, nextDue1));
        if (vaccine2 != null && !vaccine2.isBlank()) v.add(new VaccinationInput(vaccine2, nextDue2));
        return new CompleteVisitRequest(notes, treatment, v);
    }

    public String getNotes() { return notes; }
    public void setNotes(String notes) { this.notes = notes; }
    public String getTreatment() { return treatment; }
    public void setTreatment(String treatment) { this.treatment = treatment; }
    public String getVaccine1() { return vaccine1; }
    public void setVaccine1(String vaccine1) { this.vaccine1 = vaccine1; }
    public LocalDate getNextDue1() { return nextDue1; }
    public void setNextDue1(LocalDate nextDue1) { this.nextDue1 = nextDue1; }
    public String getVaccine2() { return vaccine2; }
    public void setVaccine2(String vaccine2) { this.vaccine2 = vaccine2; }
    public LocalDate getNextDue2() { return nextDue2; }
    public void setNextDue2(LocalDate nextDue2) { this.nextDue2 = nextDue2; }
}
