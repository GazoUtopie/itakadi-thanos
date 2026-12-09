package fr.epita.thanos.itadaki.dto;

import fr.epita.thanos.itadaki.domain.AiProvider;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

@Schema(description = "Indications de l'utilisateur pour relancer une analyse IA de la photo")
public record ReanalyzeMealRequest(
        @NotBlank(message = "Veuillez préciser ce qui est incorrect ou décrire le contenu de l'assiette.")
        @Size(max = 1000, message = "Les indications ne doivent pas dépasser 1000 caractères.")
        @Schema(description = "Précisions sur les aliments réels, portions, sauces ou erreurs de l'analyse précédente",
                example = "Ce n'est pas du poulet mais du tofu pané, avec environ 180g de riz basmati et une sauce soja.")
        String feedback,

        @Schema(description = "Fournisseur IA optionnel à utiliser pour cette ré-analyse (OLLAMA ou GROQ)")
        AiProvider provider
) {
    public ReanalyzeMealRequest(String feedback) {
        this(feedback, null);
    }
}
