package fr.epita.thanos.itadaki.dto;

import fr.epita.thanos.itadaki.domain.DailyNutritionGoal;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Positive;

import java.time.LocalDateTime;

@Schema(description = "Objectifs nutritionnels quotidiens de l'utilisateur")
public record DailyGoalDto(
        @Positive(message = "L'objectif calorique doit être strictement positif.")
        double targetCalories,
        @Positive(message = "L'objectif glucides doit être strictement positif.")
        double targetCarbsGrams,
        @Positive(message = "L'objectif lipides doit être strictement positif.")
        double targetLipidsGrams,
        @Positive(message = "L'objectif protéines doit être strictement positif.")
        double targetProteinsGrams,
        LocalDateTime updatedAt
) {
    public static DailyGoalDto from(DailyNutritionGoal goal) {
        return new DailyGoalDto(
                goal.getTargetCalories(),
                goal.getTargetCarbsGrams(),
                goal.getTargetLipidsGrams(),
                goal.getTargetProteinsGrams(),
                goal.getUpdatedAt()
        );
    }
}
