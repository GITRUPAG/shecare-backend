package com.app.shecare.service;

import com.app.shecare.dto.DailySymptomLogRequest;
import com.app.shecare.dto.DailySymptomLogResponse;
import com.app.shecare.dto.SymptomHistoryResponse;
import com.app.shecare.entity.DailySymptomLog;
import com.app.shecare.entity.PeriodLog;
import com.app.shecare.entity.PeriodPrediction;
import com.app.shecare.entity.User;
import com.app.shecare.repository.DailySymptomLogRepository;
import com.app.shecare.repository.PeriodLogRepository;
import com.app.shecare.repository.PeriodPredictionRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class SymptomService {

    private final DailySymptomLogRepository symptomLogRepository;
    private final PeriodPredictionRepository predictionRepository;
    private final PeriodLogRepository periodLogRepository;

    // ─── Enum-like constants for phase emojis ─────────────────────────────────
    private static final Map<String, String> PHASE_EMOJI = Map.of(
        "Menstrual",  "🩸",
        "Follicular", "🌸",
        "Fertile",    "💚",
        "Ovulation",  "🌕",
        "Luteal",     "🌙",
        "PMS",        "⚡",
        "unknown",    "❓"
    );

    // ─────────────────────────────────────────────────────────────────────────
    // CREATE or UPDATE — upsert by (user + logDate)
    // Called from: standalone form, post-period log, daily tracker
    // ─────────────────────────────────────────────────────────────────────────
    public DailySymptomLogResponse saveSymptomLog(User user, DailySymptomLogRequest request) {

        LocalDate logDate = request.getLogDate() != null
                          ? request.getLogDate()
                          : LocalDate.now();

        // Resolve cycle phase at the time of logging
        String cyclePhase = resolveCyclePhase(user, logDate);

        // Upsert: update existing record for that date, or create new
        DailySymptomLog log = symptomLogRepository
                .findByUserAndLogDate(user, logDate)
                .orElse(DailySymptomLog.builder()
                        .user(user)
                        .logDate(logDate)
                        .build());

        log.setMood(request.getMood());
        log.setFlowIntensity(request.getFlowIntensity());
        log.setPainLevel(request.getPainLevel());
        log.setSleepHours(request.getSleepHours());
        log.setStressLevel(request.getStressLevel());
        log.setEnergyLevel(request.getEnergyLevel());
        log.setNotes(request.getNotes());
        log.setCyclePhase(cyclePhase);

        // Convert list → comma-separated string for storage
        if (request.getSymptoms() != null && !request.getSymptoms().isEmpty()) {
            log.setSymptoms(String.join(",", request.getSymptoms()));
        } else {
            log.setSymptoms(null);
        }

        symptomLogRepository.save(log);

        return toResponse(log);
    }

    // ─────────────────────────────────────────────────────────────────────────
    // GET single day log (today or specific date)
    // ─────────────────────────────────────────────────────────────────────────
    public DailySymptomLogResponse getSymptomLog(User user, LocalDate date) {
        LocalDate target = date != null ? date : LocalDate.now();

        return symptomLogRepository
                .findByUserAndLogDate(user, target)
                .map(this::toResponse)
                .orElseGet(() -> {
                    // Return an empty response pre-filled with today's phase
                    // so the frontend can show the right phase context
                    String phase = resolveCyclePhase(user, target);
                    return DailySymptomLogResponse.builder()
                            .logDate(target)
                            .cyclePhase(phase)
                            .phaseEmoji(PHASE_EMOJI.getOrDefault(phase, "❓"))
                            .symptoms(List.of())
                            .build();
                });
    }

    // ─────────────────────────────────────────────────────────────────────────
    // GET full history with aggregated summary
    // ─────────────────────────────────────────────────────────────────────────
    public SymptomHistoryResponse getHistory(User user, Integer days) {

        List<DailySymptomLog> logs;

        if (days != null && days > 0) {
            LocalDate from = LocalDate.now().minusDays(days);
            logs = symptomLogRepository
                    .findByUserAndLogDateBetweenOrderByLogDateDesc(user, from, LocalDate.now());
        } else {
            logs = symptomLogRepository.findByUserOrderByLogDateDesc(user);
        }

        List<DailySymptomLogResponse> responses = logs.stream()
                .map(this::toResponse)
                .collect(Collectors.toList());

        // ── Symptom frequency map ─────────────────────────────────────────────
        Map<String, Long> frequency = logs.stream()
                .filter(l -> l.getSymptoms() != null && !l.getSymptoms().isBlank())
                .flatMap(l -> Arrays.stream(l.getSymptoms().split(",")))
                .collect(Collectors.groupingBy(s -> s.trim(), Collectors.counting()));

        // ── Average metrics ───────────────────────────────────────────────────
        OptionalDouble avgPain    = logs.stream().filter(l -> l.getPainLevel()   != null)
                                        .mapToInt(DailySymptomLog::getPainLevel).average();
        OptionalDouble avgSleep   = logs.stream().filter(l -> l.getSleepHours()  != null)
                                        .mapToInt(DailySymptomLog::getSleepHours).average();
        OptionalDouble avgStress  = logs.stream().filter(l -> l.getStressLevel() != null)
                                        .mapToInt(DailySymptomLog::getStressLevel).average();
        OptionalDouble avgEnergy  = logs.stream().filter(l -> l.getEnergyLevel() != null)
                                        .mapToInt(DailySymptomLog::getEnergyLevel).average();

        return SymptomHistoryResponse.builder()
                .logs(responses)
                .symptomFrequency(frequency)
                .avgPainLevel(  avgPain.isPresent()   ? Math.round(avgPain.getAsDouble()   * 10.0) / 10.0 : null)
                .avgSleepHours( avgSleep.isPresent()  ? Math.round(avgSleep.getAsDouble()  * 10.0) / 10.0 : null)
                .avgStressLevel(avgStress.isPresent() ? Math.round(avgStress.getAsDouble() * 10.0) / 10.0 : null)
                .avgEnergyLevel(avgEnergy.isPresent() ? Math.round(avgEnergy.getAsDouble() * 10.0) / 10.0 : null)
                .totalLogs(logs.size())
                .build();
    }

    // ─────────────────────────────────────────────────────────────────────────
    // GET logs filtered by cycle phase (e.g. all "Menstrual" phase logs)
    // Useful for phase-based pattern insights
    // ─────────────────────────────────────────────────────────────────────────
    public List<DailySymptomLogResponse> getLogsByPhase(User user, String phase) {
        return symptomLogRepository
                .findByUserAndCyclePhaseOrderByLogDateDesc(user, phase)
                .stream()
                .map(this::toResponse)
                .collect(Collectors.toList());
    }

    /**
     * Summarize this user's dated symptom logs by estimated cycle phase.
     * Menstrual dates use logged bleeding dates; other phases use observed
     * cycle lengths or the user's median observed interval for the current cycle.
     */
    public Map<String, Object> getPhaseSymptomInsights(User user) {
        List<PeriodLog> periods = new ArrayList<>(periodLogRepository.findByUserOrderByStartDateDesc(user));
        periods.removeIf(p -> p.getStartDate() == null || p.getEndDate() == null);
        periods.sort(Comparator.comparing(PeriodLog::getStartDate));

        List<Integer> observedLengths = new ArrayList<>();
        for (int i = 1; i < periods.size(); i++) {
            long days = java.time.temporal.ChronoUnit.DAYS.between(
                    periods.get(i - 1).getStartDate(), periods.get(i).getStartDate());
            if (days >= 15 && days <= 90) observedLengths.add((int) days);
        }
        observedLengths.sort(Integer::compareTo);
        Integer typicalCycleLength = observedLengths.isEmpty() ? null
                : observedLengths.get(observedLengths.size() / 2);

        Map<String, PhaseAggregate> aggregates = new LinkedHashMap<>();
        for (String phase : List.of("Menstrual", "Follicular", "Fertile", "Ovulation", "Luteal", "PMS")) {
            aggregates.put(phase, new PhaseAggregate());
        }

        int unclassifiedDays = 0;
        for (DailySymptomLog log : symptomLogRepository.findByUserOrderByLogDateDesc(user)) {
            PhaseAssignment assignment = estimatePhase(log.getLogDate(), periods, typicalCycleLength);
            if (assignment == null || !aggregates.containsKey(assignment.phase())) {
                unclassifiedDays++;
                continue;
            }
            aggregates.get(assignment.phase()).add(log, assignment.cycleStart());
        }

        List<Map<String, Object>> phaseResults = new ArrayList<>();
        aggregates.forEach((phase, aggregate) -> phaseResults.add(aggregate.toMap(phase)));

        return Map.of(
                "method", "dated_logs_grouped_by_observed_or_estimated_cycle_phase",
                "phase_estimates", true,
                "unclassified_log_days", unclassifiedDays,
                "phases", phaseResults,
                "note", "Menstruation uses logged bleeding dates. Other phase labels are calendar estimates, not confirmation of ovulation. Symptom frequency is descriptive and does not show cause or diagnosis. Patterns require logs across at least 2 cycles."
        );
    }

    private PhaseAssignment estimatePhase(LocalDate day, List<PeriodLog> periods, Integer typicalCycleLength) {
        if (day == null || periods.isEmpty()) return null;

        int index = -1;
        for (int i = 0; i < periods.size(); i++) {
            if (periods.get(i).getStartDate().isAfter(day)) break;
            index = i;
        }
        if (index < 0) return null;

        PeriodLog current = periods.get(index);
        String cycleId = current.getStartDate().toString();
        if (!day.isBefore(current.getStartDate()) && !day.isAfter(current.getEndDate())) {
            return new PhaseAssignment("Menstrual", cycleId);
        }

        boolean hasNextLoggedStart = index + 1 < periods.size();
        int cycleLength;
        LocalDate nextStart;
        if (hasNextLoggedStart) {
            cycleLength = (int) java.time.temporal.ChronoUnit.DAYS.between(
                    current.getStartDate(), periods.get(index + 1).getStartDate());
            nextStart = periods.get(index + 1).getStartDate();
        } else {
            if (typicalCycleLength == null) return null;
            cycleLength = typicalCycleLength;
            nextStart = current.getStartDate().plusDays(cycleLength);
        }
        if (cycleLength < 15 || cycleLength > 90 || !day.isBefore(nextStart)) return null;

        LocalDate ovulation = current.getStartDate().plusDays(cycleLength - 14L);
        LocalDate fertileStart = ovulation.minusDays(5);
        LocalDate fertileEnd = ovulation.plusDays(1);
        if (!day.isBefore(nextStart.minusDays(5))) return new PhaseAssignment("PMS", cycleId);
        if (day.equals(ovulation)) return new PhaseAssignment("Ovulation", cycleId);
        if (!day.isBefore(fertileStart) && !day.isAfter(fertileEnd)) {
            return new PhaseAssignment("Fertile", cycleId);
        }
        if (day.isBefore(fertileStart)) return new PhaseAssignment("Follicular", cycleId);
        if (day.isAfter(fertileEnd)) return new PhaseAssignment("Luteal", cycleId);
        return null;
    }

    private record PhaseAssignment(String phase, String cycleStart) {}

    private static final class PhaseAggregate {
        private final Set<String> cycles = new HashSet<>();
        private final Map<String, Integer> symptomDays = new TreeMap<>();
        private int loggedDays;
        private double painTotal;
        private int painCount;
        private double stressTotal;
        private int stressCount;
        private double energyTotal;
        private int energyCount;
        private double sleepTotal;
        private int sleepCount;

        void add(DailySymptomLog log, String cycleStart) {
            loggedDays++;
            cycles.add(cycleStart);
            if (log.getSymptoms() != null && !log.getSymptoms().isBlank()) {
                Arrays.stream(log.getSymptoms().split(","))
                        .map(String::trim)
                        .filter(s -> !s.isEmpty())
                        .map(String::toUpperCase)
                        .distinct()
                        .forEach(s -> symptomDays.merge(s, 1, Integer::sum));
            }
            if (log.getPainLevel() != null) { painTotal += log.getPainLevel(); painCount++; }
            if (log.getStressLevel() != null) { stressTotal += log.getStressLevel(); stressCount++; }
            if (log.getEnergyLevel() != null) { energyTotal += log.getEnergyLevel(); energyCount++; }
            if (log.getSleepHours() != null) { sleepTotal += log.getSleepHours(); sleepCount++; }
        }

        Map<String, Object> toMap(String phase) {
            Map<String, Double> frequency = new TreeMap<>();
            symptomDays.forEach((symptom, count) -> frequency.put(symptom,
                    loggedDays == 0 ? 0.0 : Math.round(count * 1000.0 / loggedDays) / 10.0));
            Map<String, Object> result = new LinkedHashMap<>();
            result.put("phase", phase);
            result.put("logged_days", loggedDays);
            result.put("cycles_observed", cycles.size());
            result.put("status", cycles.size() >= 2 && loggedDays >= 3
                    ? "descriptive_pattern_available" : "insufficient_history");
            result.put("symptom_on_percent_of_logged_days", frequency);
            result.put("average_pain_level", average(painTotal, painCount));
            result.put("average_stress_level", average(stressTotal, stressCount));
            result.put("average_energy_level", average(energyTotal, energyCount));
            result.put("average_sleep_hours", average(sleepTotal, sleepCount));
            return result;
        }

        private Double average(double total, int count) {
            return count == 0 ? null : Math.round(total * 10.0 / count) / 10.0;
        }
    }

    // ─────────────────────────────────────────────────────────────────────────
    // DELETE a log by ID
    // ─────────────────────────────────────────────────────────────────────────
    public void deleteSymptomLog(User user, Long id) {
        DailySymptomLog log = symptomLogRepository.findById(id)
                .orElseThrow(() -> new RuntimeException("Symptom log not found."));

        if (!log.getUser().getId().equals(user.getId())) {
            throw new RuntimeException("You are not allowed to delete this log.");
        }

        symptomLogRepository.delete(log);
    }

    // ─────────────────────────────────────────────────────────────────────────
    // INTERNAL: Resolve current cycle phase for a given date
    // Mirrors the logic in PeriodService.getCycleCalendar() exactly
    // ─────────────────────────────────────────────────────────────────────────
    public String resolveCyclePhase(User user, LocalDate date) {
        PeriodPrediction prediction = predictionRepository
                .findTopByUserOrderByPredictedStartDateDesc(user)
                .orElse(null);

        if (prediction == null) return "unknown";

        LocalDate pmsStart = prediction.getPredictedStartDate().minusDays(5);

        if (!date.isBefore(prediction.getPredictedStartDate())
                && !date.isAfter(prediction.getPredictedEndDate())) {
            return "Menstrual";
        } else if (!date.isBefore(prediction.getFertileStart())
                && !date.isAfter(prediction.getFertileEnd())) {
            return "Fertile";
        } else if (date.equals(prediction.getOvulationDay())) {
            return "Ovulation";
        } else if (date.isAfter(prediction.getOvulationDay())
                && date.isBefore(pmsStart)) {
            return "Luteal";
        } else if (!date.isBefore(pmsStart)
                && date.isBefore(prediction.getPredictedStartDate())) {
            return "PMS";
        } else {
            return "Follicular";
        }
    }

    // ─────────────────────────────────────────────────────────────────────────
    // INTERNAL: Entity → Response mapper
    // ─────────────────────────────────────────────────────────────────────────
    private DailySymptomLogResponse toResponse(DailySymptomLog log) {
        List<String> symptomList = (log.getSymptoms() != null && !log.getSymptoms().isBlank())
                ? Arrays.asList(log.getSymptoms().split(","))
                : List.of();

        String phase = log.getCyclePhase() != null ? log.getCyclePhase() : "unknown";

        return DailySymptomLogResponse.builder()
                .id(log.getId())
                .logDate(log.getLogDate())
                .cyclePhase(phase)
                .phaseEmoji(PHASE_EMOJI.getOrDefault(phase, "❓"))
                .mood(log.getMood())
                .flowIntensity(log.getFlowIntensity())
                .painLevel(log.getPainLevel())
                .sleepHours(log.getSleepHours())
                .stressLevel(log.getStressLevel())
                .energyLevel(log.getEnergyLevel())
                .symptoms(symptomList)
                .notes(log.getNotes())
                .createdAt(log.getCreatedAt() != null
                        ? log.getCreatedAt().format(DateTimeFormatter.ISO_LOCAL_DATE_TIME) : null)
                .updatedAt(log.getUpdatedAt() != null
                        ? log.getUpdatedAt().format(DateTimeFormatter.ISO_LOCAL_DATE_TIME) : null)
                .build();
    }
}
