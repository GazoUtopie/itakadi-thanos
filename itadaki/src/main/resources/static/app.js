const state = {
    selectedFile: null,
    selectedDays: 7,
    selectedProvider: "OLLAMA",
    aiStatus: null,
    meals: [],
    currentMeal: null,
    goals: null
};

const el = (id) => document.getElementById(id);

document.addEventListener("DOMContentLoaded", () => {
    initTabs();
    initUploadForm();
    initHistoryFilters();
    initEvolutionControls();
    initModal();

    refreshAiStatus();
    refreshTodayAndGoals();
    loadMeals();
    loadEvolution(state.selectedDays);
});

function initTabs() {
    document.querySelectorAll(".tab-btn").forEach((btn) => {
        btn.addEventListener("click", () => {
            const target = btn.dataset.tab;
            document.querySelectorAll(".tab-btn").forEach((b) => {
                b.classList.toggle("active", b === btn);
                b.setAttribute("aria-selected", String(b === btn));
            });
            document.querySelectorAll(".tab-panel").forEach((panel) => {
                panel.classList.toggle("active", panel.id === `tab-${target}`);
            });

            if (target === "history") {
                loadMeals();
            } else if (target === "evolution") {
                refreshTodayAndGoals();
                loadEvolution(state.selectedDays);
            }
        });
    });
}

function initUploadForm() {
    const dropzone = el("dropzone");
    const fileInput = el("image-input");
    const form = el("upload-form");
    const resetBtn = el("reset-upload-btn");

    el("ai-status-pill").addEventListener("click", refreshAiStatus);

    const providerSelect = el("ai-provider-select");
    providerSelect.addEventListener("change", async () => {
        state.selectedProvider = providerSelect.value;
        updateProviderUi();
        try {
            const status = await apiFetch("/api/ai/config", {
                method: "PUT",
                headers: { "Content-Type": "application/json" },
                body: JSON.stringify({ provider: state.selectedProvider })
            });
            applyAiStatus(status);
        } catch (err) {
            showToast(err.message, "error");
        }
    });

    fileInput.addEventListener("change", (e) => {
        const file = e.target.files?.[0];
        if (file) setSelectedImage(file);
    });

    ["dragenter", "dragover"].forEach((evt) => {
        dropzone.addEventListener(evt, (e) => {
            e.preventDefault();
            dropzone.classList.add("dragover");
        });
    });

    ["dragleave", "drop"].forEach((evt) => {
        dropzone.addEventListener(evt, (e) => {
            e.preventDefault();
            dropzone.classList.remove("dragover");
        });
    });

    dropzone.addEventListener("drop", (e) => {
        const file = e.dataTransfer?.files?.[0];
        if (file) {
            setSelectedImage(file);
        }
    });

    resetBtn.addEventListener("click", () => {
        const currentProvider = el("ai-provider-select").value;
        form.reset();
        el("ai-provider-select").value = currentProvider;
        clearSelectedImage();
    });

    form.addEventListener("submit", async (e) => {
        e.preventDefault();
        if (!state.selectedFile) {
            showToast("Veuillez sélectionner une photo d'assiette.", "error");
            return;
        }

        const btn = el("analyze-submit-btn");
        btn.disabled = true;
        btn.textContent = "⏳ Analyse IA en cours…";

        try {
            const formData = new FormData();
            formData.append("image", state.selectedFile);

            const mealType = el("meal-type-input").value;
            const consumedAt = el("consumed-at-input").value;
            const notes = el("notes-input").value.trim();
            const provider = el("ai-provider-select").value;

            if (mealType) formData.append("mealType", mealType);
            if (consumedAt) formData.append("consumedAt", consumedAt.length === 16 ? `${consumedAt}:00` : consumedAt);
            if (notes) formData.append("notes", notes);
            if (provider) formData.append("provider", provider);

            const meal = await apiFetch("/api/meals", {
                method: "POST",
                body: formData
            });

            state.currentMeal = meal;
            renderLatestMealResult(meal);
            showToast(`Plat identifié : ${meal.currentAnalysis?.dishName || "Assiette enregistrée"}`, "success");
            await Promise.all([loadMeals(), refreshTodayAndGoals(), loadEvolution(state.selectedDays)]);
        } catch (err) {
            showToast(err.message, "error");
        } finally {
            btn.disabled = false;
            btn.textContent = "✨ Analyser l'assiette avec l'IA";
        }
    });
}

