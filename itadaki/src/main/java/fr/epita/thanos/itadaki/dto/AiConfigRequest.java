package fr.epita.thanos.itadaki.dto;

import fr.epita.thanos.itadaki.domain.AiProvider;
import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "Configuration du fournisseur d'IA actif (Ollama local ou API Groq)")
public record AiConfigRequest(
        @Schema(description = "Fournisseur actif : OLLAMA ou GROQ", example = "GROQ")
        AiProvider provider,
        @Schema(description = "Identifiant du modèle Groq (défaut qwen/qwen3.8-27b)", example = "qwen/qwen3.8-27b")
        String groqModel
) {
}
