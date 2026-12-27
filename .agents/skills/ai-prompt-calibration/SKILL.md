---
name: ai-prompt-calibration
description: Calibrate and iterate on AI recipe step standardization, ingredient cleanup, visual plating briefs, and dish photography prompts before bulk generation.
---

# Skill: AI Recipe Prompt & Image Calibration

Use this skill whenever you need to:
1. Tune text standardization prompts (`RecipeStepPromptBuilder`), ingredient cleanup, or `RecipeImageBrief` generation before running a bulk batch.
2. Tune dish photography prompts (`RecipeImagePromptBuilder`) or category framing/scale cues before running `:recipe-pipeline:generateImages`.
3. Re-calibrate outputs after changing text or image models/providers, or when onboarding a new recipe source/cuisine with unusual formatting or plating.

*(To actually process batches of `RAW` drafts offline at \$0 API cost, use [`../offline-step-generation/SKILL.md`](../offline-step-generation/SKILL.md) instead.)*

---

## Key Code & Portal Files

- **Text & ingredient prompt + JSON schema:** `backend-core/src/main/kotlin/app/purecipes/backend/ai/recipe/RecipeStepPromptBuilder.kt`
- **Dish photo prompt + category/scale rules:** `backend-core/src/main/kotlin/app/purecipes/backend/ai/recipe/RecipeImagePromptBuilder.kt`
- **Validation guardrails:** `backend-core/src/main/kotlin/app/purecipes/backend/ai/recipe/RecipeGenerationValidator.kt`
- **Calibration contact-sheet generator:** `backend-core/src/main/kotlin/app/purecipes/backend/ai/recipe/RecipeImageGenerationService.kt`
- **Local review & manual brief editing:** `tools/admin-portal` (`./gradlew :tools:admin-portal:run`)

---

## Hard Constraints

1. **Keep the pipeline 100% clean-room.** Never feed scraped third-party images to an AI model to describe or recreate them, and never pass raw third-party prose headnotes into generation prompts.
2. **Preserve `raw_ingredients_json` and `raw_instruction_steps_json`.** Standardized outputs belong in `generated_ingredients_json`, `generated_instruction_steps_json`, and `ai_image_brief_json`.
3. **Always run step standardization before image calibration** on target drafts so `ai_image_brief_json` (`heroIngredients`, `platingNotes`, `portionScale`) is populated and drives the dish photo prompt.
4. **Never use `sudo` to connect to local Postgres.** Use:
   `PGPASSWORD=postgres psql -h localhost -U postgres -d purecipes`

---

## Playbook 1: Calibrate Step, Ingredient & Plating-Brief Generation

1. **Dry-run first** to confirm which drafts will be processed:
   ```bash
   ./gradlew :recipe-pipeline:generateSteps -PgenSteps.limit=5 -PgenSteps.dryRun=true
   ```
2. **Generate on a small diverse sample** (or a specific tricky draft such as a stuffed appetizer, baked dessert, or ingredient-heavy dish):
   ```bash
   # Single draft (overwrite existing output during iteration):
   ./gradlew :recipe-pipeline:generateSteps -PgenSteps.draftId=1 -PgenSteps.regenerate=true

   # Small batch:
   ./gradlew :recipe-pipeline:generateSteps -PgenSteps.limit=6 -PgenSteps.regenerate=true
   ```
3. **Inspect side-by-side raw vs. standardized outputs** in PostgreSQL (or in `admin-portal`):
   ```bash
   PGPASSWORD=postgres psql -h localhost -U postgres -d purecipes -c "
   SELECT id, raw_title, generated_title,
          ai_validation_warnings_json,
          ai_image_brief_json
   FROM recipe_drafts
   WHERE generated_instruction_steps_json IS NOT NULL
   ORDER BY updated_at DESC
   LIMIT 10;
   "
   ```
