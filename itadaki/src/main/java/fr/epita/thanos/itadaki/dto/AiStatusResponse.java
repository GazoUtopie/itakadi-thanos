package fr.epita.thanos.itadaki.dto;

import fr.epita.thanos.itadaki.domain.AiProvider;

import java.util.List;

public record AiStatusResponse(
        AiProvider activeProvider,
        boolean ollamaReachable,
        String baseUrl,
        String configuredModel,
        boolean configuredModelAvailable,
        List<String> installedModels,
        String message,
        String groqBaseUrl,
        String groqModel,
        boolean groqApiKeyConfigured,
        String groqMessage
) {
    public AiStatusResponse(
            boolean ollamaReachable,
            String baseUrl,
            String configuredModel,
            boolean configuredModelAvailable,
            List<String> installedModels,
            String message
    ) {
        this(
                AiProvider.OLLAMA,
                ollamaReachable,
                baseUrl,
                configuredModel,
                configuredModelAvailable,
                installedModels,
                message,
                "https://api.groq.com/openai/v1",
                "qwen/qwen3.8-27b",
                false,
                "Clé API Groq non configurée."
        );
    }
}
