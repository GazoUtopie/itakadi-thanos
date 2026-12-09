package fr.epita.thanos.itadaki.domain;

import lombok.Getter;
import lombok.RequiredArgsConstructor;

@Getter
@RequiredArgsConstructor
public enum AnalysisSource {
    AI_INITIAL("Analyse IA initiale"),
    AI_REANALYSIS("Nouvelle analyse IA (avec indications)"),
    MANUAL_CORRECTION("Correction manuelle");

    private final String labelFr;
}
