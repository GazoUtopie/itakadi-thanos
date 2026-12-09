package fr.epita.thanos.itadaki.dto;

import fr.epita.thanos.itadaki.domain.MealEntry;
import fr.epita.thanos.itadaki.domain.MealType;
import io.swagger.v3.oas.annotations.media.Schema;

import java.time.LocalDateTime;
import java.util.List;

@Schema(description = "Repas téléversé avec son analyse active et l'historique complet de toutes les analyses")
public record MealResponse(
        Long id,
        String imageUrl,
        String originalFilename,
        String imageContentType,
        MealType mealType,
        String mealTypeLabel,
        LocalDateTime consumedAt,
        String notes,
        MealAnalysisDto currentAnalysis,
        List<MealAnalysisDto> analyses
) {
    public static MealResponse from(MealEntry entry) {
        List<MealAnalysisDto> analysisDtos = entry.getAnalyses().stream()
                .map(MealAnalysisDto::from)
                .toList();
        MealAnalysisDto current = entry.getCurrentAnalysis()
                .map(MealAnalysisDto::from)
                .orElse(null);

        return new MealResponse(
                entry.getId(),
                "/api/meals/" + entry.getId() + "/image",
                entry.getOriginalFilename(),
                entry.getImageContentType(),
                entry.getMealType(),
                entry.getMealType().getLabelFr(),
                entry.getConsumedAt(),
                entry.getNotes(),
                current,
                analysisDtos
        );
    }
}
