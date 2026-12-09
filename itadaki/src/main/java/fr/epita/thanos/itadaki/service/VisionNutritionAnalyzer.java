package fr.epita.thanos.itadaki.service;

import fr.epita.thanos.itadaki.domain.AiProvider;
import fr.epita.thanos.itadaki.domain.MealAnalysis;
import fr.epita.thanos.itadaki.dto.AiDishAnalysisResult;

public interface VisionNutritionAnalyzer {

    AiDishAnalysisResult analyzePlate(byte[] imageBytes, String contentType);

    AiDishAnalysisResult reanalyzePlate(byte[] imageBytes, String contentType, MealAnalysis previousAnalysis, String userFeedback);

    String getConfiguredModelName();

    default AiDishAnalysisResult analyzePlate(byte[] imageBytes, String contentType, AiProvider provider) {
        return analyzePlate(imageBytes, contentType);
    }

    default AiDishAnalysisResult reanalyzePlate(
            byte[] imageBytes,
            String contentType,
            MealAnalysis previousAnalysis,
            String userFeedback,
            AiProvider provider
    ) {
        return reanalyzePlate(imageBytes, contentType, previousAnalysis, userFeedback);
    }

    default String getConfiguredModelName(AiProvider provider) {
        return getConfiguredModelName();
    }
}
