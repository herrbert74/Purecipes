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
4. `GEMINI_API_KEY` environment variable plus `cwebp` or Python Pillow (`PIL`) for Step 2 AI generation and WebP compression.

---

## The 6 Steps (Run in Order)

### Step 1: Scrape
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

#### Alternative to Step 1: Seed Staging Table from Existing Legacy Recipes
Instead of scraping new URLs, populate `recipe_drafts` from existing `LEGACY_SCRAPED` rows in `recipes` (linked via `published_recipe_id` for in-place conversion in #459/#460). Idempotent; skips recipes that already have a draft:

```bash
./gradlew :recipe-pipeline:seedDrafts
# Optional flags:
# -PseedDrafts.dryRun=true
# -PseedDrafts.limit=25
# -PseedDrafts.minRecipeId=1 -PseedDrafts.maxRecipeId=500
```

### Step 2: AI Step Standardization & Self-Hosted Dish Images (Optional for Open-Source Sources with Photos)
Generates original Purecipes-style titles, descriptions, standardized steps (with automated validation checks), and self-hosted compressed WebP dish photos (~50–80 KB) for staged `recipe_drafts` (or `OPEN_SOURCE` recipes missing photos). Requires `GEMINI_API_KEY` in the environment (plus `cwebp` or Python Pillow). Defaults to `gemini-4-neon` for text and `gemini-nano-banana-3` (`1K`, `4:3`, `MINIMAL` thinking) for dish photography. All runs are resumable and skip already-generated items unless `force=true`.

```bash
# 1. Calibrate food-photography style on 10-15 diverse dishes (writes WebP + index.html contact sheet)
./gradlew :recipe-pipeline:calibrateImages -Pcalibrate.count=12 -Pcalibrate.outputDir=build/image-calibration
# Optional: -Pcalibrate.dryRun=true -Pcalibrate.model=gemini-nano-banana-3

# 2. Generate standardized Purecipes titles, descriptions, steps, and automated validation warnings
./gradlew :recipe-pipeline:generateSteps -PgenSteps.limit=25
# Optional flags:
# -PgenSteps.draftId=42          # On-demand single-draft trigger
# -PgenSteps.batchApi=true       # Use Gemini Batch API (50% lower bulk cost)
# -PgenSteps.force=true          # Regenerate already-generated drafts
# -PgenSteps.dryRun=true
# -PgenSteps.model=gemini-4-neon

# 3. Generate compressed WebP dish photos (~50-80 KB) saved to PURECIPES_UPLOAD_DIR (uploads/recipes)
./gradlew :recipe-pipeline:generateImages -PgenImages.limit=25
# Optional flags:
# -PgenImages.target=drafts|open-source   # Default: drafts; open-source backfills OPEN_SOURCE recipes without photos
# -PgenImages.draftId=42                  # On-demand single-draft trigger
# -PgenImages.recipeId=101                # On-demand single OPEN_SOURCE recipe trigger
# -PgenImages.outputDir=/var/www/uploads/recipes
# -PgenImages.publicBaseUrl=https://api.purecipes.app
# -PgenImages.force=true
# -PgenImages.dryRun=true
# -PgenImages.model=gemini-nano-banana-3

# 4. Review, edit, regenerate on demand, and Approve & Publish locally (recipe_drafts -> local recipes)
./gradlew :tools:editorial-portal:run
# Opens at http://127.0.0.1:8090/drafts (override with PURECIPES_PORTAL_HOST / PURECIPES_PORTAL_PORT)
```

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
