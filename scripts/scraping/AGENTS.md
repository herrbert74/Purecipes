# Scraping scripts — agent guidelines

Guidelines for maintaining [`recipe_site_scraper.main.kts`](recipe_site_scraper.main.kts).

For a map of every file in this folder (main scraper vs `oneoff/` backfills vs `ScrapedIngredientLines.kt`), see [`README.md`](README.md#overview-what-lives-here).

## Rule: Recipe Scraper Schema Synchronization

The backend database schema (`backend/src/main/kotlin/app/purecipes/backend/db/SchemaSql.kt`) is the authoritative deployment source. However, schema changes can originate from either:
- Backend API requirements (new fields needed by the API)
- Scraper requirements (new recipe attributes to extract and store)

The scraper script embeds its own database schema and insertion logic and runs independently of the backend codebase.

When the backend database schema changes (from either direction):

1. **Verify backend schema first** - Check `SchemaSql.kt` for all table, column, and type definitions
2. **Update scraper schema** - Locate SQL `CREATE TABLE` and `ALTER TABLE` statements in the scraper (in `ensureSchema()`) and align them exactly:
   - Add new columns with matching types, constraints, and defaults
   - Update column sizes for VARCHAR limits
   - Maintain NOT NULL / NULL alignment
3. **Update scraper insertion logic** - Ensure `saveRecipe()` function and `RecipeData` class include all required columns
4. **Test roundtrip** - Import previously saved JSON files (`--mode json`) to verify all columns are correctly populated

**Why this matters**: The scraper and backend can insert/read data concurrently. If the schema diverges, one or both will fail when encountering mismatched columns or types.

## Rule: Per-Site URL Pattern Configuration

Website URL patterns are defined in the `knownWebsites` map at the top of the scraper script. Each site requires a unique regex pattern to identify recipe pages.

When adding support for a new website:

1. **Add SiteConfig entry** to `knownWebsites` with:
   - Website base URL
   - Regex pattern for recipe page URLs (test thoroughly, as overly broad patterns cause false positives)
2. **Test URL filtering** with actual website URLs to verify the regex correctly matches recipe pages and filters out listing/category pages
3. **Document the pattern** with inline comments if the regex is complex

Example patterns:
- allrecipes: `^/recipe/\d+/` (numeric recipe IDs)
- bonappetit: `^/recipe/[^/]+$` (slug-based URLs, single path segment)
- epicurious: `^/recipes/food/views/` (specific path prefix)
- mob: `^/recipes/(?!collections|categories)[^/]+$` (negative lookahead to exclude listing pages)

## Rule: Python Scraping Integration

The scraper uses embedded Python code executed via `ProcessBuilder` to extract recipe data using the `recipe_scrapers` library. The Python snippet handles:
- Fetching HTML with proper User-Agent headers
- Removing empty JSON-LD blocks that cause parser crashes (site-specific workaround for foodnetwork.co.uk)
- Parsing Recipe schema microdata
- Converting to JSON output

**Known issues and workarounds**:
- Some sites (foodnetwork.co.uk) include empty `<script type="application/ld+json"></script>` tags that crash the `extruct` parser before reaching valid Recipe blocks. The workaround strips empty JSON-LD blocks via regex before parsing.
- The `recipe_scrapers` library version 15.11.0 does not support `wild_mode` parameter; use `scrape_html()` instead of `scrape_me()` for manual HTML.

When updating the Python code, test against multiple recipe pages per site to ensure robustness.

## Rule: Mode-Specific Behavior

The scraper supports two operating modes:

- **web mode** (`--mode web`):
  - Discovers recipe URLs from websites
  - Scrapes each URL with Python/recipe_scrapers
  - Saves JSON files to disk (naming convention: `{DB_ID}-{recipe_slug}.json`)
  - Inserts into database, using DB ID for file naming (idempotent, no duplicates)

- **json mode** (`--mode json`):
  - Reads previously saved JSON files from `{output_dir}/recipes/`
  - Parses and inserts into database
  - Useful for re-importing batches without re-scraping (faster, no network calls)

Both modes share the same `saveRecipe()` insertion logic, so they must remain in sync regarding schema and duplicate detection.

After a successful postgres import batch, web and json modes optionally invoke `./gradlew :recipe-pipeline:parse` (controlled by `--parse-nlp`, default `true`, using `ingredient-parser-nlp` to populate `backend/data/ingredients/parsed-lines.tsv`) and then `./gradlew :recipe-pipeline:calculateNutrition -Pnutrition.recipeIds=...` (controlled by `--calculate-nutrition`, default `true`). The nutrition subprocess receives `PURECIPES_DB_URL`, `PURECIPES_DB_USER`, and `PURECIPES_DB_PASSWORD` derived from the same `--db-*` flags as the scraper import. Scraped website nutrient values are only written to `nutrition` when the JSON includes parseable numbers; calculated nutrition fills in or updates rows via the backend calculator.

## Rule: Legacy Regex Freeze (`ScrapedIngredientLines.kt`)

New scraped ingredient parsing is handled by `ingredient-parser-nlp` via `:recipe-pipeline:parse` (`recipe-pipeline/python/parse_ingredients.py`) and cached deterministically in `backend/data/ingredients/parsed-lines.tsv`, with single-recipe exceptions in `line-overrides.tsv`. Treat `ScrapedIngredientLines.kt` as a legacy fallback for older uncached recipes and a slim pre-filter — do **not** add new ad-hoc alternative/prep/comma-splitting regexes to it.

## Rule: PostgreSQL CLI (local development)

On some macOS/Linux setups, bare `psql` (or `psql -U postgres`) fails unless you run it as the OS **`postgres`** user (lowercase). Use:

```bash
sudo -u postgres psql -d purecipes -c "<SQL>"
```

Match `-d` to the scraper/backend database name (default `purecipes`). Do not rely on `-U POSTGRES` or other uppercase spellings.

## Rule: Deleting scraped recipes for one site

Scraped recipes are rows in `recipes` identified by `source_url` (for example `https://www.seriouseats.com/...`). There is no per-site table.

**Cascade behavior:** Related rows are removed automatically because child tables use foreign keys with `ON DELETE CASCADE` on `recipe_id` (see `backend/src/main/kotlin/app/purecipes/backend/db/SchemaSql.kt` — `ingredient_groups`, `ingredients`, `instruction_steps`, `nutrition`, `favorites`, `cookbook_recipes`, etc.). You do **not** add a `CASCADE` keyword to the `DELETE` statement; PostgreSQL applies the FK cascade when parent `recipes` rows are deleted.

Preview count (Serious Eats example):

```bash
sudo -u postgres psql -d purecipes -c "
SELECT COUNT(*) AS seriouseats_recipes
FROM recipes
WHERE source_url ILIKE '%seriouseats.com%';
"
```

Delete all Serious Eats scraped recipes:

```bash
sudo -u postgres psql -d purecipes -c "
DELETE FROM recipes
WHERE source_url ILIKE '%seriouseats.com%';
"
```

This is irreversible unless you have a backup or the JSON files under the scrape output directory. Favorites and cookbook membership for those recipes are removed as part of the cascade.

## Rule: Change Validation for Scraper Changes

For scraper script changes:
- **Detekt compliance**: Run `./gradlew detektAll` to verify linting rules pass
- **Scraped ingredient line tests**: Run `kotlin scripts/scraping/recipe_site_scraper_ingredient_test.main.kts` from the repo root
- **Reproducible ingredient rebuild & snapshot diff**: Run `./gradlew rebuildIngredientData` followed by `./gradlew diffIngredientSnapshot` after changing `ScrapedIngredientLines.kt` (see [`../../backend/INGREDIENTS.md`](../../backend/INGREDIENTS.md))
- **Appliance backfill (existing DB)**: `kotlin scripts/scraping/oneoff/backfill_recipe_appliances.main.kts` — after changing `ScrapedAppliances.kt`; see [README](README.md#backfill-recipe-appliances-backfill_recipe_appliances)
- **Execute every edited `.main.kts` script**: `./gradlew detektAll` lints Kotlin scripts but does **not** compile them, so type errors survive Detekt. After any edit to a script (including Detekt-driven refactors), run it once, for example with `--dry-run true` for backfills, before finishing.
- **Release database**: backfills only update the database they connect to. When a change needs existing data updated, also run the backfill against the release database over the SSH tunnel described in [`../../backend/RELEASE-DATA-SYNC.md`](../../backend/RELEASE-DATA-SYNC.md) (`--db-dsn jdbc:postgresql://localhost:15432/purecipes`), and tell the user it is required.
- **Functional testing**: Test changes against actual recipe websites (or use `--mode json` with previously saved files for offline testing)
- **Schema alignment**: After backend schema changes, verify scraper schema and insertion logic still work end-to-end