function setSelectedImage(file) {
    state.selectedFile = file;
    const preview = el("image-preview");
    const placeholder = el("dropzone-placeholder");
    const reader = new FileReader();
    reader.onload = (e) => {
        preview.src = e.target.result;
        preview.classList.remove("hidden");
        placeholder.classList.add("hidden");
    };
    reader.readAsDataURL(file);
}

function clearSelectedImage() {
    state.selectedFile = null;
    el("image-input").value = "";
    el("image-preview").src = "";
    el("image-preview").classList.add("hidden");
    el("dropzone-placeholder").classList.remove("hidden");
}

function initHistoryFilters() {
    el("refresh-history-btn").addEventListener("click", loadMeals);
    el("history-filter-form").addEventListener("submit", (e) => {
        e.preventDefault();
        loadMeals();
    });
    el("filter-reset-btn").addEventListener("click", () => {
        el("filter-from").value = "";
        el("filter-to").value = "";
        el("filter-meal-type").value = "";
        loadMeals();
    });
}

function initEvolutionControls() {
    el("refresh-evolution-btn").addEventListener("click", () => {
        refreshTodayAndGoals();
        loadEvolution(state.selectedDays);
    });

    document.querySelectorAll(".period-switch .btn-chip").forEach((btn) => {
        btn.addEventListener("click", () => {
            document.querySelectorAll(".period-switch .btn-chip").forEach((b) => b.classList.remove("active"));
            btn.classList.add("active");
            state.selectedDays = Number(btn.dataset.days);
            loadEvolution(state.selectedDays);
        });
    });

    el("goals-form").addEventListener("submit", async (e) => {
        e.preventDefault();
        try {
            const payload = {
                targetCalories: Number(el("goal-calories").value),
                targetCarbsGrams: Number(el("goal-carbs").value),
                targetLipidsGrams: Number(el("goal-lipids").value),
                targetProteinsGrams: Number(el("goal-proteins").value)
            };
            await apiFetch("/api/nutrition/goals", {
                method: "PUT",
                headers: { "Content-Type": "application/json" },
                body: JSON.stringify(payload)
            });
            showToast("Objectifs quotidiens mis à jour.", "success");
            await Promise.all([refreshTodayAndGoals(), loadEvolution(state.selectedDays)]);
        } catch (err) {
            showToast(err.message, "error");
        }
    });
}

function initModal() {
    el("modal-close-btn").addEventListener("click", closeModal);
    el("modal-backdrop").addEventListener("click", closeModal);
    document.addEventListener("keydown", (e) => {
        if (e.key === "Escape") closeModal();
    });
}

function closeModal() {
    el("meal-modal").classList.add("hidden");
    el("modal-body").innerHTML = "";
}

async function refreshAiStatus() {
    const pill = el("ai-status-pill");
    const text = el("ai-status-text");
    pill.className = "status-pill";
    text.textContent = "Vérification IA…";

    try {
        const status = await apiFetch("/api/ai/status");
        applyAiStatus(status);
    } catch {
        pill.classList.add("status-err");
        text.textContent = "Statut IA indisponible";
    }
}

function applyAiStatus(status) {
    state.aiStatus = status;
    if (status.activeProvider) {
        state.selectedProvider = status.activeProvider;
    }

    const select = el("ai-provider-select");
    const ollamaOpt = select.querySelector('option[value="OLLAMA"]');
    const groqOpt = select.querySelector('option[value="GROQ"]');
    if (ollamaOpt) ollamaOpt.textContent = `IA locale — Ollama (${status.configuredModel || "gemma3:4b"})`;
    if (groqOpt) groqOpt.textContent = `API Groq — ${status.groqModel || "qwen/qwen3.8-27b"}`;
    select.value = state.selectedProvider;

    const pill = el("ai-status-pill");
    const text = el("ai-status-text");
    pill.className = "status-pill";

    if (state.selectedProvider === "GROQ") {
        pill.title = status.groqMessage || "API Groq";
        if (status.groqApiKeyConfigured) {
            pill.classList.add("status-ok");
            text.textContent = `Groq prêt (${status.groqModel})`;
        } else {
            pill.classList.add("status-warn");
            text.textContent = `Groq : clé absente (.env)`;
        }
    } else {
        pill.title = status.message;
        if (status.ollamaReachable && status.configuredModelAvailable) {
            pill.classList.add("status-ok");
            text.textContent = `Ollama prêt (${status.configuredModel})`;
        } else if (status.ollamaReachable) {
            pill.classList.add("status-warn");
            text.textContent = `Modèle absent (${status.configuredModel})`;
        } else {
            pill.classList.add("status-err");
            text.textContent = "Ollama hors ligne";
        }
    }

    updateProviderUi();
}

