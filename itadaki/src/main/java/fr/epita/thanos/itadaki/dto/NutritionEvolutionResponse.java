package fr.epita.thanos.itadaki.dto;

import java.time.LocalDate;
import java.util.List;

public record NutritionEvolutionResponse(
        LocalDate startDate,
        LocalDate endDate,
        int totalMeals,
        double totalCalories,
        double averageDailyCalories,
        double averageDailyCarbsGrams,
        double averageDailyLipidsGrams,
        double averageDailyProteinsGrams,
        Double averageHealthScore,
        DailyGoalDto goals,
        List<DailyEvolutionPoint> dailyPoints
) {
}
