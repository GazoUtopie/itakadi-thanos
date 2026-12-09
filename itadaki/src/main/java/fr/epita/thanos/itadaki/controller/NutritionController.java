package fr.epita.thanos.itadaki.controller;

import fr.epita.thanos.itadaki.dto.DailyEvolutionPoint;
import fr.epita.thanos.itadaki.dto.DailyGoalDto;
import fr.epita.thanos.itadaki.dto.ErrorResponse;
import fr.epita.thanos.itadaki.dto.NutritionEvolutionResponse;
import fr.epita.thanos.itadaki.service.NutritionStatsService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/nutrition")
@RequiredArgsConstructor
@Tag(name = "Suivi Nutritionnel & Objectifs", description = "Évolution de la consommation, résumé du jour et objectifs quotidiens")
public class NutritionController {

    private final NutritionStatsService nutritionStatsService;

    @GetMapping("/evolution")
    @Operation(
            summary = "Obtenir l'évolution nutritionnelle sur N jours",
            description = "Agrège les calories, glucides, lipides, protéines et notes santé par jour sur la période demandée (1 à 90 jours)."
    )
    public NutritionEvolutionResponse getEvolution(
            @Parameter(description = "Nombre de jours à inclure (entre 1 et 90, défaut 7)")
            @RequestParam(value = "days", defaultValue = "7") int days
    ) {
        return nutritionStatsService.getEvolution(days);
    }

    @GetMapping("/today")
    @Operation(summary = "Obtenir le bilan nutritionnel de la journée en cours")
    public DailyEvolutionPoint getTodaySummary() {
        return nutritionStatsService.getTodaySummary();
    }

    @GetMapping("/goals")
    @Operation(summary = "Consulter les objectifs nutritionnels quotidiens")
    public DailyGoalDto getGoals() {
        return nutritionStatsService.getOrCreateGoals();
    }

    @PutMapping("/goals")
    @Operation(summary = "Mettre à jour les objectifs nutritionnels quotidiens")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Objectifs mis à jour"),
            @ApiResponse(responseCode = "400", description = "Objectifs invalides",
                    content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
    })
    public DailyGoalDto updateGoals(@Valid @RequestBody DailyGoalDto request) {
        return nutritionStatsService.updateGoals(request);
    }
}
