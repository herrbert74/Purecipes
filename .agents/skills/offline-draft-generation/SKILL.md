---
name: offline-draft-generation
description: Standardize recipe_drafts titles, descriptions, ingredients, steps, and image briefs offline at $0 API cost using exportDraftPrompts and importGeneratedDrafts.
---

# Skill: Offline Draft Generation (Step 2a — \$0 API Cost)

Use this skill whenever the user wants to run Step 2a (`recipe_drafts` text, ingredient, and `imageBrief` standardization) inside **Antigravity** or **Cursor** instead of calling the paid Gemini API (`:recipe-pipeline:generateDraftContent`).

---

## Hard Constraints

1. **Keep it clean-room.** Never copy or paraphrase raw third-party prose or headnotes; only work from the exported `factualPrompt` in the batch JSON file.
2. **Preserve `raw_ingredients_json`.** Only write standardized ingredients into `content.ingredientGroups` in the output JSON; never alter the raw database columns.
3. **Never drop or invent ingredients.** Every exported ingredient item must appear in `content.ingredientGroups` with the same group structure, item count, order, quantities, units, preparation notes, `requirement`, and `alternativeGroupKey`.
4. **Preserve real cooking steps roughly 1-to-1.** Remove fluff, identifiable terms, personal voice, syntax errors, typos, headers, duplicate numbering, and off-topic notes — and rewrite each real cooking step freshly in Purecipes' house voice. Never compress whole sub-recipes (like pastry or sauce) into one paragraph, and never pad simple recipes.
5. **Always run `--dry-run` before importing live**, and report any `FAILED` drafts or `WARN` validation messages to the user.

---

## Playbook

### 1. Export a batch of `RAW` drafts
Pick a manageable batch size (25–50 drafts per run works well for consistent quality):
```bash
./gradlew :recipe-pipeline:exportDraftPrompts \
  -PexportDrafts.limit=50 \
  -PexportDrafts.output=build/step-prompts/batch.json
```
Optional flags:
- `-PexportDrafts.draftId=<id>` — export one specific draft
- `-PexportDrafts.regenerate=true` — include drafts that already have generated content

If `exportedCount` is `0`, stop and report that there are no matching drafts to process.

### 2. Generate `build/step-prompts/batch-output.json`
Read `build/step-prompts/batch.json`. Follow its `systemInstruction` **verbatim** for every item in `items` and write a JSON file matching:
```json
{
  "items": [
    {
      "draftId": 1,
      "content": {
        "title": "Clean dish title",
        "description": "Crisp 1-2 sentence description.",
        "ingredientGroups": [
          {
            "name": "",
            "ingredients": [
              { "text": "1/2 cup walnuts, coarsely chopped", "requirement": "REQUIRED" }
            ]
          }
        ],
        "steps": [
          "Concise step 1."
        ],
        "imageBrief": {
          "heroIngredients": ["finished-dish visual elements including assembly"],
          "platingNotes": "1-2 sentences describing only the finished plated dish.",
          "portionScale": "Short phrase with realistic human-scale proportions."
        }
      }
    }
  ]
}
```
*(A top-level JSON array `[ { "draftId": ..., "content": { ... } } ]` is also accepted.)*

Quality checks before importing:
- Brand/sponsor/marketing qualifiers stripped (e.g., `"California walnuts"` -> `"walnuts"`, `"cans canned tomato sauce"` -> `"cans tomato sauce"`).
- Spelling normalized (e.g., `"portabella"` -> `"portobello"`), culinary-distinct varieties preserved.
- Kosher salt normalized to fine/table `salt` (do **not** strip `Diamond Crystal` / `Morton` without converting volume):
  - `Diamond Crystal kosher salt` -> `1/2x` volume as `salt` (e.g., `2 tsp Diamond Crystal kosher salt` -> `1 tsp salt`).
  - Paired `Diamond Crystal` + `Morton` kosher salt lines for the same use -> collapse into **one** `salt` line using `1/2x` the `Diamond Crystal` amount (do not leave two salt lines).
  - Multiple converted `salt` lines within the same ingredient group -> merge them into **one** summed `salt` line marked `divided` (e.g., `1 tsp salt, divided`), keeping each step's exact sub-amount explicit.
  - Standalone `Morton kosher salt` (no Diamond Crystal pair) -> `3/4x` volume as `salt`.
  - Keep distinct finishing salts (flaky sea salt, Maldon, fleur de sel) as written, and match any explicit salt measurements in `steps`.
