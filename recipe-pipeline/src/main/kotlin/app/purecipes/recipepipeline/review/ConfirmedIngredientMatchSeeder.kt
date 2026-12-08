package app.purecipes.recipepipeline.review

import app.purecipes.backend.feature.nutrition.FDC_BRANDED_SOURCE_NAME
import app.purecipes.backend.feature.nutrition.NutritionNameNormalizer
import app.purecipes.backend.feature.nutrition.NutritionSeedAliases

internal object ConfirmedIngredientMatchSeeder {

	private val confirmedNonBrandedMatchSources = setOf("alias", "name", "pinned")

	private val curatedDescriptionsByLookupKey: Map<String, Set<String>> by lazy {
		val map = mutableMapOf<String, MutableSet<String>>()
		NutritionSeedAliases.aliases.forEach { seedAlias ->
			val sanitizedDescriptions = seedAlias.preferredDescriptions
				.map(::sanitizeTsvField)
				.filter(String::isNotEmpty)
			val keys = listOf(
				NutritionNameNormalizer.normalize(seedAlias.alias),
				NutritionNameNormalizer.forLookup(seedAlias.alias),
			).filter(String::isNotEmpty)
			keys.forEach { key ->
				map.getOrPut(key) { linkedSetOf() }.addAll(sanitizedDescriptions)
			}
		}
		map
	}

	fun isConfirmedMatch(row: IngredientNameSnapshotRow): Boolean {
		if (row.fdcSource.isBlank() || row.fdcId.isBlank()) {
			return false
		}
		val isNonBrandedConfirmed = row.fdcSource != FDC_BRANDED_SOURCE_NAME &&
			row.matchSource in confirmedNonBrandedMatchSources
		return isNonBrandedConfirmed || isCuratedSeedAliasMatch(row.lookupName, row.fdcDescription)
	}

	fun isCuratedSeedAliasMatch(lookupName: String, fdcDescription: String): Boolean {
		val sanitizedDescription = sanitizeTsvField(fdcDescription)
		if (sanitizedDescription.isEmpty()) {
			return false
		}
		val keys = listOf(
			lookupName.trim(),
			NutritionNameNormalizer.normalize(lookupName),
			NutritionNameNormalizer.forLookup(lookupName),
		).filter(String::isNotEmpty)
		return keys.any { key ->
			curatedDescriptionsByLookupKey[key]?.contains(sanitizedDescription) == true
		}
	}
}
