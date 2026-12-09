package fr.epita.thanos.itadaki.service;

import fr.epita.thanos.itadaki.domain.MealAnalysis;
import fr.epita.thanos.itadaki.dto.AiDishAnalysisResult;
import fr.epita.thanos.itadaki.exception.AiAnalysisException;
import lombok.extern.slf4j.Slf4j;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

@Slf4j
public final class NutritionAiSupport {

    public static final String SYSTEM_PROMPT = """
            Tu es Itadaki, un assistant expert en nutrition et diététique qui analyse des photos d'assiettes.
            À partir de la photo fournie, identifie précisément le plat, ses ingrédients visibles, et estime :
            - les glucides (en grammes)
            - les lipides (en grammes)
            - les protéines (en grammes)
            - les calories totales (en kcal, cohérentes avec 4*glucides + 4*protéines + 9*lipides)
            - une note d'équilibre nutritionnel sur 10 (entier de 1 à 10)
            - un conseil nutritionnel court, bienveillant et pratique en français.

            Réponds EXCLUSIVEMENT avec un objet JSON valide sans texte autour ni balises markdown, respectant exactement ce schéma :
            {
              "dishName": "Nom du plat en français",
              "detectedIngredients": ["ingrédient 1", "ingrédient 2"],
              "carbohydratesGrams": 45.0,
              "lipidsGrams": 18.0,
              "proteinsGrams": 28.0,
              "calories": 454.0,
              "healthScore": 7,
              "nutritionAdvice": "Conseil nutritionnel en français."
            }
            """;

    private static final Pattern THINK_BLOCK_PATTERN = Pattern.compile("<think>[\\s\\S]*?</think>", Pattern.CASE_INSENSITIVE);
    private static final Pattern JSON_BLOCK_PATTERN = Pattern.compile("\\{[\\s\\S]*}");

    private NutritionAiSupport() {
    }

    public static String buildAnalyzePrompt() {
        return """
                Analyse cette photo d'assiette et retourne uniquement le JSON demandé avec le nom du plat,
                les ingrédients détectés, les glucides, lipides, protéines, calories, la note santé (1-10) et le conseil.
                """;
    }

    public static String buildReanalyzePrompt(MealAnalysis previousAnalysis, String userFeedback) {
        return """
                Ta précédente analyse de cette photo était incorrecte ou imprécise.
                Voici ce que tu avais proposé :
                - Plat identifié : %s
                - Ingrédients : %s
                - Glucides : %.1fg, Lipides : %.1fg, Protéines : %.1fg, Calories : %.1f kcal

                L'utilisateur te donne les indications suivantes pour corriger ton analyse :
                "%s"

                Réanalyse attentivement la photo en tenant compte de ces précisions et retourne uniquement
                le JSON mis à jour avec les nouvelles estimations nutritionnelles.
                """.formatted(
                previousAnalysis.getDishName(),
                previousAnalysis.getIngredients() != null ? previousAnalysis.getIngredients() : "non précisés",
                previousAnalysis.getCarbohydratesGrams(),
                previousAnalysis.getLipidsGrams(),
                previousAnalysis.getProteinsGrams(),
                previousAnalysis.getCalories(),
                userFeedback
        );
    }

    public static AiDishAnalysisResult parseAiResponse(ObjectMapper objectMapper, String rawContent) {
        String jsonCandidate = extractJsonObject(rawContent);
        try {
            JsonNode root = objectMapper.readTree(jsonCandidate);

            String dishName = textOrDefault(root, "dishName", "Plat non identifié");
            List<String> ingredients = extractIngredients(root.get("detectedIngredients"));
            double carbs = Math.max(0.0, numberOrZero(root, "carbohydratesGrams"));
            double lipids = Math.max(0.0, numberOrZero(root, "lipidsGrams"));
            double proteins = Math.max(0.0, numberOrZero(root, "proteinsGrams"));
            double calories = Math.max(0.0, numberOrZero(root, "calories"));

            if (calories <= 0.0 && (carbs > 0.0 || lipids > 0.0 || proteins > 0.0)) {
                calories = computeCalories(carbs, lipids, proteins);
            }

            Integer healthScore = null;
            if (root.hasNonNull("healthScore") && root.get("healthScore").isNumber()) {
                int score = root.get("healthScore").asInt();
                healthScore = Math.max(1, Math.min(10, score));
            }

            String advice = textOrDefault(root, "nutritionAdvice",
                    "Privilégiez des portions équilibrées avec des légumes et une bonne hydratation.");

            return new AiDishAnalysisResult(
                    dishName,
                    ingredients,
                    round1(carbs),
                    round1(lipids),
                    round1(proteins),
                    round1(calories),
                    healthScore,
                    advice,
                    truncate(rawContent, 3900)
            );
        } catch (Exception ex) {
            log.warn("Impossible de parser le JSON renvoyé par l'IA: {}", rawContent, ex);
            throw new AiAnalysisException(
                    "Le modèle IA n'a pas renvoyé un JSON nutritionnel exploitable. Réponse brute : "
                            + truncate(rawContent, 300),
                    ex
            );
        }
    }

    public static double computeCalories(double carbsGrams, double lipidsGrams, double proteinsGrams) {
        return round1((carbsGrams * 4.0) + (proteinsGrams * 4.0) + (lipidsGrams * 9.0));
    }

    private static String extractJsonObject(String raw) {
        String withoutThink = THINK_BLOCK_PATTERN.matcher(raw).replaceAll("").trim();
        Matcher matcher = JSON_BLOCK_PATTERN.matcher(withoutThink);
        if (matcher.find()) {
            return matcher.group();
        }
        return withoutThink;
    }

    private static List<String> extractIngredients(JsonNode node) {
        List<String> list = new ArrayList<>();
        if (node == null || node.isNull()) {
            return list;
        }
        if (node.isArray()) {
            for (JsonNode item : node) {
                String value = item.asString("").trim();
                if (!value.isEmpty()) {
                    list.add(value);
                }
            }
        } else if (node.isString()) {
            for (String part : node.asString("").split(",")) {
                String trimmed = part.trim();
                if (!trimmed.isEmpty()) {
                    list.add(trimmed);
                }
            }
        }
        return list;
    }

    private static String textOrDefault(JsonNode root, String field, String fallback) {
        JsonNode node = root.get(field);
        if (node == null || node.isNull()) {
            return fallback;
        }
        String text = node.asString("").trim();
        return text.isEmpty() ? fallback : text;
    }

    private static double numberOrZero(JsonNode root, String field) {
        JsonNode node = root.get(field);
        if (node == null || node.isNull()) {
            return 0.0;
        }
        if (node.isNumber()) {
            return node.asDouble();
        }
        if (node.isString()) {
            String cleaned = node.asString("").replaceAll("[^0-9.,-]", "").replace(',', '.');
            if (!cleaned.isEmpty()) {
                try {
                    return Double.parseDouble(cleaned);
                } catch (NumberFormatException ignored) {
                    return 0.0;
                }
            }
        }
        return 0.0;
    }

    private static double round1(double value) {
        return Math.round(value * 10.0) / 10.0;
    }

    private static String truncate(String text, int maxLen) {
        if (text == null || text.length() <= maxLen) {
            return text;
        }
        return text.substring(0, maxLen);
    }
}
