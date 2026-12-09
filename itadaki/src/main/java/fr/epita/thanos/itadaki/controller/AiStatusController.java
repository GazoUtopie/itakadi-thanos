package fr.epita.thanos.itadaki.controller;

import fr.epita.thanos.itadaki.dto.AiConfigRequest;
import fr.epita.thanos.itadaki.dto.AiStatusResponse;
import fr.epita.thanos.itadaki.service.OllamaStatusService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/ai")
@RequiredArgsConstructor
@Tag(name = "Statut & Configuration IA (Ollama / Groq)", description = "Vérification d'Ollama, choix du fournisseur IA (local ou API Groq) et configuration")
public class AiStatusController {

    private final OllamaStatusService ollamaStatusService;

    @GetMapping("/status")
    @Operation(summary = "Vérifier l'état d'Ollama, de Groq et le fournisseur IA actif")
    public AiStatusResponse getAiStatus() {
        return ollamaStatusService.checkStatus();
    }

    @PutMapping("/config")
    @Operation(
            summary = "Changer le fournisseur IA actif",
            description = "Permet de basculer entre OLLAMA (local) et GROQ (API cloud). La clé Groq se configure dans .env."
    )
    public AiStatusResponse updateAiConfig(@RequestBody AiConfigRequest request) {
        return ollamaStatusService.updateConfig(request);
    }
}