function updateProviderUi() {
    const panel = el("groq-config-panel");
    const badge = el("groq-key-badge");
    const modelLabel = el("groq-model-label");
    const isGroq = el("ai-provider-select").value === "GROQ";

    panel.classList.toggle("hidden", !isGroq);
    if (state.aiStatus) {
        modelLabel.textContent = state.aiStatus.groqModel || "qwen/qwen3.8-27b";
        if (state.aiStatus.groqApiKeyConfigured) {
            badge.className = "tag tag-green";
            badge.textContent = "Clé Groq configurée";
        } else {
            badge.className = "tag tag-amber";
            badge.textContent = "Clé Groq absente (.env)";
        }
    }
}

async function refreshTodayAndGoals() {
    try {
        const [today, goals] = await Promise.all([
            apiFetch("/api/nutrition/today"),
            apiFetch("/api/nutrition/goals")
        ]);
        state.goals = goals;

        el("today-calories-headline").textContent = `${round1(today.totalCalories)} / ${round1(goals.targetCalories)} kcal`;
        el("today-carbs").textContent = `${round1(today.totalCarbsGrams)} / ${round1(goals.targetCarbsGrams)} g`;
        el("today-lipids").textContent = `${round1(today.totalLipidsGrams)} / ${round1(goals.targetLipidsGrams)} g`;
        el("today-proteins").textContent = `${round1(today.totalProteinsGrams)} / ${round1(goals.targetProteinsGrams)} g`;
        el("today-meals-count").textContent = String(today.mealCount);

        const pct = Math.min(100, Math.max(0, today.calorieGoalProgressPercent || 0));
        const bar = el("today-progress-bar");
        bar.style.width = `${pct}%`;
        bar.classList.toggle("over", (today.calorieGoalProgressPercent || 0) > 105);

        el("goal-calories").value = goals.targetCalories;
        el("goal-carbs").value = goals.targetCarbsGrams;
        el("goal-lipids").value = goals.targetLipidsGrams;
        el("goal-proteins").value = goals.targetProteinsGrams;
    } catch (err) {
        console.error(err);
    }
}

async function loadMeals() {
    const params = new URLSearchParams();
    const from = el("filter-from").value;
    const to = el("filter-to").value;
    const mealType = el("filter-meal-type").value;
    if (from) params.set("from", from);
    if (to) params.set("to", to);
    if (mealType) params.set("mealType", mealType);

    const query = params.toString();
    try {
        const meals = await apiFetch(`/api/meals${query ? `?${query}` : ""}`);
        state.meals = meals;
        el("history-count-badge").textContent = String(meals.length);
        renderMealsGrid(meals);
    } catch (err) {
        showToast(err.message, "error");
    }
}

function renderMealsGrid(meals) {
    const grid = el("meals-grid");
    if (!meals.length) {
        grid.innerHTML = `
            <div class="empty-state" style="grid-column: 1 / -1;">
                <div class="empty-icon">🥗</div>
                <h3>Aucun repas trouvé</h3>
                <p class="muted">Téléversez votre première photo d'assiette ou élargissez vos filtres.</p>
            </div>
        `;
        return;
    }

    grid.innerHTML = meals.map((meal) => {
        const cur = meal.currentAnalysis;
        const attempts = meal.analyses?.length || 0;
        const scoreTag = cur?.healthScore != null ? healthTagHtml(cur.healthScore) : "";
        return `
            <article class="meal-card">
                <img class="meal-card-img" src="${escapeHtml(meal.imageUrl)}" alt="${escapeHtml(cur?.dishName || "Repas")}" loading="lazy">
                <div class="meal-card-body">
                    <div class="badges-row">
                        <span class="tag">${escapeHtml(meal.mealTypeLabel)}</span>
                        ${scoreTag}
                        <span class="tag">${attempts} analyse${attempts > 1 ? "s" : ""}</span>
                    </div>
                    <h3 class="meal-card-title">${escapeHtml(cur?.dishName || "Plat non analysé")}</h3>
                    <div class="meal-card-meta">${formatDateTime(meal.consumedAt)}</div>
                    ${cur ? `
                        <div class="meal-card-meta">
                            <strong>${round1(cur.calories)} kcal</strong> · G ${round1(cur.carbohydratesGrams)}g · L ${round1(cur.lipidsGrams)}g · P ${round1(cur.proteinsGrams)}g
                        </div>
                    ` : ""}
                    <div class="meal-card-footer">
                        <span class="tag">${escapeHtml(cur?.sourceLabel || "")}</span>
                        <button class="btn btn-secondary" type="button" onclick="openMealDetail(${meal.id})">
                            Détails / Corriger
                        </button>
                    </div>
                </div>
            </article>
        `;
    }).join("");
}

