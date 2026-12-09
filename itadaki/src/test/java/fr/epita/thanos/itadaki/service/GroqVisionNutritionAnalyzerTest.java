package fr.epita.thanos.itadaki.service;

import fr.epita.thanos.itadaki.dto.AiDishAnalysisResult;
import fr.epita.thanos.itadaki.exception.AiAnalysisException;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;
import tools.jackson.databind.ObjectMapper;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withUnauthorizedRequest;

class GroqVisionNutritionAnalyzerTest {

    private final ObjectMapper objectMapper = new ObjectMapper();

    @Test
    void analyzePlate_throwsWhenApiKeyMissing() {
        GroqVisionNutritionAnalyzer analyzer = new GroqVisionNutritionAnalyzer(
                objectMapper,
                "https://api.groq.com/openai/v1",
                "",
                "qwen/qwen3.8-27b",
                0.2
        );

        assertThatThrownBy(() -> analyzer.analyzePlate(new byte[]{1, 2, 3}, "image/jpeg"))
                .isInstanceOf(AiAnalysisException.class)
                .hasMessageContaining("clé API Groq");
    }

    @Test
    void analyzePlate_callsGroqChatCompletionsAndStripsQwenThinkBlock() {
        RestClient.Builder builder = RestClient.builder().baseUrl("https://api.groq.com/openai/v1");
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        GroqVisionNutritionAnalyzer analyzer = new GroqVisionNutritionAnalyzer(
                builder.build(),
                objectMapper,
                "https://api.groq.com/openai/v1",
                "gsk_test_secret",
                "qwen/qwen3.8-27b",
                0.2
        );

        String groqResponse = """
                {
                  "choices": [
                    {
                      "message": {
                        "content": "<think>Analyse de l'image...</think>{\\"dishName\\":\\"Ramen au porc\\",\\"detectedIngredients\\":[\\"nouilles\\",\\"porc\\",\\"oeuf\\"],\\"carbohydratesGrams\\":62,\\"lipidsGrams\\":21,\\"proteinsGrams\\":29,\\"calories\\":553,\\"healthScore\\":6,\\"nutritionAdvice\\":\\"Modérez le bouillon salé.\\"}"
                      }
                    }
                  ]
                }
                """;

        server.expect(requestTo("https://api.groq.com/openai/v1/chat/completions"))
                .andExpect(method(HttpMethod.POST))
                .andExpect(header("Authorization", "Bearer gsk_test_secret"))
                .andExpect(org.springframework.test.web.client.match.MockRestRequestMatchers.content()
                        .string(containsString("qwen/qwen3.8-27b")))
                .andRespond(withSuccess(groqResponse, MediaType.APPLICATION_JSON));

        AiDishAnalysisResult result = analyzer.analyzePlate(new byte[]{1, 2, 3}, "image/png");

        server.verify();
        assertThat(result.dishName()).isEqualTo("Ramen au porc");
        assertThat(result.calories()).isEqualTo(553.0);
        assertThat(result.detectedIngredients()).containsExactly("nouilles", "porc", "oeuf");
    }

    @Test
    void analyzePlate_propagatesGroqHttpErrorAsAiAnalysisException() {
        RestClient.Builder builder = RestClient.builder().baseUrl("https://api.groq.com/openai/v1");
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        GroqVisionNutritionAnalyzer analyzer = new GroqVisionNutritionAnalyzer(
                builder.build(),
                objectMapper,
                "https://api.groq.com/openai/v1",
                "gsk_invalid",
                "qwen/qwen3.8-27b",
                0.2
        );

        server.expect(requestTo("https://api.groq.com/openai/v1/chat/completions"))
                .andRespond(withUnauthorizedRequest().body("{\"error\":{\"message\":\"Invalid API Key\"}}")
                        .contentType(MediaType.APPLICATION_JSON));

        assertThatThrownBy(() -> analyzer.analyzePlate(new byte[]{1, 2, 3}, "image/jpeg"))
                .isInstanceOf(AiAnalysisException.class)
                .hasMessageContaining("Invalid API Key");
    }
}
