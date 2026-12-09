package fr.epita.thanos.itadaki.dto;

import java.time.LocalDate;

public record DailyEvolutionPoint(
        LocalDate date,
        double totalCalories,
        double totalCarbsGrams,
        double totalLipidsGrams,
        double totalProteinsGrams,
        int mealCount,
        Double averageHealthScore,
        double calorieGoalProgressPercent
) {
}