- Exact same ingredient count and quantities/units as the exported prompt (except collapsed Diamond Crystal/Morton salt pairs), and `name: ""` when the input has no section heading (never invent `"Ingredients"` or `"Main"`).
- Consistent short-form units in both ingredients and steps: `tbsp`, `tsp`, `fl oz`, `oz`, `lb`, `g`, `kg`, `ml`, `l` (space between number and unit, no trailing periods). Keep `cup`, `clove`, `slice`, `can`, `pinch` as words; keep container weights like `1 (14 oz) can` and avoid redundant dual conversions like `2 tbsp (30 ml)`.
- Every listed ingredient referenced in `steps`.
- Real cooking steps preserved roughly 1-to-1 in order (no fluff, identifiable terms, syntax errors, typos, or off-topic notes; no compressing whole sub-recipes into one step or padding simple recipes), starting every step with a direct imperative verb (avoid `"In a large bowl, use a..."` throat-clearing) and using consistent house phrasing (`"Heat the oven to..."`, `"Heat the <fat> in a <pan> over <heat> heat."`, `"Season with salt and black pepper."`, `"Let rest for <time> before serving."` / `"Cool completely on a wire rack before slicing."`).
- Food-safety internal temperatures/doneness cues included for raw poultry (74°C / 165°F), ground meat (71°C / 160°F), pork (63°C / 145°F), and seafood (63°C / 145°F).
- `imageBrief.platingNotes` describes only the finished plated dish on a single serving vessel (no scattered raw ingredients, second bowls, or background pots/pans).
- `imageBrief.portionScale` defaults to **one individual serving** (e.g. `"1 individual shallow bowl of pasta"`, `"2 to 3 cookies on a small plate"`, `"3 to 4 sliced pork tenderloin medallions on an individual dinner plate"`). Only describe the whole dish when it is genuinely presented whole (e.g. a loaf of bread, a giant cinnamon roll, or a whole cake/pie), and reserve a **serving platter** strictly for shareable bite-sized appetizers/finger foods—never for sliced or portioned entrées. **Never** mention total batch yield or write `"from a batch of N"` / `"from a N-serving batch"` (image models will render duplicate bowls/trays).

### 3. Dry-run validate
```bash
./gradlew :recipe-pipeline:importGeneratedDrafts \
  -PimportDrafts.input=build/step-prompts/batch-output.json \
  -PimportDrafts.dryRun=true
```
Fix any `FAILED` items or `ERROR`-level validation warnings (`INGREDIENT_MISMATCH`, `MISSING_INGREDIENT`, `FOOD_SAFETY`, `PUBLISHER_OR_CELEBRITY`) in `batch-output.json` and re-run dry-run until clean.

### 4. Import into PostgreSQL
Set `-PimportDrafts.model=antigravity` or `-PimportDrafts.model=cursor` as a free-text provenance label recorded in `recipe_drafts.ai_text_model` (this does **not** call any CLI or API):
```bash
./gradlew :recipe-pipeline:importGeneratedDrafts \
  -PimportDrafts.input=build/step-prompts/batch-output.json \
  -PimportDrafts.model=antigravity
```

### 5. Report summary
Report:
- Total drafts imported (`scanned`, `imported`, `failed`, `warnings`)
- Any remaining `WARN` items needing human review in `admin-portal`
- Confirm `build/step-prompts/` files are gitignored / not staged for commit.