4. **Evaluate against the Text & Ingredient Rubric:**
   - **Ingredients:** Exact same item count, quantities, units, and prep notes as raw; brand/sponsor/marketing fluff stripped (e.g. `"California walnuts"` -> `"walnuts"`, `"cans canned tomato sauce"` -> `"cans tomato sauce"`); spelling normalized (`"portabella"` -> `"portobello"`); culinary-distinct varieties preserved.
   - **Steps:** Calm, direct, verb-first Purecipes house voice; crisp 1–3 steps for simple recipes and 4–8 for standard dishes (no padding); does not robotically repeat full measurements inline unless divided across steps; uses consistent short-form units (`tbsp`, `tsp`, `fl oz`, `oz`, `lb`, `g`, `kg`, `ml`, `l`) and brief visual/tactile doneness cues.
   - **Food safety & hygiene:** Safe internal temperatures/doneness cues for raw poultry, ground meat, pork, and seafood; zero publisher/chef/sponsor leaks; low raw text overlap.
   - **Visual Plating Brief (`ai_image_brief_json`):** Lists all signature finished-dish elements (including late-list wraps, cheeses, sauces, and garnishes) and gives a single-serving `portionScale` (unless the dish is a whole centerpiece like a loaf, cake, giant roll, or shareable platter). Never write `"from a batch of N"` / `"from a N-serving batch"` in `portionScale`.
5. If systematic issues appear, adjust `RecipeStepPromptBuilder.kt` or `RecipeGenerationValidator.kt`, add a regression unit test, and re-run on the same draft IDs.

---

## Playbook 2: Calibrate Dish Photography (`calibrateImages`)

1. **Dry-run first** to verify category selection and exact prompts:
   ```bash
   ./gradlew :recipe-pipeline:calibrateImages -Pcalibrate.count=12 -Pcalibrate.dryRun=true
   ```
2. **Run a live calibration batch** (writes WebP files, `calibration-manifest.json`, and an HTML contact sheet):
   ```bash
   ./gradlew :recipe-pipeline:calibrateImages -Pcalibrate.count=12 -Pcalibrate.outputDir=build/image-calibration
   ```
   Optional overrides:
   - `-Pcalibrate.model=<model-id>`
   - `-Pcalibrate.imageSize=1K`
   - `-Pcalibrate.aspectRatio=4:3`
   - `-Pcalibrate.thinkingLevel=low`
3. **Inspect the contact sheet** at `build/image-calibration/index.html` (and `build/image-calibration/calibration-manifest.json`).
4. **Evaluate against the Visual Rubric:**
   - **Hero accuracy:** Every signature visual ingredient (proteins, wraps like bacon, toppings, sauces, garnishes) is clearly visible—no missing components.
   - **Realistic scale & proportions:** Bite-sized appetizers (e.g. stuffed jalapeños, meatballs, sliders) and handhelds render at true human scale, not oversized hero props.
   - **Category framing:** Correct vessel and angle (e.g. platter for finger food, bowl for soup/curry, shallow bowl for pasta/salad, small plate for dessert).
   - **Single serving vs. whole dish:** Default to **one serving vessel with one individual serving** (e.g. one bowl of pasta, 2–3 cookies on a small plate). Only show the whole finished dish when it is genuinely presented whole (e.g. loaf of bread, giant cinnamon roll, cake/pie, or shareable appetizer platter). Never render a large serving bowl/baking sheet alongside a second smaller plate/bowl.
   - **No raw table props:** Only the finished, ready-to-eat dish appears on the serving vessel—no scattered raw/uncooked ingredients or prep bowls on the table unless explicitly served as a separate accompaniment (e.g., dipping sauce, lime wedge, side bread).
   - **Natural daylight & candid realism:** Soft, even natural daylight with open/lifted shadows (no harsh dark shadows or artificial studio lighting), subtle natural imperfections (asymmetrical plating, uneven browning, stray crumb), muted true-to-life color, and varied surfaces/linens/dishware/angles across cuisines and meal types. Zero text/watermarks/logos/hands/clutter.
5. **Single-draft edge cases:** For novelty dishes (e.g. holiday-shaped items), edit the **AI Visual Plating Brief** directly in `admin-portal` and click **Regenerate Image** rather than over-specializing global prompt rules.

---

## Mandatory Completion Checklist

After any prompt, category, or validator edit:
- [ ] Reformat touched Kotlin files with the project code style.
- [ ] Run affected unit tests and Detekt:
  ```bash
  ./gradlew :backend-core:test :recipe-pipeline:test :tools:admin-portal:test detektAll
  ```
- [ ] Confirm `git status` does not include temporary `build/image-calibration/` artifacts.
