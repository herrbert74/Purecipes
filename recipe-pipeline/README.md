# Purecipes Recipe Pipeline (`:recipe-pipeline`)

Single entry point for the 6-step offline recipe ingestion workflow. Excluded from `:backend:shadowJar` (never ships to production).

Private decision/cache data lives in `backend/data/ingredients/` (`herrbert74/purecipes-ingredients-data`):
- `parsed-lines.tsv` — deterministic cache of `ingredient-parser-nlp` outputs (Step 3)
- `names.tsv` — verified USDA + pantry pins (Step 4)
- `line-overrides.tsv` — single-recipe exceptions (typos, headings, notes; highest precedence)
- `lines.tsv` — corpus regression snapshot

Precedence chain:
```text
line-overrides.tsv  ──►  parsed-lines.tsv (NLP cache)  ──►  legacy Kotlin fallback
```

---

## Prerequisites

1. Python 3 with both scrapers and NLP parser installed:
   ```bash
   python3 -m pip install recipe-scrapers ingredient-parser-nlp
   ```
2. Local PostgreSQL (`purecipes`) running.
3. Local Universal Sentence Encoder v4 model unpacked at `.use_v4/` (for Step 4 suggestions and Step 5 enrichment; see [`../backend/INGREDIENTS.md`](../backend/INGREDIENTS.md#2-local-universal-sentence-encoder-v4-model-use_v4)).
4. An AI API key for Step 2 generation (`GEMINI_API_KEY` for text/default images, `OPENROUTER_API_KEY` for OpenRouter images, or `GAMMA_API_KEY` for Gamma images; optionally set `IMAGE_PROVIDER=gemini|openrouter|gamma`) plus `cwebp` or Python Pillow (`PIL`) for WebP compression.

---

## The 6 Steps (Run in Order)

### Step 1: Seed Staging Table from Existing Legacy Recipes
Populate `recipe_drafts` from existing `LEGACY_SCRAPED` rows in `recipes` (linked via `published_recipe_id` for in-place conversion in #459/#460). Idempotent; skips recipes that already have a draft:

```bash
./gradlew :recipe-pipeline:seedDrafts
# Optional flags:
# -PseedDrafts.dryRun=true
# -PseedDrafts.limit=25
# -PseedDrafts.minRecipeId=1 -PseedDrafts.maxRecipeId=500
```

**Live recipe content states (`recipes.content_status`):**
- `LEGACY_SCRAPED` — Older scraped recipe imported directly into `recipes`; excluded from public release sync until converted through staging and published.
- `OPEN_SOURCE` — Open-licensed or public-domain recipe safe for public release (can be backfilled with generated dish images via `-PgenImages.target=open-source`).
- `APPROVED` — Editor-reviewed and published from `recipe_drafts` with original Purecipes text and self-hosted imagery; included in public release sync.
- `USER_CREATED` — Recipe created directly by an app user (`created_by_user_id IS NOT NULL`); included in public release status checks.

#### Legacy / Alternative to Step 1: Scrape New URLs
Fetch recipe HTML via `recipe-scrapers`, save raw JSON to `~/Purecipes/recipeoutput/recipes`, and insert into local Postgres. By default, `scrape` writes to the `recipe_drafts` staging table (`-Pscrape.target=staging`) so raw third-party text/images never enter the live `recipes` table directly. Pass `-Pscrape.target=direct` (and optionally `-Pscrape.contentStatus=OPEN_SOURCE`) to bypass staging for open-licensed or public-domain sources:

```bash
./gradlew :recipe-pipeline:scrape -Pscrape.site=allrecipes -Pscrape.outputDir=~/Purecipes/recipeoutput -Pscrape.urlsFile=~/Purecipes/recipesurls/allrecipes.txt
./gradlew :recipe-pipeline:scrape -Pscrape.site=bonappetit -Pscrape.outputDir=~/Purecipes/recipeoutput -Pscrape.urlsFile=~/Purecipes/recipesurls/bonappetit.txt
./gradlew :recipe-pipeline:scrape -Pscrape.site=epicurious -Pscrape.outputDir=~/Purecipes/recipeoutput -Pscrape.urlsFile=~/Purecipes/recipesurls/epicurious.txt
./gradlew :recipe-pipeline:scrape -Pscrape.site=foodnetwork -Pscrape.outputDir=~/Purecipes/recipeoutput -Pscrape.urlsFile=~/Purecipes/recipesurls/foodnetwork.txt
./gradlew :recipe-pipeline:scrape -Pscrape.site=mob -Pscrape.outputDir=~/Purecipes/recipeoutput -Pscrape.urlsFile=~/Purecipes/recipesurls/mob.txt
./gradlew :recipe-pipeline:scrape -Pscrape.site=seriouseats -Pscrape.outputDir=~/Purecipes/recipeoutput -Pscrape.urlsFile=~/Purecipes/recipesurls/seriouseats.txt
./gradlew :recipe-pipeline:scrape -Pscrape.site=natashasbaking -Pscrape.outputDir=~/Purecipes/recipeoutput -Pscrape.urlsFile=~/Purecipes/recipesurls/natashasbaking.txt
./gradlew :recipe-pipeline:scrape -Pscrape.site=breadtopia -Pscrape.outputDir=~/Purecipes/recipeoutput -Pscrape.urlsFile=~/Purecipes/recipesurls/breadtopia.txt
./gradlew :recipe-pipeline:scrape -Pscrape.site=greatbritishrecipes -Pscrape.outputDir=~/Purecipes/recipeoutput -Pscrape.urlsFile=~/Purecipes/recipesurls/greatbritishrecipes.txt
./gradlew :recipe-pipeline:scrape -Pscrape.site=bbcfood -Pscrape.outputDir=~/Purecipes/recipeoutput -Pscrape.urlsFile=~/Purecipes/recipesurls/bbcfood.txt
./gradlew :recipe-pipeline:scrape -Pscrape.site=bbcgoodfood -Pscrape.outputDir=~/Purecipes/recipeoutput -Pscrape.urlsFile=~/Purecipes/recipesurls/bbcgoodfood.txt
./gradlew :recipe-pipeline:scrape -Pscrape.site=jamieoliver -Pscrape.outputDir=~/Purecipes/recipeoutput -Pscrape.urlsFile=~/Purecipes/recipesurls/jamieoliver.txt
./gradlew :recipe-pipeline:scrape -Pscrape.site=paulhollywood -Pscrape.outputDir=~/Purecipes/recipeoutput -Pscrape.urlsFile=~/Purecipes/recipesurls/paulhollywood.txt
# Optional flags:
# -Pscrape.target=staging|direct (default: staging)
# -Pscrape.contentStatus=LEGACY_SCRAPED|OPEN_SOURCE|APPROVED (default: LEGACY_SCRAPED; used with direct)
# -Pscrape.maxUrls=50
# -Pscrape.parseNlp=false
# -Pscrape.calculateNutrition=false
```

### Step 2: AI Step Standardization & Self-Hosted Dish Images (Optional for Open-Source Sources with Photos)
Generates original Purecipes-style titles, descriptions, standardized ingredients and steps (with automated validation checks), visual plating briefs (`ai_image_brief_json`), and self-hosted compressed WebP dish photos (~50–80 KB) for staged `recipe_drafts` (or `OPEN_SOURCE` recipes missing photos). Text defaults to `gemini-2.5-flash-lite` (`MINIMAL` thinking via `GEMINI_API_KEY`). Images default to `gemini-nano-banana-3` (`1K`, `4:3`, `MINIMAL` thinking), with optional `openrouter` (`OPENROUTER_API_KEY`, default `google/gemini-2.5-flash-image`) and `gamma` (`GAMMA_API_KEY`, default `slide` preset) providers selected via `--provider` / Gradle property or `IMAGE_PROVIDER`. All runs are resumable and skip already-generated items unless `regenerate=true`.

```bash
# 2a. [Optional] Calibrate food-photography style on 10-15 diverse dishes (writes WebP + index.html contact sheet)
#     Only needed when testing a new image model/provider or adjusting photography prompts.
./gradlew :recipe-pipeline:calibrateImages -Pcalibrate.count=12 -Pcalibrate.outputDir=build/image-calibration
# Optional flags:
# -Pcalibrate.provider=gemini|openrouter|gamma   # Default: IMAGE_PROVIDER env var or gemini
# -Pcalibrate.dryRun=true
# -Pcalibrate.model=gemini-nano-banana-3
# Examples:
# ./gradlew :recipe-pipeline:calibrateImages -Pcalibrate.provider=openrouter -Pcalibrate.count=12
# ./gradlew :recipe-pipeline:calibrateImages -Pcalibrate.provider=gamma -Pcalibrate.count=12

# 2b. [Recommended — $0 API cost via Antigravity or Cursor] Export prompts, process offline, and import results
#     Agent skill/playbook: .agents/skills/offline-step-generation/SKILL.md
./gradlew :recipe-pipeline:exportStepPrompts -PexportSteps.limit=50 -PexportSteps.output=build/step-prompts/batch.json
# Optional: -PexportSteps.draftId=42 -PexportSteps.regenerate=true
# Have Antigravity/Cursor produce JSON matching { "items": [{ "draftId": ..., "content": { ... } }] } (or a JSON array)
./gradlew :recipe-pipeline:importGeneratedSteps -PimportSteps.input=build/step-prompts/batch-output.json -PimportSteps.model=antigravity
# Optional: -PimportSteps.dryRun=true

# 2b (alternative — paid Gemini API). Generate standardized titles, descriptions, ingredients, steps, image briefs, and warnings
./gradlew :recipe-pipeline:generateSteps -PgenSteps.limit=25 -PgenSteps.batchApi=true
# Optional flags:
# -PgenSteps.draftId=42                   # On-demand single-draft trigger
# -PgenSteps.batchApi=true                # Use Gemini Batch API (50% lower bulk cost; included above by default)
# -PgenSteps.regenerate=true              # Regenerate already-generated drafts
# -PgenSteps.dryRun=true
# -PgenSteps.model=gemini-2.5-flash-lite  # Default (override e.g. with gemini-4-neon if needed)

# 2c. Generate compressed WebP dish photos (~50-80 KB) saved to PURECIPES_UPLOAD_DIR (uploads/recipes)
./gradlew :recipe-pipeline:generateImages -PgenImages.limit=25
# Optional flags:
# -PgenImages.target=drafts|open-source          # Default: drafts; open-source backfills OPEN_SOURCE recipes without photos
# -PgenImages.provider=gemini|openrouter|gamma   # Default: IMAGE_PROVIDER env var or gemini
# -PgenImages.draftId=42                         # On-demand single-draft trigger
# -PgenImages.recipeId=101                       # On-demand single OPEN_SOURCE recipe trigger
# -PgenImages.outputDir=/var/www/uploads/recipes
# -PgenImages.publicBaseUrl=https://api.purecipes.app
# -PgenImages.regenerate=true
# -PgenImages.dryRun=true
# -PgenImages.model=gemini-nano-banana-3
# Example with OpenRouter:
# ./gradlew :recipe-pipeline:generateImages -PgenImages.provider=openrouter -PgenImages.limit=100

# 2d. Review, edit, regenerate on demand, and Approve & Publish locally (recipe_drafts -> local recipes)
./gradlew :tools:admin-portal:run
# Opens at http://127.0.0.1:8090/drafts (override with PURECIPES_PORTAL_HOST / PURECIPES_PORTAL_PORT / IMAGE_PROVIDER)
```

**Staging draft states (`recipe_drafts.status`):**
- `RAW` — Newly scraped or seeded from a legacy recipe; no AI-standardized steps have been generated yet.
- `AI_GENERATED` — AI step standardization has run (generating title, description, standardized ingredients, steps, and visual plating brief), awaiting human review.
- `IN_REVIEW` — Saved with editor changes in `admin-portal` while review is still in progress.
- `APPROVED` — Marked approved in `admin-portal` (held in staging until published in batch or individually).
- `PUBLISHED` — Published into the local `recipes` table (linked via `published_recipe_id`) and skipped by future AI generation batches.
- `REJECTED` — Rejected during editorial review; skipped by AI generation batches and excluded from publishing.

### Step 3: Parse Ingredients (`ingredient-parser-nlp`)
Parse any uncached raw scraped ingredient lines via `recipe-pipeline/python/parse_ingredients.py` and write deterministic rows into `backend/data/ingredients/parsed-lines.tsv`:

```bash
./gradlew :recipe-pipeline:parse
# Optional filters:
# -Pparse.minRecipeId=1637 -Pparse.maxRecipeId=1686
# -Pparse.dryRun=true
# -Pparse.force=true
```

### Step 4: Review & Pin
Generate candidate USDA + pantry matches, review and pin them (manually or with an AI agent using [`.agents/skills/ingredient-matching/SKILL.md`](../.agents/skills/ingredient-matching/SKILL.md)), recalculate nutrition, and verify 0 snapshot diff:

```bash
# 4a. Generate suggestions for unmatched names
./gradlew :recipe-pipeline:suggest -Psuggest.scope=unmatched

# 4b. Review backend/data/ingredients/suggestions.tsv, mark verified rows pinned, then accept:
./gradlew :recipe-pipeline:suggest -Psuggest.accept=true

# 4c. Recalculate nutrition, update snapshots, and verify 0 diff
./gradlew :recipe-pipeline:calculateNutrition -Pnutrition.allRecipes=true
./gradlew :recipe-pipeline:snapshot
./gradlew :recipe-pipeline:diffSnapshot
```

Commit and push `parsed-lines.tsv`, `names.tsv`, `lines.tsv`, and `line-overrides.tsv` inside `backend/data/ingredients/`.

### Step 5: Enrich Metadata
Fill missing `cuisine`, `meal_type`, `difficulty`, `cooking_method`, `calorie_range`, and `dietary_preferences` using `.use_v4/` (see [`../backend/ENRICHMENT.md`](../backend/ENRICHMENT.md)):

```bash
./gradlew :recipe-pipeline:enrich
```

### Step 6: Release Sync
Replicate local results to the production/release database over the SSH tunnel (full runbook in [`../backend/RELEASE-DATA-SYNC.md`](../backend/RELEASE-DATA-SYNC.md) — no Python required on release):

```bash
# With SSH tunnel open and PURECIPES_DB_* + PGPASSWORD exported:
./gradlew :recipe-pipeline:syncCatalogue

# Preferred local-first flow for portal-approved & open-source recipes + approved WebP images:
./gradlew :recipe-pipeline:syncApprovedRecipes \
  -PsyncRecipes.publicBaseUrl=https://api.purecipes.app \
  -PsyncRecipes.imageManifest=build/approved-images.txt
rsync -av --files-from=build/approved-images.txt backend/uploads/recipes/ \
  "${PURECIPES_VPS_SSH_TARGET}:${PURECIPES_VPS_UPLOAD_DIR:-/var/www/uploads/recipes}/"

# Legacy/direct JSON import flow (open-source or raw JSON without portal review):
./gradlew :recipe-pipeline:importJson
# Optional flags:
# -PimportJson.target=direct|staging (default: direct)
# -PimportJson.contentStatus=LEGACY_SCRAPED|OPEN_SOURCE|APPROVED (default: LEGACY_SCRAPED)
./gradlew :recipe-pipeline:rebuild
./gradlew :recipe-pipeline:diffSnapshot
./gradlew :recipe-pipeline:enrich
```
