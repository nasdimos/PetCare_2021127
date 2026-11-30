package gr.petcare.web.mvc;

import gr.petcare.domain.VetAvailability;
import gr.petcare.dto.AvailabilitySlot;
import org.springframework.format.annotation.DateTimeFormat;

import java.time.DayOfWeek;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.List;

/** One row per weekday with a single working window. */
public class AvailabilityForm {

    public static class Row {
        private DayOfWeek day;
        private boolean enabled;
        @DateTimeFormat(pattern = "HH:mm") private LocalTime start;
        @DateTimeFormat(pattern = "HH:mm") private LocalTime end;

        public DayOfWeek getDay() { return day; }
        public void setDay(DayOfWeek day) { this.day = day; }
        public boolean isEnabled() { return enabled; }
        public void setEnabled(boolean enabled) { this.enabled = enabled; }
        public LocalTime getStart() { return start; }
        public void setStart(LocalTime start) { this.start = start; }
        public LocalTime getEnd() { return end; }
        public void setEnd(LocalTime end) { this.end = end; }
    }

    private List<Row> rows = new ArrayList<>();

    public static AvailabilityForm from(List<VetAvailability> current) {
        AvailabilityForm f = new AvailabilityForm();
        for (DayOfWeek d : DayOfWeek.values()) {
            Row r = new Row();
            r.setDay(d);
            current.stream().filter(a -> a.getDayOfWeek() == d).findFirst().ifPresentOrElse(a -> {
                r.setEnabled(true);
                r.setStart(a.getStartTime());
                r.setEnd(a.getEndTime());
            }, () -> {
                r.setStart(LocalTime.of(9, 0));
                r.setEnd(LocalTime.of(17, 0));
            });
            f.rows.add(r);
        }
        return f;
    }

    public List<AvailabilitySlot> toSlots() {
        return rows.stream().filter(Row::isEnabled)
                .map(r -> new AvailabilitySlot(r.getDay(), r.getStart(), r.getEnd())).toList();
    }

    public List<Row> getRows() { return rows; }
    public void setRows(List<Row> rows) { this.rows = rows; }
}
