package fr.epita.thanos.itadaki.service;

import fr.epita.thanos.itadaki.dto.AiDishAnalysisResult;
import fr.epita.thanos.itadaki.exception.AiAnalysisException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.client.ChatClient;
import tools.jackson.databind.ObjectMapper;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class OllamaVisionNutritionAnalyzerTest {

    private OllamaVisionNutritionAnalyzer analyzer;

    @BeforeEach
    void setUp() {
        ChatClient.Builder builder = mock(ChatClient.Builder.class);
        ChatClient client = mock(ChatClient.class);
        when(builder.defaultSystem(org.mockito.ArgumentMatchers.anyString())).thenReturn(builder);
        when(builder.build()).thenReturn(client);
        analyzer = new OllamaVisionNutritionAnalyzer(builder, new ObjectMapper(), "gemma3:4b");
    }

    @Test
    void parseAiResponse_extractsJsonWrappedInMarkdownAndComputesCaloriesIfMissing() {
        String raw = """
                Voici l'analyse de votre assiette :
                ```json
                {
                  "dishName": "Poulet rôti et légumes",
                  "detectedIngredients": ["poulet", "brocolis", "patate douce"],
                  "carbohydratesGrams": 35.0,
                  "lipidsGrams": 14.0,
                  "proteinsGrams": 40.0,
                  "calories": 0,
                  "healthScore": 12,
                  "nutritionAdvice": "Très bel équilibre protéines/légumes."
                }
                ```
                """;

        AiDishAnalysisResult result = analyzer.parseAiResponse(raw);

        assertThat(result.dishName()).isEqualTo("Poulet rôti et légumes");
        assertThat(result.detectedIngredients()).containsExactly("poulet", "brocolis", "patate douce");
        assertThat(result.carbohydratesGrams()).isEqualTo(35.0);
        assertThat(result.lipidsGrams()).isEqualTo(14.0);
        assertThat(result.proteinsGrams()).isEqualTo(40.0);
        // 4*35 + 4*40 + 9*14 = 140 + 160 + 126 = 426.0
        assertThat(result.calories()).isEqualTo(426.0);
        assertThat(result.healthScore()).isEqualTo(10);
        assertThat(result.nutritionAdvice()).isEqualTo("Très bel équilibre protéines/légumes.");
    }

    @Test
    void parseAiResponse_throwsAiAnalysisExceptionWhenNotValidJson() {
        assertThatThrownBy(() -> analyzer.parseAiResponse("Désolé, je ne vois pas d'image."))
                .isInstanceOf(AiAnalysisException.class)
                .hasMessageContaining("JSON nutritionnel exploitable");
    }
}
