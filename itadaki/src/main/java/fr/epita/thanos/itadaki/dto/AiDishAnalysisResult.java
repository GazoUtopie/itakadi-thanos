package fr.epita.thanos.itadaki.dto;

import java.util.List;

public record AiDishAnalysisResult(
        String dishName,
        List<String> detectedIngredients,
        double carbohydratesGrams,
        double lipidsGrams,
        double proteinsGrams,
        double calories,
        Integer healthScore,
        String nutritionAdvice,
        String rawResponse
) {
    public AiDishAnalysisResult withRawResponse(String raw) {
        return new AiDishAnalysisResult(
                dishName,
                detectedIngredients,
                carbohydratesGrams,
                lipidsGrams,
                proteinsGrams,
                calories,
                healthScore,
                nutritionAdvice,
                raw
        );
    }
}
