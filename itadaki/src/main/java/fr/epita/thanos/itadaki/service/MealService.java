package fr.epita.thanos.itadaki.service;

import fr.epita.thanos.itadaki.domain.AiProvider;
import fr.epita.thanos.itadaki.domain.AnalysisSource;
import fr.epita.thanos.itadaki.domain.MealAnalysis;
import fr.epita.thanos.itadaki.domain.MealEntry;
import fr.epita.thanos.itadaki.domain.MealType;
import fr.epita.thanos.itadaki.dto.AiDishAnalysisResult;
import fr.epita.thanos.itadaki.dto.ManualCorrectionRequest;
import fr.epita.thanos.itadaki.dto.MealResponse;
import fr.epita.thanos.itadaki.dto.ReanalyzeMealRequest;
import fr.epita.thanos.itadaki.exception.InvalidImageException;
import fr.epita.thanos.itadaki.exception.ResourceNotFoundException;
import fr.epita.thanos.itadaki.repository.MealEntryRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.List;
import java.util.Locale;
import java.util.Set;

@Service
@RequiredArgsConstructor
public class MealService {

    private static final Set<String> ALLOWED_MIME_TYPES = Set.of(
            "image/jpeg", "image/jpg", "image/png", "image/webp", "image/gif"
    );

    private final MealEntryRepository mealEntryRepository;
    private final VisionNutritionAnalyzer visionNutritionAnalyzer;

    @Transactional
    public MealResponse uploadAndAnalyze(
            MultipartFile image,
            MealType mealType,
            LocalDateTime consumedAt,
            String notes
    ) {
        return uploadAndAnalyze(image, mealType, consumedAt, notes, null);
    }

    @Transactional
    public MealResponse uploadAndAnalyze(
            MultipartFile image,
            MealType mealType,
            LocalDateTime consumedAt,
            String notes,
            AiProvider provider
    ) {
        if (image == null || image.isEmpty()) {
            throw new InvalidImageException("Veuillez sélectionner une photo d'assiette à analyser.");
        }

        String contentType = resolveImageContentType(image);
        byte[] imageBytes;
        try {
            imageBytes = image.getBytes();
        } catch (IOException ex) {
            throw new InvalidImageException("Impossible de lire le fichier image envoyé.");
        }

        AiDishAnalysisResult aiResult = visionNutritionAnalyzer.analyzePlate(imageBytes, contentType, provider);

        LocalDateTime effectiveConsumedAt = consumedAt != null ? consumedAt : LocalDateTime.now();
        MealType effectiveMealType = mealType != null ? mealType : inferMealType(effectiveConsumedAt.toLocalTime());

        MealEntry entry = new MealEntry();
        entry.setImageData(imageBytes);
        entry.setImageContentType(contentType);
        entry.setOriginalFilename(image.getOriginalFilename());
        entry.setMealType(effectiveMealType);
        entry.setConsumedAt(effectiveConsumedAt);
        entry.setNotes(notes != null && !notes.isBlank() ? notes.trim() : null);

        MealAnalysis initialAnalysis = buildAiAnalysis(
                1,
                AnalysisSource.AI_INITIAL,
                aiResult,
                null,
                visionNutritionAnalyzer.getConfiguredModelName(provider)
        );
        entry.addAnalysis(initialAnalysis);

        MealEntry saved = mealEntryRepository.save(entry);
        return MealResponse.from(saved);
    }

    @Transactional
    public MealResponse reanalyzeWithFeedback(Long mealId, ReanalyzeMealRequest request) {
        return reanalyzeWithFeedback(mealId, request, request.provider());
    }

    @Transactional
    public MealResponse reanalyzeWithFeedback(Long mealId, ReanalyzeMealRequest request, AiProvider providerOverride) {
        MealEntry entry = findMealOrThrow(mealId);
        MealAnalysis previous = entry.getCurrentAnalysis()
                .orElseThrow(() -> new ResourceNotFoundException("Aucune analyse précédente trouvée pour ce repas."));

        AiProvider effectiveProvider = providerOverride != null ? providerOverride : request.provider();
        AiDishAnalysisResult aiResult = visionNutritionAnalyzer.reanalyzePlate(
                entry.getImageData(),
                entry.getImageContentType(),
                previous,
                request.feedback().trim(),
                effectiveProvider
        );

        MealAnalysis reanalysis = buildAiAnalysis(
                entry.nextAttemptNumber(),
                AnalysisSource.AI_REANALYSIS,
                aiResult,
                request.feedback().trim(),
                visionNutritionAnalyzer.getConfiguredModelName(effectiveProvider)
        );
        entry.addAnalysis(reanalysis);

        MealEntry saved = mealEntryRepository.save(entry);
        return MealResponse.from(saved);
    }