function renderLatestMealResult(meal) {
    el("latest-result-empty").classList.add("hidden");
    const container = el("latest-result-content");
    container.classList.remove("hidden");
    container.innerHTML = buildMealDetailHtml(meal, "latest");
    bindMealActionHandlers(meal, "latest", (updated) => {
        state.currentMeal = updated;
        renderLatestMealResult(updated);
    });
}

window.openMealDetail = async (mealId) => {
    try {
        const meal = await apiFetch(`/api/meals/${mealId}`);
        renderModalMeal(meal);
        el("meal-modal").classList.remove("hidden");
    } catch (err) {
        showToast(err.message, "error");
    }
};

function renderModalMeal(meal) {
    if (!meal) {
        closeModal();
        return;
    }
    el("modal-title").textContent = meal.currentAnalysis?.dishName || "Détail du repas";
    el("modal-body").innerHTML = buildMealDetailHtml(meal, "modal");
    bindMealActionHandlers(meal, "modal", renderModalMeal);
}

function buildMealDetailHtml(meal, prefix) {
    const cur = meal.currentAnalysis;
    const ingredients = (cur?.ingredients || "")
        .split(",")
        .map((s) => s.trim())
        .filter(Boolean);

    const carbsCal = (cur?.carbohydratesGrams || 0) * 4;
    const lipidsCal = (cur?.lipidsGrams || 0) * 9;
    const proteinsCal = (cur?.proteinsGrams || 0) * 4;
    const totalMacroCal = Math.max(1, carbsCal + lipidsCal + proteinsCal);

    const historyHtml = (meal.analyses || []).slice().reverse().map((a) => {
        const cls = a.source === "AI_REANALYSIS" ? "reanalysis" : (a.source === "MANUAL_CORRECTION" ? "manual" : "");
        return `
            <div class="timeline-item ${cls}">
                <div class="analysis-header">
                    <strong>#${a.attemptNumber} — ${escapeHtml(a.sourceLabel)}</strong>
                    <span class="muted">${formatDateTime(a.createdAt)} (${escapeHtml(a.modelName || "n/a")})</span>
                </div>
                <div><strong>${escapeHtml(a.dishName)}</strong> — ${round1(a.calories)} kcal (G ${round1(a.carbohydratesGrams)}g · L ${round1(a.lipidsGrams)}g · P ${round1(a.proteinsGrams)}g)</div>
                ${a.userFeedback ? `<div class="muted">💬 Indication : « ${escapeHtml(a.userFeedback)} »</div>` : ""}
            </div>
        `;
    }).join("");

    return `
        <div class="stack-md">
            ${prefix === "modal" ? `<img class="result-thumb" src="${escapeHtml(meal.imageUrl)}" alt="${escapeHtml(cur?.dishName || "Assiette")}">` : ""}
            <div class="analysis-header">
                <div>
                    <h3 style="margin:0; font-size:1.2rem;">${escapeHtml(cur?.dishName || "Plat")}</h3>
                    <div class="badges-row">
                        <span class="tag">${escapeHtml(meal.mealTypeLabel)}</span>
                        <span class="tag">${formatDateTime(meal.consumedAt)}</span>
                        ${cur ? `<span class="tag">${escapeHtml(cur.sourceLabel)}</span>` : ""}
                        ${cur?.healthScore != null ? healthTagHtml(cur.healthScore) : ""}
                    </div>
                </div>
            </div>

            ${meal.notes ? `<p class="muted">📝 ${escapeHtml(meal.notes)}</p>` : ""}

            ${cur ? `
                <div class="macros-grid">
                    <div class="macro-box"><span>Calories</span><strong>${round1(cur.calories)} kcal</strong></div>
                    <div class="macro-box carbs"><span>Glucides</span><strong>${round1(cur.carbohydratesGrams)} g</strong></div>
                    <div class="macro-box lipids"><span>Lipides</span><strong>${round1(cur.lipidsGrams)} g</strong></div>
                    <div class="macro-box proteins"><span>Protéines</span><strong>${round1(cur.proteinsGrams)} g</strong></div>
                </div>

                <div class="macro-bar" title="Répartition énergétique G / L / P">
                    <div class="macro-seg-carbs" style="width:${(carbsCal / totalMacroCal) * 100}%"></div>
                    <div class="macro-seg-lipids" style="width:${(lipidsCal / totalMacroCal) * 100}%"></div>
                    <div class="macro-seg-proteins" style="width:${(proteinsCal / totalMacroCal) * 100}%"></div>
                </div>

                ${ingredients.length ? `
                    <div>
                        <span class="muted">Ingrédients identifiés :</span>
                        <div class="ingredients-list">
                            ${ingredients.map((i) => `<span class="ingredient-chip">${escapeHtml(i)}</span>`).join("")}
                        </div>
                    </div>
                ` : ""}

                ${cur.nutritionAdvice ? `<div class="advice-box">💡 ${escapeHtml(cur.nutritionAdvice)}</div>` : ""}
            ` : ""}

            <div class="form-actions">
                <button id="${prefix}-toggle-reanalyze" class="btn btn-secondary" type="button">
                    🔄 L'IA s'est trompée ? Ré-analyser
                </button>
                <button id="${prefix}-toggle-manual" class="btn btn-secondary" type="button">
                    ✏️ Corriger manuellement
                </button>
                ${prefix === "modal" ? `
                    <button id="${prefix}-delete-btn" class="btn btn-danger" type="button">
                        🗑️ Supprimer
                    </button>
                ` : ""}
            </div>

            <form id="${prefix}-reanalyze-form" class="inline-panel stack-md hidden">
                <h4>Indications pour une nouvelle analyse IA</h4>
                <div class="form-group">
                    <label for="${prefix}-feedback">Décrivez ce qui est inexact (ingrédients, sauce, portion…)</label>
                    <textarea id="${prefix}-feedback" rows="3" maxlength="1000" required
                              placeholder="Ex : Ce n'est pas du poulet mais du tofu grillé, avec 180g de riz basmati et sauce soja."></textarea>
                </div>
                <div class="form-actions">
                    <button class="btn btn-primary" type="submit">Relancer l'analyse IA</button>
                </div>
            </form>

            <form id="${prefix}-manual-form" class="inline-panel stack-md hidden">
                <h4>Correction manuelle des valeurs</h4>
                <div class="form-group">
                    <label for="${prefix}-dishName">Nom du plat</label>
                    <input id="${prefix}-dishName" type="text" value="${escapeHtml(cur?.dishName || "")}" required>
                </div>
                <div class="form-group">
                    <label for="${prefix}-ingredients">Ingrédients (séparés par des virgules)</label>
                    <input id="${prefix}-ingredients" type="text" value="${escapeHtml(cur?.ingredients || "")}">
                </div>
                <div class="form-row">
                    <div class="form-group">
                        <label for="${prefix}-carbs">Glucides (g)</label>
                        <input id="${prefix}-carbs" type="number" step="0.1" min="0" value="${cur?.carbohydratesGrams ?? 0}" required>
                    </div>
                    <div class="form-group">
                        <label for="${prefix}-lipids">Lipides (g)</label>
                        <input id="${prefix}-lipids" type="number" step="0.1" min="0" value="${cur?.lipidsGrams ?? 0}" required>
                    </div>
                    <div class="form-group">
                        <label for="${prefix}-proteins">Protéines (g)</label>
                        <input id="${prefix}-proteins" type="number" step="0.1" min="0" value="${cur?.proteinsGrams ?? 0}" required>
                    </div>
                    <div class="form-group">
                        <label for="${prefix}-calories">Calories (kcal — auto si vide)</label>
                        <input id="${prefix}-calories" type="number" step="0.1" min="0" value="${cur?.calories ?? ""}">
                    </div>
                </div>
                <div class="form-row">
                    <div class="form-group">
                        <label for="${prefix}-health">Note santé (1-10)</label>
                        <input id="${prefix}-health" type="number" min="1" max="10" value="${cur?.healthScore ?? ""}">
                    </div>
                    <div class="form-group">
                        <label for="${prefix}-manual-feedback">Raison de l'ajustement</label>
                        <input id="${prefix}-manual-feedback" type="text" placeholder="Ex : Portion pesée à 200g">
                    </div>
                </div>
                <div class="form-actions">
                    <button class="btn btn-primary" type="submit">Enregistrer la correction</button>
                </div>
            </form>

            <div>
                <h4 style="margin:8px 0 4px;">Historique des analyses (${meal.analyses?.length || 0})</h4>
                <div class="timeline">${historyHtml}</div>
            </div>
        </div>
    `;
}

