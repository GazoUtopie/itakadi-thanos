package fr.epita.thanos.itadaki.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.PositiveOrZero;

@Schema(description = "Correction manuelle des valeurs nutritionnelles d'un plat")
public record ManualCorrectionRequest(
        @NotBlank(message = "Le nom du plat est obligatoire.")
        @Schema(example = "Bowl saumon, avocat et riz complet")
        String dishName,

        @Schema(example = "Saumon grillé, avocat, riz complet, edamame, sésame")
        String ingredients,

        @PositiveOrZero(message = "Les glucides doivent être positifs ou nuls.")
        @Schema(example = "55.0")
        double carbohydratesGrams,

        @PositiveOrZero(message = "Les lipides doivent être positifs ou nuls.")
        @Schema(example = "22.0")
        double lipidsGrams,

        @PositiveOrZero(message = "Les protéines doivent être positives ou nulles.")
        @Schema(example = "34.0")
        double proteinsGrams,

        @PositiveOrZero(message = "Les calories doivent être positives ou nulles.")
        @Schema(description = "Optionnel : si absent ou null, calculé automatiquement (4*glucides + 4*protéines + 9*lipides)",
                example = "554.0")
        Double calories,

        @Min(1)
        @Max(10)
        @Schema(example = "8")
        Integer healthScore,

        @Schema(example = "Bon équilibre oméga-3 / glucides complexes.")
        String nutritionAdvice,

        @Schema(example = "Ajustement manuel de la portion de riz.")
        String userFeedback
) {
}
