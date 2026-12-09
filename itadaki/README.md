# Itadaki — Nutrition & Analyse d'Assiettes par IA

POC Spring Boot + Spring AI (Ollama multimodal) permettant d'analyser la photo d'un plat, d'estimer ses macronutriments (glucides, lipides, protéines) et calories, de corriger l'analyse (ré-analyse IA guidée ou correction manuelle) et de suivre l'évolution nutritionnelle quotidienne.

## Stack technique

- **Java 21** & **Spring Boot 4.2.0**
- **Spring AI 2.1.0** (`spring-ai-starter-model-ollama`)
- **Spring Data JPA** + **Base H2** (persistante dans `./data/itadaki-db`)
- **SpringDoc OpenAPI / Swagger UI** (`/swagger-ui.html`)
- **Interface Web** intégrée (`src/main/resources/static/`)

## Prérequis & Lancement

### Option A — IA locale (Ollama)
1. Installer et démarrer **Ollama** avec un modèle multimodal (par défaut `gemma3:4b`) :
   ```bash
   ollama pull gemma3:4b
   ITADAKI_OLLAMA_MODEL=<nom-de-votre-modele>
   ```
   Variables optionnelles :
   - `OLLAMA_BASE_URL` (défaut : `http://localhost:11434`)
   - `ITADAKI_OLLAMA_MODEL` (défaut : `gemma3:4b`)

### Option B — API Groq (modèle `qwen/qwen3.8-27b`)
Pour ne pas saisir la clé à chaque lancement, copiez `.env.example` vers `.env` à la racine du projet (à côté de `pom.xml`), puis renseignez `GROQ_API_KEY` dans ce fichier :
```dotenv
ITADAKI_AI_PROVIDER=GROQ
GROQ_API_KEY=votre_cle_api_groq
```
Le fichier `.env` est chargé automatiquement au démarrage et ignoré par Git. Ne partagez pas votre clé et ne la placez pas dans `application.properties`. Vous pouvez également fournir ces valeurs comme variables d'environnement. L'interface permet uniquement de choisir le fournisseur ; elle ne demande pas la clé.

2. Lancer l'application :
   ```bash
   ./mvnw spring-boot:run
   ```

3. Accéder aux interfaces :
   - Application Web : http://localhost:8080/
   - Swagger UI : http://localhost:8080/swagger-ui.html
   - Console H2 : http://localhost:8080/h2-console (`jdbc:h2:file:./data/itadaki-db`, user `sa`, mot de passe vide)

## Endpoints principaux

- `POST /api/meals` — Téléverser une photo d'assiette et lancer l'analyse IA
- `GET /api/meals` — Consulter l'historique des repas (filtres `from`, `to`, `mealType`)
- `GET /api/meals/{id}` & `GET /api/meals/{id}/image` — Détails et image d'un repas
- `POST /api/meals/{id}/reanalyze` — Relancer l'analyse IA avec des indications utilisateur
- `PUT /api/meals/{id}/correction` — Corriger manuellement les valeurs nutritionnelles
- `DELETE /api/meals/{id}` — Supprimer un repas
- `GET /api/nutrition/evolution?days=7` — Évolution sur N jours (1 à 90)
- `GET /api/nutrition/today` — Résumé de la journée
- `GET / PUT /api/nutrition/goals` — Consulter / modifier les objectifs quotidiens
- `GET /api/ai/status` — Vérifier l'état d'Ollama, de Groq et le fournisseur actif
- `PUT /api/ai/config` — Basculer entre `OLLAMA` et `GROQ`

## Tests

```bash
./mvnw test
```
