package fr.epita.thanos.itadaki.dto;

import fr.epita.thanos.itadaki.domain.AnalysisSource;
import fr.epita.thanos.itadaki.domain.MealAnalysis;
import io.swagger.v3.oas.annotations.media.Schema;

import java.time.LocalDateTime;

@Schema(description = "Détail d'une analyse nutritionnelle effectuée sur un repas")
public record MealAnalysisDto(
        Long id,
        int attemptNumber,
        AnalysisSource source,
        String sourceLabel,
        String dishName,
        String ingredients,
        double carbohydratesGrams,
        double lipidsGrams,
        double proteinsGrams,
        double calories,
        Integer healthScore,
        String nutritionAdvice,
        String userFeedback,
        String modelName,
        LocalDateTime createdAt
) {
    public static MealAnalysisDto from(MealAnalysis analysis) {
        return new MealAnalysisDto(
                analysis.getId(),
                analysis.getAttemptNumber(),
                analysis.getSource(),
                analysis.getSource().getLabelFr(),
                analysis.getDishName(),
                analysis.getIngredients(),
                round1(analysis.getCarbohydratesGrams()),
                round1(analysis.getLipidsGrams()),
                round1(analysis.getProteinsGrams()),
                round1(analysis.getCalories()),
                analysis.getHealthScore(),
                analysis.getNutritionAdvice(),
                analysis.getUserFeedback(),
                analysis.getModelName(),
                analysis.getCreatedAt()
        );
    }

    private static double round1(double value) {
        return Math.round(value * 10.0) / 10.0;
    }
}
