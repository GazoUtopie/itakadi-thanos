package fr.epita.thanos.itadaki.service;

import fr.epita.thanos.itadaki.domain.MealAnalysis;
import fr.epita.thanos.itadaki.dto.AiDishAnalysisResult;
import fr.epita.thanos.itadaki.exception.AiAnalysisException;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.stereotype.Service;
import org.springframework.util.MimeType;
import org.springframework.util.MimeTypeUtils;
import tools.jackson.databind.ObjectMapper;

@Slf4j
@Service
public class OllamaVisionNutritionAnalyzer implements VisionNutritionAnalyzer {

    private final ChatClient chatClient;
    private final ObjectMapper objectMapper;
    private final String configuredModel;

    public OllamaVisionNutritionAnalyzer(
            ChatClient.Builder chatClientBuilder,
            ObjectMapper objectMapper,
            @Value("${spring.ai.ollama.chat.model:gemma3:4b}") String configuredModel
    ) {
        this.chatClient = chatClientBuilder
                .defaultSystem(NutritionAiSupport.SYSTEM_PROMPT)
                .build();
        this.objectMapper = objectMapper;
        this.configuredModel = configuredModel;
    }

    @Override
    public AiDishAnalysisResult analyzePlate(byte[] imageBytes, String contentType) {
        return callVisionModel(imageBytes, contentType, NutritionAiSupport.buildAnalyzePrompt());
    }

    @Override
    public AiDishAnalysisResult reanalyzePlate(
            byte[] imageBytes,
            String contentType,
            MealAnalysis previousAnalysis,
            String userFeedback
    ) {
        return callVisionModel(
                imageBytes,
                contentType,
                NutritionAiSupport.buildReanalyzePrompt(previousAnalysis, userFeedback)
        );
    }

    @Override
    public String getConfiguredModelName() {
        return configuredModel;
    }

    private AiDishAnalysisResult callVisionModel(byte[] imageBytes, String contentType, String userPrompt) {
        MimeType mimeType = parseMimeType(contentType);
        ByteArrayResource imageResource = new ByteArrayResource(imageBytes) {
            @Override
            public String getFilename() {
                return "plate-image";
            }
        };

        String rawContent;
        try {
            rawContent = chatClient.prompt()
                    .user(userSpec -> userSpec
                            .text(userPrompt)
                            .media(mimeType, imageResource))
                    .call()
                    .content();
        } catch (Exception ex) {
            log.error("Erreur lors de l'appel à Ollama (modèle {}): {}", configuredModel, ex.getMessage(), ex);
            throw new AiAnalysisException(
                    "Impossible d'analyser l'image avec Ollama (modèle '" + configuredModel + "'). "
                            + "Vérifiez qu'Ollama est démarré et qu'un modèle multimodal est installé "
                            + "(ex: `ollama pull " + configuredModel + "`). Détail : " + ex.getMessage(),
                    ex
            );
        }

        if (rawContent == null || rawContent.isBlank()) {
            throw new AiAnalysisException("Le modèle Ollama '" + configuredModel + "' a renvoyé une réponse vide.");
        }

        return parseAiResponse(rawContent);
    }

    AiDishAnalysisResult parseAiResponse(String rawContent) {
        return NutritionAiSupport.parseAiResponse(objectMapper, rawContent);
    }

    public static double computeCalories(double carbsGrams, double lipidsGrams, double proteinsGrams) {
        return NutritionAiSupport.computeCalories(carbsGrams, lipidsGrams, proteinsGrams);
    }

    private static MimeType parseMimeType(String contentType) {
        try {
            return MimeTypeUtils.parseMimeType(contentType);
        } catch (Exception ex) {
            return MimeTypeUtils.IMAGE_JPEG;
        }
    }
}
