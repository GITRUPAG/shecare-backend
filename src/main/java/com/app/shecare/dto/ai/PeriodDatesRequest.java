package com.app.shecare.dto.ai;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.fasterxml.jackson.annotation.JsonIgnore;
import jakarta.validation.Valid;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import lombok.Data;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

@Data
public class PeriodDatesRequest {

    @NotEmpty
    @Valid
    private List<PeriodEntry> periods;

    @JsonProperty("num_cycles")
    @Min(1)
    @Max(6)
    private int numCycles = 3;

    @AssertTrue(message = "Period dates must be valid, non-overlapping, and within supported ranges")
    @JsonIgnore
    public boolean isPeriodHistoryValid() {
        if (periods == null || periods.size() < 2 || periods.size() > 120) return false;

        List<PeriodEntry> ordered = new ArrayList<>(periods);
        if (ordered.stream().anyMatch(p -> p == null || p.getStart() == null || p.getEnd() == null)) return false;
        ordered.sort((a, b) -> a.getStart().compareTo(b.getStart()));

        LocalDate today = LocalDate.now();
        PeriodEntry previous = null;
        for (PeriodEntry current : ordered) {
            if (current.getEnd().isBefore(current.getStart())
                    || current.getEnd().isAfter(today)
                    || current.getStart().isAfter(today)
                    || current.getEnd().toEpochDay() - current.getStart().toEpochDay() + 1 > 60) {
                return false;
            }
            if (previous != null) {
                long cycleDays = current.getStart().toEpochDay() - previous.getStart().toEpochDay();
                if (!current.getStart().isAfter(previous.getEnd()) || cycleDays < 1 || cycleDays > 365) return false;
            }
            previous = current;
        }
        return true;
    }

}
