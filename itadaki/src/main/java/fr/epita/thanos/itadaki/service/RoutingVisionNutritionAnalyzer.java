package fr.epita.thanos.itadaki.service;

import fr.epita.thanos.itadaki.domain.AiProvider;
import fr.epita.thanos.itadaki.domain.MealAnalysis;
import fr.epita.thanos.itadaki.dto.AiDishAnalysisResult;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Primary;
import org.springframework.stereotype.Service;

import java.util.concurrent.atomic.AtomicReference;

@Service
@Primary
public class RoutingVisionNutritionAnalyzer implements VisionNutritionAnalyzer {

    private final OllamaVisionNutritionAnalyzer ollamaAnalyzer;
    private final GroqVisionNutritionAnalyzer groqAnalyzer;
    private final AtomicReference<AiProvider> activeProviderRef;

    public RoutingVisionNutritionAnalyzer(
            OllamaVisionNutritionAnalyzer ollamaAnalyzer,
            GroqVisionNutritionAnalyzer groqAnalyzer,
            @Value("${itadaki.ai.provider:OLLAMA}") AiProvider defaultProvider
    ) {
        this.ollamaAnalyzer = ollamaAnalyzer;
        this.groqAnalyzer = groqAnalyzer;
        this.activeProviderRef = new AtomicReference<>(defaultProvider != null ? defaultProvider : AiProvider.OLLAMA);
    }

    @Override
    public AiDishAnalysisResult analyzePlate(byte[] imageBytes, String contentType) {
        return analyzePlate(imageBytes, contentType, null);
    }

    @Override
    public AiDishAnalysisResult analyzePlate(byte[] imageBytes, String contentType, AiProvider provider) {
        return resolveAnalyzer(provider).analyzePlate(imageBytes, contentType);
    }

    @Override
    public AiDishAnalysisResult reanalyzePlate(
            byte[] imageBytes,
            String contentType,
            MealAnalysis previousAnalysis,
            String userFeedback
    ) {
        return reanalyzePlate(imageBytes, contentType, previousAnalysis, userFeedback, null);
    }

    @Override
    public AiDishAnalysisResult reanalyzePlate(
            byte[] imageBytes,
            String contentType,
            MealAnalysis previousAnalysis,
            String userFeedback,
            AiProvider provider
    ) {
        return resolveAnalyzer(provider).reanalyzePlate(imageBytes, contentType, previousAnalysis, userFeedback);
    }

    @Override
    public String getConfiguredModelName() {
        return getConfiguredModelName(null);
    }

    @Override
    public String getConfiguredModelName(AiProvider provider) {
        return resolveAnalyzer(provider).getConfiguredModelName();
    }

    public AiProvider getActiveProvider() {
        return activeProviderRef.get();
    }

    public void setActiveProvider(AiProvider provider) {
        if (provider != null) {
            activeProviderRef.set(provider);
        }
    }

    private VisionNutritionAnalyzer resolveAnalyzer(AiProvider requestedProvider) {
        AiProvider effective = requestedProvider != null ? requestedProvider : activeProviderRef.get();
        return effective == AiProvider.GROQ ? groqAnalyzer : ollamaAnalyzer;
    }
}