function bindMealActionHandlers(meal, prefix, onUpdated) {
    const reanalyzeForm = el(`${prefix}-reanalyze-form`);
    const manualForm = el(`${prefix}-manual-form`);

    el(`${prefix}-toggle-reanalyze`).addEventListener("click", () => {
        reanalyzeForm.classList.toggle("hidden");
        manualForm.classList.add("hidden");
    });

    el(`${prefix}-toggle-manual`).addEventListener("click", () => {
        manualForm.classList.toggle("hidden");
        reanalyzeForm.classList.add("hidden");
    });

    reanalyzeForm.addEventListener("submit", async (e) => {
        e.preventDefault();
        const feedback = el(`${prefix}-feedback`).value.trim();
        if (!feedback) return;

        const submitBtn = reanalyzeForm.querySelector("button[type='submit']");
        submitBtn.disabled = true;
        submitBtn.textContent = "⏳ Ré-analyse en cours…";

        try {
            const provider = el("ai-provider-select")?.value || state.selectedProvider;
            const updated = await apiFetch(`/api/meals/${meal.id}/reanalyze`, {
                method: "POST",
                headers: { "Content-Type": "application/json" },
                body: JSON.stringify({ feedback, provider })
            });
            showToast("Nouvelle analyse IA enregistrée.", "success");
            onUpdated(updated);
            await Promise.all([loadMeals(), refreshTodayAndGoals(), loadEvolution(state.selectedDays)]);
        } catch (err) {
            showToast(err.message, "error");
        } finally {
            submitBtn.disabled = false;
            submitBtn.textContent = "Relancer l'analyse IA";
        }
    });

    manualForm.addEventListener("submit", async (e) => {
        e.preventDefault();
        const calRaw = el(`${prefix}-calories`).value.trim();
        const healthRaw = el(`${prefix}-health`).value.trim();

        const payload = {
            dishName: el(`${prefix}-dishName`).value.trim(),
            ingredients: el(`${prefix}-ingredients`).value.trim() || null,
            carbohydratesGrams: Number(el(`${prefix}-carbs`).value),
            lipidsGrams: Number(el(`${prefix}-lipids`).value),
            proteinsGrams: Number(el(`${prefix}-proteins`).value),
            calories: calRaw === "" ? null : Number(calRaw),
            healthScore: healthRaw === "" ? null : Number(healthRaw),
            userFeedback: el(`${prefix}-manual-feedback`).value.trim() || null
        };

        try {
            const updated = await apiFetch(`/api/meals/${meal.id}/correction`, {
                method: "PUT",
                headers: { "Content-Type": "application/json" },
                body: JSON.stringify(payload)
            });
            showToast("Correction manuelle enregistrée.", "success");
            onUpdated(updated);
            await Promise.all([loadMeals(), refreshTodayAndGoals(), loadEvolution(state.selectedDays)]);
        } catch (err) {
            showToast(err.message, "error");
        }
    });

    const delBtn = el(`${prefix}-delete-btn`);
    if (delBtn) {
        delBtn.addEventListener("click", async () => {
            if (!window.confirm("Supprimer ce repas et toutes ses analyses ?")) return;
            try {
                await apiFetch(`/api/meals/${meal.id}`, { method: "DELETE" });
                showToast("Repas supprimé.", "success");
                onUpdated(null);
                await Promise.all([loadMeals(), refreshTodayAndGoals(), loadEvolution(state.selectedDays)]);
            } catch (err) {
                showToast(err.message, "error");
            }
        });
    }
}

