package fr.epita.thanos.itadaki.controller;

import fr.epita.thanos.itadaki.domain.AiProvider;
import fr.epita.thanos.itadaki.domain.MealType;
import fr.epita.thanos.itadaki.dto.ErrorResponse;
import fr.epita.thanos.itadaki.dto.ManualCorrectionRequest;
import fr.epita.thanos.itadaki.dto.MealResponse;
import fr.epita.thanos.itadaki.dto.ReanalyzeMealRequest;
import fr.epita.thanos.itadaki.service.MealService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.concurrent.TimeUnit;

@RestController
@RequestMapping("/api/meals")
@RequiredArgsConstructor
@Tag(name = "Repas & Analyses IA", description = "Téléversement de photos d'assiettes, analyse multimodale, ré-analyse guidée, correction manuelle et historique")
public class MealController {

    private final MealService mealService;

    @PostMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @Operation(
            summary = "Téléverser et analyser une photo d'assiette",
            description = "Envoie la photo d'un plat à l'IA multimodale (Ollama via Spring AI) pour identifier le plat, "
                    + "les ingrédients, les glucides, lipides, protéines, les calories et un conseil nutritionnel."
    )
    @ApiResponses({
            @ApiResponse(responseCode = "201", description = "Assiette analysée et enregistrée"),
            @ApiResponse(responseCode = "400", description = "Image absente ou format non supporté",
                    content = @Content(schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "502", description = "Erreur lors de l'appel au modèle IA Ollama",
                    content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
    })
    public ResponseEntity<MealResponse> uploadAndAnalyze(
            @Parameter(description = "Photo de l'assiette (JPEG, PNG, WEBP, GIF)", required = true)
            @RequestParam(value = "image", required = false) MultipartFile image,
            @Parameter(description = "Moment du repas (déduit automatiquement de l'heure si omis)")
            @RequestParam(value = "mealType", required = false) MealType mealType,
            @Parameter(description = "Date/heure de consommation au format ISO-8601 (ex: 2026-12-09T12:30:00)")
            @RequestParam(value = "consumedAt", required = false)
            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime consumedAt,
            @Parameter(description = "Notes personnelles optionnelles")
            @RequestParam(value = "notes", required = false) String notes,
            @Parameter(description = "Fournisseur IA à utiliser (OLLAMA ou GROQ). Par défaut : fournisseur actif configuré.")
            @RequestParam(value = "provider", required = false) AiProvider provider
    ) {
        MealResponse response = mealService.uploadAndAnalyze(image, mealType, consumedAt, notes, provider);
        return ResponseEntity.status(HttpStatus.CREATED).body(response);
    }

    @GetMapping
    @Operation(
            summary = "Consulter l'historique des repas et analyses",
            description = "Retourne la liste des photos téléversées triées de la plus récente à la plus ancienne, "
                    + "avec leur analyse active et l'historique complet des tentatives."
    )
    public List<MealResponse> getMeals(
            @Parameter(description = "Date de début incluse (YYYY-MM-DD)")
            @RequestParam(value = "from", required = false)
            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @Parameter(description = "Date de fin incluse (YYYY-MM-DD)")
            @RequestParam(value = "to", required = false)
            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
            @Parameter(description = "Filtrer par type de repas")
            @RequestParam(value = "mealType", required = false) MealType mealType
    ) {
        return mealService.getMeals(from, to, mealType);
    }

    @GetMapping("/{id}")
    @Operation(summary = "Obtenir le détail d'un repas et toutes ses analyses")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Repas trouvé"),
            @ApiResponse(responseCode = "404", description = "Repas introuvable",
                    content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
    })
    public MealResponse getMealById(@PathVariable Long id) {
        return mealService.getMealById(id);
    }

    @GetMapping("/{id}/image")
    @Operation(summary = "Télécharger la photo d'un repas")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Image retournée"),
            @ApiResponse(responseCode = "404", description = "Repas introuvable",
                    content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
    })
    public ResponseEntity<byte[]> getMealImage(@PathVariable Long id) {
        MealService.MealImageData imageData = mealService.getMealImage(id);
        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType(imageData.contentType()))
                .cacheControl(CacheControl.maxAge(1, TimeUnit.HOURS))
                .body(imageData.bytes());
    }

    @PostMapping("/{id}/reanalyze")
    @Operation(
            summary = "Relancer une analyse IA avec les indications de l'utilisateur",
            description = "Si l'IA s'est trompée, l'utilisateur décrit le contenu réel de l'assiette "
                    + "et obtient une nouvelle estimation conservée dans l'historique des analyses."
    )
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Nouvelle analyse enregistrée"),
            @ApiResponse(responseCode = "400", description = "Indications invalides",
                    content = @Content(schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "404", description = "Repas introuvable",
                    content = @Content(schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "502", description = "Erreur lors de l'appel à Ollama",
                    content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
    })
    public MealResponse reanalyzeWithFeedback(
            @PathVariable Long id,
            @Valid @RequestBody ReanalyzeMealRequest request,
            @Parameter(description = "Fournisseur IA optionnel (OLLAMA ou GROQ)")
            @RequestParam(value = "provider", required = false) AiProvider provider
    ) {
        return mealService.reanalyzeWithFeedback(id, request, provider);
    }

    @PutMapping("/{id}/correction")
    @Operation(
            summary = "Corriger manuellement l'estimation nutritionnelle",
            description = "Permet à l'utilisateur d'ajuster directement le nom du plat, les ingrédients, "
                    + "les macros (glucides, lipides, protéines) et les calories."
    )
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Correction manuelle enregistrée"),
            @ApiResponse(responseCode = "400", description = "Valeurs nutritionnelles invalides",
                    content = @Content(schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "404", description = "Repas introuvable",
                    content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
    })
    public MealResponse applyManualCorrection(
            @PathVariable Long id,
            @Valid @RequestBody ManualCorrectionRequest request
    ) {
        return mealService.applyManualCorrection(id, request);
    }

    @DeleteMapping("/{id}")
    @Operation(summary = "Supprimer un repas de l'historique")
    @ApiResponses({
            @ApiResponse(responseCode = "204", description = "Repas supprimé"),
            @ApiResponse(responseCode = "404", description = "Repas introuvable",
                    content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
    })
    public ResponseEntity<Void> deleteMeal(@PathVariable Long id) {
        mealService.deleteMeal(id);
        return ResponseEntity.noContent().build();
    }
}
