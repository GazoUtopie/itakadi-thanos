package fr.epita.thanos.itadaki.config;

import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Contact;
import io.swagger.v3.oas.models.info.Info;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class OpenApiConfig {

    @Bean
    public OpenAPI itadakiOpenApi() {
        return new OpenAPI()
                .info(new Info()
                        .title("Itadaki API — Nutrition & Analyse d'Assiettes par IA")
                        .description("POC Spring Boot + Spring AI (Ollama multimodal) pour analyser des photos de plats, "
                                + "estimer glucides, lipides, protéines et calories, corriger les analyses et suivre "
                                + "l'évolution nutritionnelle.")
                        .version("1.0.0")
                        .contact(new Contact().name("Équipe Thanos — EPITA")));
    }
}