async function loadEvolution(days) {
    try {
        const evo = await apiFetch(`/api/nutrition/evolution?days=${days}`);
        el("evo-total-meals").textContent = String(evo.totalMeals);
        el("evo-total-calories").textContent = `${round1(evo.totalCalories)} kcal`;
        el("evo-avg-calories").textContent = `${round1(evo.averageDailyCalories)} kcal`;
        el("evo-avg-macros").textContent = `G ${round1(evo.averageDailyCarbsGrams)}g · L ${round1(evo.averageDailyLipidsGrams)}g · P ${round1(evo.averageDailyProteinsGrams)}g`;
        el("evo-avg-health").textContent = evo.averageHealthScore != null ? `${round1(evo.averageHealthScore)} / 10` : "—";

        renderCaloriesSvgChart(evo.dailyPoints, evo.goals?.targetCalories || 2000);
        renderTodayGoalsProgress(evo.dailyPoints?.[evo.dailyPoints.length - 1], evo.goals);
        renderEvolutionTable(evo.dailyPoints);

        const periodMeals = await apiFetch(`/api/meals?from=${evo.startDate}&to=${evo.endDate}`);
        renderPeriodMeals(periodMeals);
    } catch (err) {
        showToast(err.message, "error");
    }
}

function renderTodayGoalsProgress(todayPoint, goals) {
    const container = el("evo-today-goals-progress");
    if (!container || !todayPoint || !goals) return;

    const items = [
        { label: "Calories du jour", val: todayPoint.totalCalories, target: goals.targetCalories, unit: "kcal" },
        { label: "Glucides du jour", val: todayPoint.totalCarbsGrams, target: goals.targetCarbsGrams, unit: "g" },
        { label: "Lipides du jour", val: todayPoint.totalLipidsGrams, target: goals.targetLipidsGrams, unit: "g" },
        { label: "Protéines du jour", val: todayPoint.totalProteinsGrams, target: goals.targetProteinsGrams, unit: "g" }
    ];

    container.innerHTML = items.map((item) => {
        const pct = item.target > 0 ? Math.round((item.val / item.target) * 100) : 0;
        const clamped = Math.min(100, Math.max(0, pct));
        const overClass = pct > 105 ? "over" : "";
        return `
            <div class="goal-progress-card">
                <div class="goal-progress-head">
                    <span>${item.label}</span>
                    <strong>${round1(item.val)} / ${round1(item.target)} ${item.unit} (${pct}%)</strong>
                </div>
                <div class="progress-track">
                    <div class="progress-fill ${overClass}" style="width: ${clamped}%"></div>
                </div>
            </div>
        `;
    }).join("");
}

