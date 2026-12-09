package fr.epita.thanos.itadaki.domain;

import lombok.Getter;
import lombok.RequiredArgsConstructor;

@Getter
@RequiredArgsConstructor
public enum AiProvider {
    OLLAMA("IA locale (Ollama)"),
    GROQ("API Groq (Cloud)");

    private final String labelFr;
}
