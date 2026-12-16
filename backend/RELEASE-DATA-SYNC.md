# Publishing Scraped Recipes to Release Database

Idempotent workflow to publish newly scraped recipes, ingredient pins, and nutrition catalogue rows from localhost to the release database over an SSH tunnel while preserving existing `recipes.id` and `nutrition_foods.id` values, user favorites, and cookbooks.

---

## 0. Preconditions

1. **Deploy the latest backend first** if `SchemaSql.kt` or `Db.ensureSchema()` changed, so any new columns or tables exist before syncing data.
2. **Finish local review and pinning first** ([`INGREDIENTS.md` Workflow 1](INGREDIENTS.md#workflow-1-after-scraping-new-recipes)): local `names.tsv`, `lines.tsv`, and `line-overrides.tsv` must be up to date (`./gradlew diffIngredientSnapshot` exits `0` against local Postgres).

---

## 1. Tunnel & Environment Setup

### Open SSH Tunnel (Terminal 1)
Keep this running in a separate terminal:
```bash
ssh -N -L 15432:localhost:5432 "${PURECIPES_VPS_SSH_TARGET}"
```
*(Set `PURECIPES_VPS_SSH_TARGET` to `<ssh-user>@<vps-host>` in your local shell profile).*

### Connection Environment (Terminal 2)
Both `psql`/`pg_dump` (which read `PGPASSWORD`) and the backend Gradle tasks (which read `PURECIPES_DB_*`) require the release database credentials:
```bash
export PURECIPES_DB_URL="jdbc:postgresql://localhost:15432/purecipes"
export PURECIPES_DB_USER="<RELEASE_DB_USER>"
export PURECIPES_DB_PASSWORD="<RELEASE_DB_PASSWORD>"
export PGPASSWORD="${PURECIPES_DB_PASSWORD}"
```

Verify the tunnel connection:
```bash
psql -h localhost -p 15432 -U "$PURECIPES_DB_USER" -d purecipes -c "SELECT count(*) FROM recipes;"
```

---

## 2. Backup the Release Database

```bash
pg_dump -h localhost -p 15432 -U "$PURECIPES_DB_USER" -d purecipes -Fc \
  -f ~/Purecipes/vps/var/backups/purecipes-full-$(date +%Y%m%d).dump
```

---

## 3. Synchronize Nutrition Catalogue (`nutrition_foods`, `nutrition_food_aliases`, `nutrition_food_measures`)

Ingredient pins in `names.tsv` bind to `(source_name, source_id)` rather than serial `nutrition_foods.id` values, while recipe nutrition calculation also relies on `nutrition_food_aliases` and household gram weights in `nutrition_food_measures`.

With the SSH tunnel from Step 1 open and `PURECIPES_DB_*` exported in Terminal 2, `syncNutritionCatalogue` connects to both your local Postgres (`localhost:5432`, user `postgres`) and the release database over the SSH tunnel (`localhost:15432`), syncing all three tables and remapping `food_id` foreign keys automatically while preserving existing release `nutrition_foods.id` rows:

```bash
# Preview changes first (optional)
./gradlew syncNutritionCatalogue -PnutritionSync.dryRun=true

# Apply catalogue sync to release
./gradlew syncNutritionCatalogue
```

---

## 4. Sync Approved Recipes & Upload Approved Dish Images (Local-First Editorial Flow)

After reviewing, editing, and publishing drafts locally in `./gradlew :tools:editorial-portal:run` (which promotes `recipe_drafts` → local `recipes` with `content_status = 'APPROVED'`) and verifying them locally, sync `APPROVED` and `OPEN_SOURCE` recipes from local Postgres (`localhost:5432`) to the release database over the SSH tunnel (`localhost:15432`). Existing rows on release are matched by `source_url` so release `recipes.id`, favorites, cookbooks, and deep links are preserved, local `/uploads/recipes/...` URLs are rewritten to `publicBaseUrl`, and nutrition is recalculated using `names.tsv` pins:

```bash
# Preview changes first (optional)
./gradlew :recipe-pipeline:syncApprovedRecipes \
  -PsyncRecipes.publicBaseUrl=https://api.purecipes.app \
  -PsyncRecipes.imageManifest=build/approved-images.txt \
  -PsyncRecipes.dryRun=true

# Apply approved recipe sync and write the manifest of referenced approved .webp files
./gradlew :recipe-pipeline:syncApprovedRecipes \
  -PsyncRecipes.publicBaseUrl=https://api.purecipes.app \
  -PsyncRecipes.imageManifest=build/approved-images.txt

# Upload ONLY the .webp images referenced by synced approved/open-source recipes
rsync -av --files-from=build/approved-images.txt backend/uploads/recipes/ \
  "${PURECIPES_VPS_SSH_TARGET}:${PURECIPES_VPS_UPLOAD_DIR:-/var/www/uploads/recipes}/"
```

*(Optional flags: `-PsyncRecipes.statuses=APPROVED,OPEN_SOURCE`, `-PsyncRecipes.recipeIds=12,34`, `-PsyncRecipes.skipNutrition=true`. Do **not** run `rebuildIngredientData --from-json` after `syncApprovedRecipes` if you edited ingredients in the editorial portal, as raw JSON rebuilds overwrite manual edits.)*

---

## 4b. Legacy Direct JSON Import (Unreviewed / Raw JSON Only)

Inserts newly scraped JSON files from your local archive (`~/Purecipes/recipeoutput/recipes`, walking all site subfolders) into the release database over the SSH tunnel while skipping recipes whose `source_url` already exists:

```bash
./gradlew importScrapedJson
```

*(Pass `-PimportJson.dir=/path/to/recipes` to override the default archive folder, or `-PimportJson.upsertExisting=true` to overwrite existing recipes).*

---

## 5. Rebuild Lines, Apply Pins & Calculate Nutrition

Applies local `backend/data/ingredients/` pins and line overrides, rebuilds ingredient groups/lines, and recalculates nutrition for all scraped recipes on release in one step:

```bash
./gradlew rebuildIngredientData
```

*(Note: `rebuildIngredientData` recalculates nutrition across all scraped recipes by default. You do not need a separate `calculateRecipeNutrition` run unless you passed `-Prebuild.onlyChangedLines=true`.)*

### Verify Release Snapshot Sync
Verify that the release database's ingredient names and parsed lines match your committed local snapshot:

```bash
./gradlew diffIngredientSnapshot
```
*Expected output: `Names: +0 added, -0 removed, ~0 changed` and `Lines: +0 added, -0 removed, ~0 changed`.*

### Verify Nutrition Measures & Gram Resolution
`diffIngredientSnapshot` validates parsed lines and matched USDA food IDs, not `nutrition_food_measures` or computed gram weights. Run two quick checks to make sure release is not falling back to water density (`density`) where local uses household measures (`measure`):

```bash
# Confirm no nutrition catalogue rows or measures are missing on release
./gradlew syncNutritionCatalogue -PnutritionSync.dryRun=true

# Compare grams_source counts on release vs local
psql -h localhost -p 15432 -U "$PURECIPES_DB_USER" -d purecipes -c \
  "SELECT grams_source, COUNT(*) FROM ingredient_nutrition_contributions GROUP BY grams_source ORDER BY grams_source;"
PGPASSWORD=postgres psql -h localhost -p 5432 -U postgres -d purecipes -c \
  "SELECT grams_source, COUNT(*) FROM ingredient_nutrition_contributions GROUP BY grams_source ORDER BY grams_source;"
```
*Expected: `syncNutritionCatalogue` reports `+0 inserted, ~0 updated` for foods, aliases, and measures, and the `mass` / `measure` / `density` counts match local (if `measure` is lower and `density` is higher on release, re-run Step 3 and `./gradlew calculateRecipeNutrition -Pnutrition.allRecipes=true`).*

---

## 6. Enrich Missing Recipe Attributes

Fills missing `cuisine`, `meal_type`, `difficulty`, `cooking_method`, `calorie_range`, and `dietary_preferences` on newly imported rows using the local Universal Sentence Encoder v4 model in `.use_v4`:

```bash
./gradlew enrichRecipes
```

---

## 7. Align Local Database with Release (Optional)

If you want your local `recipes.id` serial values to match the release database after publishing:

```bash
pg_dump -h localhost -p 15432 -U "$PURECIPES_DB_USER" -d purecipes -Fc -f /tmp/release_sync.dump
dropdb -h localhost -p 5432 -U postgres purecipes
createdb -h localhost -p 5432 -U postgres purecipes
pg_restore --no-owner --no-acl -h localhost -p 5432 -U postgres -d purecipes /tmp/release_sync.dump
rm -f /tmp/release_sync.dump

# Point Gradle back to local Postgres before verifying
unset PURECIPES_DB_URL PURECIPES_DB_USER PURECIPES_DB_PASSWORD PGPASSWORD
./gradlew diffIngredientSnapshot
```