function renderPeriodMeals(meals) {
    const container = el("evo-period-meals");
    if (!container) return;
    if (!meals || !meals.length) {
        container.innerHTML = `<p class="muted">Aucun repas enregistré sur cette période.</p>`;
        return;
    }

    container.innerHTML = meals.map((meal) => {
        const cur = meal.currentAnalysis;
        return `
            <div class="evo-meal-chip" onclick="openMealDetail(${meal.id})">
                <img src="${escapeHtml(meal.imageUrl)}" alt="${escapeHtml(cur?.dishName || "Repas")}" loading="lazy">
                <div style="min-width:0;">
                    <div style="font-weight:600; white-space:nowrap; overflow:hidden; text-overflow:ellipsis;">
                        ${escapeHtml(cur?.dishName || "Plat")}
                    </div>
                    <div class="muted" style="font-size:0.78rem;">
                        ${formatDateTime(meal.consumedAt)} · <strong>${round1(cur?.calories || 0)} kcal</strong>
                    </div>
                </div>
            </div>
        `;
    }).join("");
}

function renderCaloriesSvgChart(points, targetCalories) {
    const container = el("calories-chart");
    if (!points || !points.length) {
        container.innerHTML = `<p class="muted">Aucune donnée à afficher.</p>`;
        return;
    }

    const width = Math.max(640, points.length * 44);
    const height = 220;
    const padLeft = 48;
    const padRight = 20;
    const padTop = 24;
    const padBottom = 34;
    const chartW = width - padLeft - padRight;
    const chartH = height - padTop - padBottom;

    const maxVal = Math.max(targetCalories * 1.15, ...points.map((p) => p.totalCalories), 500);
    const barStep = chartW / points.length;
    const barW = Math.min(28, Math.max(10, barStep * 0.58));

    const yFor = (val) => padTop + chartH - (val / maxVal) * chartH;
    const targetY = yFor(targetCalories);

    const bars = points.map((p, i) => {
        const x = padLeft + i * barStep + (barStep - barW) / 2;
        const y = yFor(p.totalCalories);
        const h = Math.max(2, padTop + chartH - y);
        const over = p.totalCalories > targetCalories * 1.05;
        const fill = p.mealCount === 0 ? "#dfe6e1" : (over ? "#e67e22" : "#1f7a53");
        const label = p.date.slice(5);
        const showLabel = points.length <= 14 || i % 2 === 0;
        const valueLabel = p.totalCalories > 0
            ? `<text x="${(x + barW / 2).toFixed(1)}" y="${Math.max(12, y - 5).toFixed(1)}" text-anchor="middle" font-size="10" font-weight="600" fill="#1b2620">${Math.round(p.totalCalories)}</text>`
            : "";
        return `
            <g>
                <rect x="${x.toFixed(1)}" y="${y.toFixed(1)}" width="${barW.toFixed(1)}" height="${h.toFixed(1)}" rx="4" fill="${fill}">
                    <title>${p.date} : ${round1(p.totalCalories)} kcal (${p.mealCount} repas)</title>
                </rect>
                ${valueLabel}
                ${showLabel ? `<text x="${(x + barW / 2).toFixed(1)}" y="${height - 10}" text-anchor="middle" font-size="10" fill="#5c6c63">${label}</text>` : ""}
            </g>
        `;
    }).join("");

    container.innerHTML = `
        <svg viewBox="0 0 ${width} ${height}" width="100%" height="220" role="img" aria-label="Graphique des calories quotidiennes">
            <line x1="${padLeft}" y1="${padTop + chartH}" x2="${width - padRight}" y2="${padTop + chartH}" stroke="#dfe6e1" />
            <line x1="${padLeft}" y1="${targetY.toFixed(1)}" x2="${width - padRight}" y2="${targetY.toFixed(1)}" stroke="#c0392b" stroke-dasharray="5,4" stroke-width="1.5" />
            <text x="${padLeft - 6}" y="${(targetY + 4).toFixed(1)}" text-anchor="end" font-size="10" fill="#c0392b">${Math.round(targetCalories)}</text>
            <text x="${padLeft - 6}" y="${padTop + chartH}" text-anchor="end" font-size="10" fill="#5c6c63">0</text>
            ${bars}
        </svg>
    `;
}

