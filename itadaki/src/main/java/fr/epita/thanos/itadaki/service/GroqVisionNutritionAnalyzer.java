package fr.epita.thanos.itadaki.service;

import fr.epita.thanos.itadaki.domain.MealAnalysis;
import fr.epita.thanos.itadaki.dto.AiDishAnalysisResult;
import fr.epita.thanos.itadaki.exception.AiAnalysisException;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientResponseException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicReference;

@Slf4j
@Service
public class GroqVisionNutritionAnalyzer implements VisionNutritionAnalyzer {

    private final RestClient restClient;
    private final ObjectMapper objectMapper;
    private final String baseUrl;
    private final double temperature;
    private final AtomicReference<String> apiKeyRef;
    private final AtomicReference<String> modelRef;

    @Autowired
    public GroqVisionNutritionAnalyzer(
            ObjectMapper objectMapper,
            @Value("${itadaki.ai.groq.base-url:https://api.groq.com/openai/v1}") String baseUrl,
            @Value("${itadaki.ai.groq.api-key:}") String apiKey,
            @Value("${itadaki.ai.groq.model:qwen/qwen3.8-27b}") String model,
            @Value("${itadaki.ai.groq.temperature:0.2}") double temperature
    ) {
        this(RestClient.builder().baseUrl(baseUrl).build(), objectMapper, baseUrl, apiKey, model, temperature);
    }

    GroqVisionNutritionAnalyzer(
            RestClient restClient,
            ObjectMapper objectMapper,
            String baseUrl,
            String apiKey,
            String model,
            double temperature
    ) {
        this.restClient = restClient;
        this.objectMapper = objectMapper;
        this.baseUrl = baseUrl;
        this.temperature = temperature;
        this.apiKeyRef = new AtomicReference<>(apiKey != null ? apiKey.trim() : "");
        this.modelRef = new AtomicReference<>(model != null && !model.isBlank() ? model.trim() : "qwen/qwen3.8-27b");
    }

    @Override
    public AiDishAnalysisResult analyzePlate(byte[] imageBytes, String contentType) {
        return callGroqVision(imageBytes, contentType, NutritionAiSupport.buildAnalyzePrompt());
    }

    @Override
    public AiDishAnalysisResult reanalyzePlate(
            byte[] imageBytes,
            String contentType,
            MealAnalysis previousAnalysis,
            String userFeedback
    ) {
        return callGroqVision(
                imageBytes,
                contentType,
                NutritionAiSupport.buildReanalyzePrompt(previousAnalysis, userFeedback)
        );
    }

    @Override
    public String getConfiguredModelName() {
        return modelRef.get();
    }

    public String getBaseUrl() {
        return baseUrl;
    }

    public boolean isApiKeyConfigured() {
        String key = apiKeyRef.get();
        return key != null && !key.isBlank();
    }

    public void updateModel(String model) {
        if (model != null && !model.isBlank()) {
            modelRef.set(model.trim());
        }
    }

    private AiDishAnalysisResult callGroqVision(byte[] imageBytes, String contentType, String userPrompt) {
        String apiKey = apiKeyRef.get();
        if (apiKey == null || apiKey.isBlank()) {
            throw new AiAnalysisException(
                    "La clé API Groq n'est pas configurée. Renseignez 'itadaki.ai.groq.api-key' "
                            + "ou définissez GROQ_API_KEY dans le fichier .env puis redémarrez l'application."
            );
        }

        String model = modelRef.get();
        String mime = (contentType != null && !contentType.isBlank()) ? contentType : "image/jpeg";
        String dataUrl = "data:" + mime + ";base64," + Base64.getEncoder().encodeToString(imageBytes);

        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("model", model);
        payload.put("temperature", temperature);
        payload.put("messages", List.of(
                Map.of("role", "system", "content", NutritionAiSupport.SYSTEM_PROMPT),
                Map.of("role", "user", "content", List.of(
                        Map.of("type", "text", "text", userPrompt),
                        Map.of("type", "image_url", "image_url", Map.of("url", dataUrl))
                ))
        ));

        String responseBody;
        try {
            String jsonBody = objectMapper.writeValueAsString(payload);
            responseBody = restClient.post()
                    .uri("/chat/completions")
                    .header("Authorization", "Bearer " + apiKey)
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(jsonBody)
                    .retrieve()
                    .body(String.class);
        } catch (RestClientResponseException ex) {
            String detail = extractGroqErrorMessage(ex.getResponseBodyAsString(), ex.getMessage());
            log.error("Erreur HTTP Groq ({}): {}", ex.getStatusCode(), detail);
            throw new AiAnalysisException(
                    "Erreur de l'API Groq (modèle '" + model + "', HTTP " + ex.getStatusCode().value() + ") : " + detail,
                    ex
            );
        } catch (Exception ex) {
            log.error("Erreur lors de l'appel à l'API Groq ({}): {}", model, ex.getMessage(), ex);
            throw new AiAnalysisException(
                    "Impossible de joindre l'API Groq (modèle '" + model + "') : " + ex.getMessage(),
                    ex
            );
        }

        if (responseBody == null || responseBody.isBlank()) {
            throw new AiAnalysisException("L'API Groq a renvoyé une réponse vide.");
        }

        String content = extractAssistantContent(responseBody);
        if (content == null || content.isBlank()) {
            throw new AiAnalysisException("L'API Groq n'a retourné aucun contenu texte exploitable.");
        }

        return NutritionAiSupport.parseAiResponse(objectMapper, content);
    }

    private String extractAssistantContent(String responseBody) {
        try {
            JsonNode root = objectMapper.readTree(responseBody);
            JsonNode choices = root.path("choices");
            if (!choices.isArray() || choices.isEmpty()) {
                return null;
            }
            return choices.get(0).path("message").path("content").asString("");
        } catch (Exception ex) {
            throw new AiAnalysisException("Réponse JSON inattendue de l'API Groq.", ex);
        }
    }

    private String extractGroqErrorMessage(String body, String fallback) {
        if (body == null || body.isBlank()) {
            return fallback;
        }
        try {
            JsonNode root = objectMapper.readTree(body);
            String msg = root.path("error").path("message").asString("");
            return msg.isBlank() ? body : msg;
        } catch (Exception ignored) {
            return body;
        }
    }
}
