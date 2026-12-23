package com.app.shecare.dto.ai;

import jakarta.validation.constraints.NotNull;
import lombok.Data;
import java.time.LocalDate;

@Data
public class PeriodEntry {

    @NotNull
    private LocalDate start;

    @NotNull
    private LocalDate end;

}
