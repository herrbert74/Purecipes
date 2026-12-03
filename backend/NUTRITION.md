# USDA FoodData Central and recipe nutrition

How to load USDA foods, calculate recipe nutrition, and inspect food-table match gaps. For the end-to-end reproducible ingredient pipeline (`names.tsv` pins, `lines.tsv` snapshots, `rebuildIngredientData`, and `suggestIngredientMatches`), see [`INGREDIENTS.md`](INGREDIENTS.md). Table and column meanings live in [`DATABASE.md`](DATABASE.md).

## Licence decision (feature 14)

- **Source:** [USDA FoodData Central](https://fdc.nal.usda.gov/)
- **Licence:** [CC0 1.0](https://creativecommons.org/publicdomain/zero/1.0/) — no copyright restriction; no permission required for use or redistribution.
- **Attribution:** USDA requests attribution to FoodData Central as the data source. This is a courtesy, not a share-alike obligation.
- **MVP scope:** USDA FoodData Central only. **Open Food Facts is deferred** until we accept its Open Database Licence share-alike implications for a combined proprietary database.

## Product attribution

The app shows this wording on nutrition cards, the nutrition facts dialog, and the About screen:

> Nutrition estimates for some ingredients use data from USDA FoodData Central.

## Salt vs Sodium display

All database tables, API payloads, and domain models continue to store **sodium in milligrams** (matching USDA FoodData Central and scraped sources). Conversion to salt happens at display time only in shared nutrition UI components (`NutritionSummaryCard` and `NutritionFactsDialog`):

- **`MeasurementSystem.METRIC`:** Treated as EU/UK-style labeling for this MVP; displays **Salt (g)** derived from sodium as `salt_g = sodium_mg × 2.5 / 1000`.
- **`MeasurementSystem.IMPERIAL` and `MeasurementSystem.MIXED`:** Displays **Sodium (mg)**.

A future locale/region preference can refine this mapping for metric regions that still label sodium instead of salt.

## Importer inputs

For the seed importer (feature 14, step 4), download from FoodData Central:

- **Foundation Foods** (preferred first subset)
- **SR Legacy** (optional, for broader generic foods)
- **Survey / FNDDS** (optional, useful recipe-style names such as oat milk)
- **Branded Foods** (optional fallback for unmatched recipe names such as halloumi or garam masala)

Keep only MVP nutrients: calories, protein, carbohydrates, fat, fibre, sugar, and sodium. Normalize to canonical foods per 100 g.

Downloads are not committed to the repository; the importer reads local JSON paths supplied at run time.

## Seed import

Run against a Postgres database configured with the usual `PURECIPES_DB_*` environment variables.

The importer auto-detects `FoundationFoods`, `SRLegacyFoods`, `SurveyFoods`, or `BrandedFoods` from the JSON root key. Import **SR Legacy first**, then **Foundation**, then optional **Survey** (do not use `-Pnutrition.replace=true` after the first clear). Catalogue aliases are reseeded after each Foundation/SR/Survey import using all foods in the database; Foundation wins ties over SR Legacy, then Survey, then branded products.

```bash
./gradlew importNutritionSeed -Pnutrition.fdcJson=~/Purecipes/fooddata/FoodData_Central_sr_legacy_food_json_2018-04.json -Pnutrition.replace=true
./gradlew importNutritionSeed -Pnutrition.fdcJson=~/Purecipes/fooddata/FoodData_Central_foundation_food_json_2026-04-30.json
./gradlew importNutritionSeed -Pnutrition.fdcJson=~/Purecipes/fooddata/surveyDownload.json
```

The first command clears nutrition seed tables. Later commands add foods and refresh aliases. Survey (FNDDS) is small enough to import in full; household measures are read from `portionDescription` values such as `1 cup` and `1 fl oz`.

After recipe nutrition has been calculated at least once, import only the branded foods needed to fill remaining unmatched measurable names. The 3 GB branded dump is streamed; the importer does not load every branded product. Each branded import first removes previous `fdc_branded` rows, then keeps only close name matches (description starts with the needed name, contiguous multi-word phrases, and few extra description tokens):

```bash
./gradlew importNutritionSeed -Pnutrition.fdcJson=~/Purecipes/fooddata/FoodData_Central_branded_food_json_2026-04-30.json
```

Do **not** pass `-Pnutrition.replace=true` for branded import. Branded rows are stored as `fdc_branded` and used only when Foundation/SR Legacy cannot match a name. Matching recipe names are also written as aliases.

Dry run (no database writes, prints match coverage):

```bash
./gradlew importNutritionSeed -Pnutrition.fdcJson=~/Purecipes/fooddata/FoodData_Central_sr_legacy_food_json_2018-04.json -Pnutrition.dryRun=true
```

Skip alias seeding on a large import (`-Pnutrition.skipAliases=true` or `--skip-aliases`) if you will run another import immediately after.

The importer loads foods with energy (kcal) data, stores per-100g nutrients, imports household measures from FDC portions (plus a small supplemental list), and links pantry catalogue names and handwritten aliases to canonical foods.

SR Legacy JSON sets `measureUnit` to `undetermined` and puts the unit in `modifier`. Import reads that modifier and stores only household units the recipe parser uses, including count portions (`fruit`, `whole`, `each`, `medium`, `head`, `ear`, `stalk`, `avocado`, `potato`) as `piece`. When several count portions exist, import keeps the medium head, ear, or stalk. Mass units and unusable portions (`cake`, `NLEA serving`, slices) are dropped. After an importer change, re-run SR Legacy then Foundation import so `nutrition_food_measures` is rebuilt.

Handwritten aliases and a small list of missing `piece` grams (USDA head/ear/stalk weights, plus 30 g per shallot from three USDA chopped tablespoons) are also applied when calculating nutrition, so they take effect on the next `calculateRecipeNutrition` run even if you do not re-import USDA JSON.

If a matched food has no named household measure for the recipe unit, calculation uses water-density defaults for ml / tsp / tbsp / cup. The chosen method is stored as `ingredient_nutrition_contributions.grams_source` (`mass`, `measure`, or `density`). It does not change name-match confidence.

## Recipe nutrition backfill

After seed data is loaded, parse ingredient lines, persist measurements and matches, and calculate totals for existing recipes:

```bash
./gradlew calculateRecipeNutrition -Pnutrition.allRecipes=true
```

Single recipe with per-line issue details:

```bash
./gradlew calculateRecipeNutrition -Pnutrition.recipeId=42 -Pnutrition.verbose=true
```

Explicit subset:

```bash
./gradlew calculateRecipeNutrition -Pnutrition.recipeIds=1,2,3
```

The calculator reads pinned matches from `backend/data/ingredients/names.tsv` (top precedence), handwritten aliases, and USDA names/tokens, then writes `ingredient_measurements`, `ingredient_nutrition_matches`, `ingredient_nutrition_contributions`, and upserts `nutrition` when at least one ingredient matched. Backfill output lists recipes with partial or missing totals and aggregates unmatched parsed ingredient names. To suggest and pin new matches reproducibly, use `./gradlew suggestIngredientMatches` and `./gradlew diffIngredientSnapshot` as documented in [`INGREDIENTS.md`](INGREDIENTS.md).

New scraped recipes are calculated automatically when using the recipe scraper with default `--calculate-nutrition true` (see [`../scripts/scraping/README.md`](../scripts/scraping/README.md)).

## Ingredient food-table matching report

Read stored parse and match rows without recalculating nutrition. With no extra params, the report prints to stdout only. `-Preport.output` also writes the same text to a file:

```bash
./gradlew reportIngredientFoodMatches
./gradlew reportIngredientFoodMatches -Preport.output=/tmp/ingredient-food-match-report.txt
./gradlew reportIngredientFoodMatches -Preport.includeScraped=true
```

The report counts countable measured ingredient lines (required, plus one option per alternative group) that were not measurable, had no food match, or had a food but no gram weight. Frequency lists group parsed names with `NutritionNameNormalizer.forLookup`, so `Halloumi` and `halloumi` appear once. By default, the list of recipes with scraped nutrition totals is omitted; pass `-Preport.includeScraped=true` to include it.

Run `calculateRecipeNutrition` first when you want the report to reflect a fresh matcher pass.

## Typical local seed-import sequence

```bash
./gradlew importNutritionSeed -Pnutrition.fdcJson=~/Purecipes/fooddata/FoodData_Central_sr_legacy_food_json_2018-04.json -Pnutrition.replace=true
./gradlew importNutritionSeed -Pnutrition.fdcJson=~/Purecipes/fooddata/FoodData_Central_foundation_food_json_2026-04-30.json
./gradlew importNutritionSeed -Pnutrition.fdcJson=~/Purecipes/fooddata/surveyDownload.json
./gradlew calculateRecipeNutrition -Pnutrition.allRecipes=true
./gradlew importNutritionSeed -Pnutrition.fdcJson=~/Purecipes/fooddata/FoodData_Central_branded_food_json_2026-04-30.json
./gradlew calculateRecipeNutrition -Pnutrition.allRecipes=true
```

For the full end-to-end pipeline order after scraping or importing new recipes, see [`README.md#canonical-recipe-data-pipeline-order`](README.md#canonical-recipe-data-pipeline-order) and [`INGREDIENTS.md`](INGREDIENTS.md).
