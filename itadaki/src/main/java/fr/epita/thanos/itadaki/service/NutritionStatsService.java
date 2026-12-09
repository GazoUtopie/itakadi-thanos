package fr.epita.thanos.itadaki.service;

import fr.epita.thanos.itadaki.domain.DailyNutritionGoal;
import fr.epita.thanos.itadaki.domain.MealAnalysis;
import fr.epita.thanos.itadaki.domain.MealEntry;
import fr.epita.thanos.itadaki.dto.DailyEvolutionPoint;
import fr.epita.thanos.itadaki.dto.DailyGoalDto;
import fr.epita.thanos.itadaki.dto.NutritionEvolutionResponse;
import fr.epita.thanos.itadaki.repository.DailyNutritionGoalRepository;
import fr.epita.thanos.itadaki.repository.MealEntryRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.OptionalDouble;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class NutritionStatsService {

    private final MealEntryRepository mealEntryRepository;
    private final DailyNutritionGoalRepository goalRepository;

    @Transactional
    public DailyGoalDto getOrCreateGoals() {
        DailyNutritionGoal goal = goalRepository.findTopByOrderByIdDesc()
                .orElseGet(() -> goalRepository.save(new DailyNutritionGoal()));
        return DailyGoalDto.from(goal);
    }

    @Transactional
    public DailyGoalDto updateGoals(DailyGoalDto request) {
        DailyNutritionGoal goal = goalRepository.findTopByOrderByIdDesc()
                .orElseGet(DailyNutritionGoal::new);
        goal.setTargetCalories(round1(request.targetCalories()));
        goal.setTargetCarbsGrams(round1(request.targetCarbsGrams()));
        goal.setTargetLipidsGrams(round1(request.targetLipidsGrams()));
        goal.setTargetProteinsGrams(round1(request.targetProteinsGrams()));
        goal.setUpdatedAt(LocalDateTime.now());
        return DailyGoalDto.from(goalRepository.save(goal));
    }

    @Transactional
    public NutritionEvolutionResponse getEvolution(int days) {
        int clampedDays = Math.max(1, Math.min(days, 90));
        LocalDate endDate = LocalDate.now();
        LocalDate startDate = endDate.minusDays(clampedDays - 1L);

        DailyGoalDto goals = getOrCreateGoals();
        List<MealEntry> meals = mealEntryRepository.findInRangeWithAnalyses(
                startDate.atStartOfDay(),
                endDate.plusDays(1).atStartOfDay()
        );

        Map<LocalDate, List<MealEntry>> byDate = meals.stream()
                .collect(Collectors.groupingBy(m -> m.getConsumedAt().toLocalDate()));

        List<DailyEvolutionPoint> points = new ArrayList<>();
        double totalPeriodCalories = 0.0;
        double totalPeriodCarbs = 0.0;
        double totalPeriodLipids = 0.0;
        double totalPeriodProteins = 0.0;
        int activeDays = 0;
        List<Integer> allHealthScores = new ArrayList<>();

        for (LocalDate date = startDate; !date.isAfter(endDate); date = date.plusDays(1)) {
            List<MealEntry> dayMeals = byDate.getOrDefault(date, List.of());
            double dayCalories = 0.0;
            double dayCarbs = 0.0;
            double dayLipids = 0.0;
            double dayProteins = 0.0;
            List<Integer> dayScores = new ArrayList<>();

            for (MealEntry entry : dayMeals) {
                MealAnalysis current = entry.getCurrentAnalysis().orElse(null);
                if (current != null) {
                    dayCalories += current.getCalories();
                    dayCarbs += current.getCarbohydratesGrams();
                    dayLipids += current.getLipidsGrams();
                    dayProteins += current.getProteinsGrams();
                    if (current.getHealthScore() != null) {
                        dayScores.add(current.getHealthScore());
                        allHealthScores.add(current.getHealthScore());
                    }
                }
            }

            if (!dayMeals.isEmpty()) {
                activeDays++;
                totalPeriodCalories += dayCalories;
                totalPeriodCarbs += dayCarbs;
                totalPeriodLipids += dayLipids;
                totalPeriodProteins += dayProteins;
            }

            Double avgDayScore = averageScore(dayScores);
            double progressPercent = goals.targetCalories() > 0
                    ? round1((dayCalories / goals.targetCalories()) * 100.0)
                    : 0.0;

            points.add(new DailyEvolutionPoint(
                    date,
                    round1(dayCalories),
                    round1(dayCarbs),
                    round1(dayLipids),
                    round1(dayProteins),
                    dayMeals.size(),
                    avgDayScore,
                    progressPercent
            ));
        }

        int divisor = Math.max(1, activeDays);
        return new NutritionEvolutionResponse(
                startDate,
                endDate,
                meals.size(),
                round1(totalPeriodCalories),
                activeDays == 0 ? 0.0 : round1(totalPeriodCalories / divisor),
                activeDays == 0 ? 0.0 : round1(totalPeriodCarbs / divisor),
                activeDays == 0 ? 0.0 : round1(totalPeriodLipids / divisor),
                activeDays == 0 ? 0.0 : round1(totalPeriodProteins / divisor),
                averageScore(allHealthScores),
                goals,
                points
        );
    }

    @Transactional
    public DailyEvolutionPoint getTodaySummary() {
        NutritionEvolutionResponse evolution = getEvolution(1);
        return evolution.dailyPoints().getLast();
    }

    private static Double averageScore(List<Integer> scores) {
        if (scores.isEmpty()) {
            return null;
        }
        OptionalDouble avg = scores.stream().mapToInt(Integer::intValue).average();
        return avg.isPresent() ? round1(avg.getAsDouble()) : null;
    }

    private static double round1(double value) {
        return Math.round(value * 10.0) / 10.0;
    }
}
