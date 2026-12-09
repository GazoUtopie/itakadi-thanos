package fr.epita.thanos.itadaki;

import fr.epita.thanos.itadaki.domain.AiProvider;
import fr.epita.thanos.itadaki.domain.AnalysisSource;
import fr.epita.thanos.itadaki.domain.MealType;
import fr.epita.thanos.itadaki.dto.AiConfigRequest;
import fr.epita.thanos.itadaki.dto.AiDishAnalysisResult;
import fr.epita.thanos.itadaki.dto.AiStatusResponse;
import fr.epita.thanos.itadaki.repository.DailyNutritionGoalRepository;
import fr.epita.thanos.itadaki.repository.MealEntryRepository;
import fr.epita.thanos.itadaki.service.OllamaStatusService;
import fr.epita.thanos.itadaki.service.VisionNutritionAnalyzer;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
class ItadakiApiIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private MealEntryRepository mealEntryRepository;

    @Autowired
    private DailyNutritionGoalRepository goalRepository;

    @MockitoBean
    private VisionNutritionAnalyzer visionNutritionAnalyzer;

    @MockitoBean
    private OllamaStatusService ollamaStatusService;

    @BeforeEach
    void cleanDb() {
        mealEntryRepository.deleteAll();
        goalRepository.deleteAll();
        when(visionNutritionAnalyzer.getConfiguredModelName()).thenReturn("gemma3:4b");
        when(visionNutritionAnalyzer.getConfiguredModelName(any())).thenReturn("gemma3:4b");
    }

    @Test
    void fullMealLifecycle_uploadReanalyzeCorrectStatsAndDelete() throws Exception {
        byte[] fakeJpeg = new byte[]{(byte) 0xFF, (byte) 0xD8, (byte) 0xFF, 0x01, 0x02};
        MockMultipartFile imageFile = new MockMultipartFile(
                "image", "bowl.jpg", MediaType.IMAGE_JPEG_VALUE, fakeJpeg
        );

        when(visionNutritionAnalyzer.analyzePlate(any(), anyString(), any()))
                .thenReturn(new AiDishAnalysisResult(
                        "Bowl poulet riz",
                        List.of("poulet", "riz blanc", "avocat"),
                        50.0,
                        15.0,
                        30.0,
                        455.0,
                        7,
                        "Ajoutez des légumes verts pour plus de fibres.",
                        "{\"dishName\":\"Bowl poulet riz\"}"
                ));

        // Upload WITHOUT explicit consumedAt (defaults to LocalDateTime.now())
        MvcResult uploadResult = mockMvc.perform(multipart("/api/meals")
                        .file(imageFile)
                        .param("mealType", MealType.LUNCH.name())
                        .param("notes", "Déjeuner bureau"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").isNumber())
                .andExpect(jsonPath("$.mealType").value("LUNCH"))
                .andExpect(jsonPath("$.currentAnalysis.attemptNumber").value(1))
                .andExpect(jsonPath("$.currentAnalysis.source").value(AnalysisSource.AI_INITIAL.name()))
                .andExpect(jsonPath("$.currentAnalysis.dishName").value("Bowl poulet riz"))
                .andExpect(jsonPath("$.currentAnalysis.calories").value(455.0))
                .andExpect(jsonPath("$.analyses.length()").value(1))
                .andReturn();

        JsonNode created = objectMapper.readTree(uploadResult.getResponse().getContentAsString());
        long mealId = created.get("id").asLong();

        // Download stored image
        mockMvc.perform(get("/api/meals/{id}/image", mealId))
                .andExpect(status().isOk())
                .andExpect(content().contentType(MediaType.IMAGE_JPEG))
                .andExpect(content().bytes(fakeJpeg));

        // Reanalyze with user feedback
        when(visionNutritionAnalyzer.reanalyzePlate(any(), anyString(), any(), anyString(), any()))
                .thenReturn(new AiDishAnalysisResult(
                        "Bowl tofu pané et riz basmati",
                        List.of("tofu", "riz basmati", "avocat", "sauce soja"),
                        58.0,
                        18.0,
                        24.0,
                        490.0,
                        8,
                        "Très bonne source de protéines végétales.",
                        "{}"
                ));

        mockMvc.perform(post("/api/meals/{id}/reanalyze", mealId)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"feedback": "Ce n'est pas du poulet mais du tofu pané avec sauce soja."}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.currentAnalysis.attemptNumber").value(2))
                .andExpect(jsonPath("$.currentAnalysis.source").value(AnalysisSource.AI_REANALYSIS.name()))
                .andExpect(jsonPath("$.currentAnalysis.dishName").value("Bowl tofu pané et riz basmati"))
                .andExpect(jsonPath("$.currentAnalysis.calories").value(490.0))
                .andExpect(jsonPath("$.analyses.length()").value(2));

        // Manual correction without explicit calories -> auto-computed (4*60 + 4*25 + 9*10 = 430)
        mockMvc.perform(put("/api/meals/{id}/correction", mealId)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "dishName": "Bowl tofu riz pesé",
                                  "ingredients": "Tofu, riz basmati, avocat",
                                  "carbohydratesGrams": 60.0,
                                  "lipidsGrams": 10.0,
                                  "proteinsGrams": 25.0,
                                  "healthScore": 9
                                }
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.currentAnalysis.attemptNumber").value(3))
                .andExpect(jsonPath("$.currentAnalysis.source").value(AnalysisSource.MANUAL_CORRECTION.name()))
                .andExpect(jsonPath("$.currentAnalysis.calories").value(430.0))
                .andExpect(jsonPath("$.analyses.length()").value(3));

        // Unfiltered history (null from, to, mealType)
        mockMvc.perform(get("/api/meals"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].id").value(mealId));

        // Filter history
        mockMvc.perform(get("/api/meals")
                        .param("from", LocalDate.now().toString())
                        .param("to", LocalDate.now().toString())
                        .param("mealType", MealType.LUNCH.name()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].id").value(mealId));

        // Update goals & check evolution + today summary
        mockMvc.perform(put("/api/nutrition/goals")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "targetCalories": 2150,
                                  "targetCarbsGrams": 260,
                                  "targetLipidsGrams": 75,
                                  "targetProteinsGrams": 100
                                }
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.targetCalories").value(2150.0));

        mockMvc.perform(get("/api/nutrition/today"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalCalories").value(430.0))
                .andExpect(jsonPath("$.mealCount").value(1))
                .andExpect(jsonPath("$.calorieGoalProgressPercent").value(20.0));

        mockMvc.perform(get("/api/nutrition/evolution").param("days", "7"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalMeals").value(1))
                .andExpect(jsonPath("$.totalCalories").value(430.0))
                .andExpect(jsonPath("$.dailyPoints.length()").value(7))
                .andExpect(jsonPath("$.dailyPoints[6].date").isString())
                .andExpect(jsonPath("$.dailyPoints[6].mealCount").value(1))
                .andExpect(jsonPath("$.dailyPoints[6].totalCalories").value(430.0));

        // Delete & verify 404
        mockMvc.perform(delete("/api/meals/{id}", mealId))
                .andExpect(status().isNoContent());

        mockMvc.perform(get("/api/meals/{id}", mealId))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.status").value(404));
    }

    @Test
    void validationAndErrorHandling_returnCleanErrorResponses() throws Exception {
        // Missing image
        mockMvc.perform(multipart("/api/meals"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.error").value("Image invalide"));

        // Unsupported mime type
        MockMultipartFile textFile = new MockMultipartFile(
                "image", "notes.txt", MediaType.TEXT_PLAIN_VALUE, "hello".getBytes()
        );
        mockMvc.perform(multipart("/api/meals").file(textFile))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("Image invalide"));

        // Blank feedback on reanalyze
        mockMvc.perform(post("/api/meals/1/reanalyze")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"feedback": "   "}
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("Données invalides"));

        // Invalid mealType query parameter
        mockMvc.perform(get("/api/meals").param("mealType", "INVALID"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("Paramètre invalide"));
    }

    @Test
    void aiStatusAndConfigAndStaticUiAndSwagger_areAccessible() throws Exception {
        when(ollamaStatusService.checkStatus()).thenReturn(
                new AiStatusResponse(true, "http://localhost:11434", "gemma3:4b", true, List.of("gemma3:4b"), "OK")
        );
        when(ollamaStatusService.updateConfig(any(AiConfigRequest.class))).thenReturn(
                new AiStatusResponse(
                        AiProvider.GROQ,
                        true,
                        "http://localhost:11434",
                        "gemma3:4b",
                        true,
                        List.of("gemma3:4b"),
                        "OK",
                        "https://api.groq.com/openai/v1",
                        "qwen/qwen3.8-27b",
                        true,
                        "Groq prêt"
                )
        );

        mockMvc.perform(get("/api/ai/status"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.ollamaReachable").value(true))
                .andExpect(jsonPath("$.configuredModel").value("gemma3:4b"));

        mockMvc.perform(put("/api/ai/config")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"provider": "GROQ"}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.activeProvider").value("GROQ"))
                .andExpect(jsonPath("$.groqModel").value("qwen/qwen3.8-27b"))
                .andExpect(jsonPath("$.groqApiKeyConfigured").value(true));

        mockMvc.perform(get("/index.html"))
                .andExpect(status().isOk())
                .andExpect(content().string(org.hamcrest.Matchers.containsString("Itadaki")))
                .andExpect(content().string(org.hamcrest.Matchers.not(
                        org.hamcrest.Matchers.containsString("groq-api-key-input")
                )))
                .andExpect(content().string(org.hamcrest.Matchers.not(
                        org.hamcrest.Matchers.containsString("Enregistrer la clé")
                )));

        mockMvc.perform(get("/v3/api-docs"))
                .andExpect(status().isOk())
                .andExpect(content().string(org.hamcrest.Matchers.containsString("/api/meals")));

        assertThat(LocalDateTime.now()).isNotNull();
    }
}