    @Transactional
    public MealResponse applyManualCorrection(Long mealId, ManualCorrectionRequest request) {
        MealEntry entry = findMealOrThrow(mealId);

        double effectiveCalories = request.calories() != null
                ? round1(request.calories())
                : OllamaVisionNutritionAnalyzer.computeCalories(
                request.carbohydratesGrams(),
                request.lipidsGrams(),
                request.proteinsGrams()
        );

        MealAnalysis correction = new MealAnalysis();
        correction.setAttemptNumber(entry.nextAttemptNumber());
        correction.setSource(AnalysisSource.MANUAL_CORRECTION);
        correction.setDishName(request.dishName().trim());
        correction.setIngredients(request.ingredients() != null ? request.ingredients().trim() : null);
        correction.setCarbohydratesGrams(round1(request.carbohydratesGrams()));
        correction.setLipidsGrams(round1(request.lipidsGrams()));
        correction.setProteinsGrams(round1(request.proteinsGrams()));
        correction.setCalories(effectiveCalories);
        correction.setHealthScore(request.healthScore());
        correction.setNutritionAdvice(request.nutritionAdvice() != null && !request.nutritionAdvice().isBlank()
                ? request.nutritionAdvice().trim()
                : "Valeurs ajustées manuellement par l'utilisateur.");
        correction.setUserFeedback(request.userFeedback() != null && !request.userFeedback().isBlank()
                ? request.userFeedback().trim()
                : "Correction manuelle des macros / calories");
        correction.setModelName("manual");
        correction.setCreatedAt(LocalDateTime.now());

        entry.addAnalysis(correction);
        MealEntry saved = mealEntryRepository.save(entry);
        return MealResponse.from(saved);
    }

    @Transactional(readOnly = true)
    public List<MealResponse> getMeals(LocalDate from, LocalDate to, MealType mealType) {
        LocalDateTime fromDateTime = from != null ? from.atStartOfDay() : null;
        LocalDateTime toDateExclusive = to != null ? to.plusDays(1).atStartOfDay() : null;
        return mealEntryRepository.findFilteredWithAnalyses(fromDateTime, toDateExclusive, mealType)
                .stream()
                .map(MealResponse::from)
                .toList();
    }

    @Transactional(readOnly = true)
    public MealResponse getMealById(Long id) {
        return MealResponse.from(findMealOrThrow(id));
    }

    @Transactional(readOnly = true)
    public MealImageData getMealImage(Long id) {
        MealEntry entry = mealEntryRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Repas introuvable avec l'id " + id));
        return new MealImageData(entry.getImageData(), entry.getImageContentType());
    }

    @Transactional
    public void deleteMeal(Long id) {
        if (!mealEntryRepository.existsById(id)) {
            throw new ResourceNotFoundException("Repas introuvable avec l'id " + id);
        }
        mealEntryRepository.deleteById(id);
    }

    private MealEntry findMealOrThrow(Long id) {
        return mealEntryRepository.findWithAnalysesById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Repas introuvable avec l'id " + id));
    }

    private MealAnalysis buildAiAnalysis(
            int attemptNumber,
            AnalysisSource source,
            AiDishAnalysisResult aiResult,
            String userFeedback,
            String modelName
    ) {
        MealAnalysis analysis = new MealAnalysis();
        analysis.setAttemptNumber(attemptNumber);
        analysis.setSource(source);
        analysis.setDishName(aiResult.dishName());
        analysis.setIngredients(aiResult.detectedIngredients() != null && !aiResult.detectedIngredients().isEmpty()
                ? String.join(", ", aiResult.detectedIngredients())
                : null);
        analysis.setCarbohydratesGrams(aiResult.carbohydratesGrams());
        analysis.setLipidsGrams(aiResult.lipidsGrams());
        analysis.setProteinsGrams(aiResult.proteinsGrams());
        analysis.setCalories(aiResult.calories());
        analysis.setHealthScore(aiResult.healthScore());
        analysis.setNutritionAdvice(aiResult.nutritionAdvice());
        analysis.setUserFeedback(userFeedback);
        analysis.setModelName(modelName);
        analysis.setRawAiResponse(aiResult.rawResponse());
        analysis.setCreatedAt(LocalDateTime.now());
        return analysis;
    }

    private String resolveImageContentType(MultipartFile image) {
        String rawType = image.getContentType();
        if (rawType != null) {
            String normalized = rawType.toLowerCase(Locale.ROOT).trim();
            if (normalized.equals("image/jpg")) {
                return "image/jpeg";
            }
            if (ALLOWED_MIME_TYPES.contains(normalized)) {
                return normalized;
            }
        }
        String filename = image.getOriginalFilename();
        if (filename != null) {
            String lower = filename.toLowerCase(Locale.ROOT);
            if (lower.endsWith(".jpg") || lower.endsWith(".jpeg")) {
                return "image/jpeg";
            }
            if (lower.endsWith(".png")) {
                return "image/png";
            }
            if (lower.endsWith(".webp")) {
                return "image/webp";
            }
            if (lower.endsWith(".gif")) {
                return "image/gif";
            }
        }
        throw new InvalidImageException(
                "Format d'image non supporté (" + rawType + "). Formats acceptés : JPEG, PNG, WEBP, GIF.");
    }

    private static MealType inferMealType(LocalTime time) {
        int hour = time.getHour();
        if (hour >= 5 && hour < 11) {
            return MealType.BREAKFAST;
        }
        if (hour >= 11 && hour < 15) {
            return MealType.LUNCH;
        }
        if (hour >= 18 && hour <= 22) {
            return MealType.DINNER;
        }
        return MealType.SNACK;
    }

    private static double round1(double value) {
        return Math.round(value * 10.0) / 10.0;
    }

    public record MealImageData(byte[] bytes, String contentType) {
    }
}