function renderEvolutionTable(points) {
    const tbody = el("evolution-table-body");
    tbody.innerHTML = points.slice().reverse().map((p) => `
        <tr>
            <td>${p.date}</td>
            <td>${p.mealCount}</td>
            <td><strong>${round1(p.totalCalories)} kcal</strong></td>
            <td>${round1(p.totalCarbsGrams)} g</td>
            <td>${round1(p.totalLipidsGrams)} g</td>
            <td>${round1(p.totalProteinsGrams)} g</td>
            <td>${round1(p.calorieGoalProgressPercent)}%</td>
            <td>${p.averageHealthScore != null ? `${round1(p.averageHealthScore)} / 10` : "—"}</td>
        </tr>
    `).join("");
}

async function apiFetch(url, options = {}) {
    const res = await fetch(url, options);
    if (res.status === 204) return null;

    const text = await res.text();
    const data = text ? JSON.parse(text) : null;
    if (!res.ok) {
        const msg = data?.details?.length
            ? `${data.message} (${data.details.join(" ; ")})`
            : (data?.message || `Erreur HTTP ${res.status}`);
        throw new Error(msg);
    }
    return data;
}

function healthTagHtml(score) {
    const cls = score >= 7 ? "tag-green" : (score >= 5 ? "tag-amber" : "tag-red");
    return `<span class="tag ${cls}">Santé ${score}/10</span>`;
}

function showToast(message, type = "info") {
    const container = el("toast-container");
    const toast = document.createElement("div");
    toast.className = `toast ${type}`;
    toast.textContent = message;
    container.appendChild(toast);
    setTimeout(() => toast.remove(), 4500);
}

function formatDateTime(iso) {
    if (!iso) return "";
    const d = new Date(iso);
    if (Number.isNaN(d.getTime())) return iso;
    return d.toLocaleString("fr-FR", {
        day: "2-digit",
        month: "2-digit",
        year: "numeric",
        hour: "2-digit",
        minute: "2-digit"
    });
}

function round1(val) {
    return Math.round((Number(val) || 0) * 10) / 10;
}

function escapeHtml(str) {
    return String(str ?? "")
        .replaceAll("&", "&amp;")
        .replaceAll("<", "&lt;")
        .replaceAll(">", "&gt;")
        .replaceAll('"', "&quot;")
        .replaceAll("'", "&#39;");
}
