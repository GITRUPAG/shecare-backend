package com.app.shecare.dto;

import lombok.Data;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.NotNull;
import com.fasterxml.jackson.annotation.JsonIgnore;

import java.time.LocalDate;

@Data
public class PeriodLogRequest {

    @NotNull
    private LocalDate startDate;

    @NotNull
    private LocalDate endDate;

    @AssertTrue(message = "Period dates must be ordered, not in the future, and no longer than 60 days")
    @JsonIgnore
    public boolean isPeriodRangeValid() {
        if (startDate == null || endDate == null) return false;
        return !endDate.isBefore(startDate)
                && !startDate.isAfter(LocalDate.now())
                && !endDate.isAfter(LocalDate.now())
                && endDate.toEpochDay() - startDate.toEpochDay() + 1 <= 60;
    }

}
