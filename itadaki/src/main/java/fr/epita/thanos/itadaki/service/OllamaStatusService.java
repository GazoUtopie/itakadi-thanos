package fr.epita.thanos.itadaki.service;

import fr.epita.thanos.itadaki.domain.AiProvider;
import fr.epita.thanos.itadaki.dto.AiConfigRequest;
import fr.epita.thanos.itadaki.dto.AiStatusResponse;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import java.util.ArrayList;
import java.util.List;

@Slf4j
@Service
public class OllamaStatusService {

    private final RestClient restClient;
    private final ObjectMapper objectMapper;
    private final String baseUrl;
    private final String configuredModel;
    private final RoutingVisionNutritionAnalyzer routingAnalyzer;
    private final GroqVisionNutritionAnalyzer groqAnalyzer;

    public OllamaStatusService(
            ObjectMapper objectMapper,
            RoutingVisionNutritionAnalyzer routingAnalyzer,
            GroqVisionNutritionAnalyzer groqAnalyzer,
            @Value("${spring.ai.ollama.base-url:http://localhost:11434}") String baseUrl,
            @Value("${spring.ai.ollama.chat.model:gemma3:4b}") String configuredModel
    ) {
        this.restClient = RestClient.builder().baseUrl(baseUrl).build();
        this.objectMapper = objectMapper;
        this.routingAnalyzer = routingAnalyzer;
        this.groqAnalyzer = groqAnalyzer;
        this.baseUrl = baseUrl;
        this.configuredModel = configuredModel;
    }

    public AiStatusResponse checkStatus() {
        AiProvider activeProvider = routingAnalyzer.getActiveProvider();
        boolean groqConfigured = groqAnalyzer.isApiKeyConfigured();
        String groqModel = groqAnalyzer.getConfiguredModelName();
        String groqBaseUrl = groqAnalyzer.getBaseUrl();
        String groqMessage = groqConfigured
                ? "Clé API Groq configurée (modèle " + groqModel + ")."
                : "Clé API Groq absente : renseignez GROQ_API_KEY dans le fichier .env puis redémarrez l'application.";

        try {
            String body = restClient.get()
                    .uri("/api/tags")
                    .retrieve()
                    .body(String.class);

            List<String> models = new ArrayList<>();
            if (body != null && !body.isBlank()) {
                JsonNode root = objectMapper.readTree(body);
                JsonNode modelsNode = root.get("models");
                if (modelsNode != null && modelsNode.isArray()) {
                    for (JsonNode modelNode : modelsNode) {
                        String name = modelNode.path("name").asString("");
                        if (!name.isBlank()) {
                            models.add(name);
                        }
                    }
                }
            }

            boolean available = models.stream().anyMatch(m ->
                    m.equalsIgnoreCase(configuredModel)
                            || m.equalsIgnoreCase(configuredModel + ":latest")
                            || (!configuredModel.contains(":") && m.startsWith(configuredModel + ":")));

            String message = available
                    ? "Ollama est connecté et le modèle multimodal '" + configuredModel + "' est prêt."
                    : "Ollama est connecté, mais le modèle configuré '" + configuredModel
                    + "' n'est pas installé localement. Exécutez : ollama pull " + configuredModel;

            return new AiStatusResponse(
                    activeProvider,
                    true,
                    baseUrl,
                    configuredModel,
                    available,
                    models,
                    message,
                    groqBaseUrl,
                    groqModel,
                    groqConfigured,
                    groqMessage
            );
        } catch (Exception ex) {
            log.debug("Ollama indisponible sur {}: {}", baseUrl, ex.getMessage());
            return new AiStatusResponse(
                    activeProvider,
                    false,
                    baseUrl,
                    configuredModel,
                    false,
                    List.of(),
                    "Ollama n'est pas joignable sur " + baseUrl + ". Démarrez Ollama (`ollama serve`).",
                    groqBaseUrl,
                    groqModel,
                    groqConfigured,
                    groqMessage
            );
        }
    }

    public AiStatusResponse updateConfig(AiConfigRequest request) {
        if (request.provider() != null) {
            routingAnalyzer.setActiveProvider(request.provider());
        }
        if (request.groqModel() != null && !request.groqModel().isBlank()) {
            groqAnalyzer.updateModel(request.groqModel());
        }
        return checkStatus();
    }
}
