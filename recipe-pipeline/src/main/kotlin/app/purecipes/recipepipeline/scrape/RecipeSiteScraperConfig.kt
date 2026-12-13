package app.purecipes.recipepipeline.scrape

import app.purecipes.backend.db.RecipeContentStatus
import app.purecipes.recipepipeline.staging.IngestionTarget
import kotlinx.serialization.json.Json
import java.io.File
import java.util.Locale

private const val DEFAULT_MAX_URLS = 50
private const val DEFAULT_SLEEP_SECONDS = 0.4
private const val DEFAULT_DB_PORT = 5432
private const val DEFAULT_TIMEOUT_SECONDS = 30L
private const val MILLIS_PER_SECOND = 1000.0
private const val SLUG_MAX_LENGTH = 100

data class SiteConfig(
	val url: String,
	val recipePattern: Regex,
)

val knownWebsites = mapOf(
	"allrecipes" to SiteConfig(
		url = "https://www.allrecipes.com",
		recipePattern = Regex("^/recipe/\\d+/"),
	),
	"foodnetwork" to SiteConfig(
		url = "https://foodnetwork.co.uk",
		recipePattern = Regex("^/recipes/[^/]+$"),
	),
	"bonappetit" to SiteConfig(
		url = "https://www.bonappetit.com",
		recipePattern = Regex("^/recipe/[^/]+$"),
	),
	"epicurious" to SiteConfig(
		url = "https://www.epicurious.com",
		recipePattern = Regex("^/recipes/food/views/"),
	),
	"seriouseats" to SiteConfig(
		url = "https://www.seriouseats.com",
		recipePattern = Regex("^/[^/]+-recipe-\\d+$|^/recipes/"),
	),
	"mob" to SiteConfig(
		url = "https://www.mob.co.uk",
		recipePattern = Regex("^/recipes/(?!collections|categories)[^/]+$"),
	),
	"natashasbaking" to SiteConfig(
		url = "https://natashasbaking.com",
		recipePattern = Regex(
			"^/(?!category/|tag/|author/|page/|feed/|comments/|wp-|xmlrpc|" +
				"shop/?$|cart/?$|checkout/?$|courses/?$|privacypolicy/?$|" +
				"terms-conditions/?$|sourdough-guide/?$|panettone/?$|" +
				"croissant-recipes-and-techniques/?$)[a-z0-9-]+/?$",
		),
	),
	"breadtopia" to SiteConfig(
		url = "https://breadtopia.com",
		recipePattern = Regex(
			"^/(?!store(?:/|$)|faq(?:/|$)|category/|tag/|author/|page/|feed/|" +
				"comments/|wp-|xmlrpc|blog/?$|contact/?$|about/?$|my-account(?:/|$)|" +
				"my-lists(?:/|$)|track-order/?$|wishlist(?:/|$)|starter/?$|" +
				"regenerative-agriculture/?$|kudos/?$|breadtopia-rewards-program/?$|" +
				"how-to-bake-bread/?$|masienda/?$|check-my-gift-certificate/?$|" +
				"sdbook/?$|real-bread-bakers/?$|newsletter-signup/?$|wholesale/?$|" +
				"gluten-free/?$|live-sourdough-starter/?$|clay-baker/?$)[a-z0-9-]+/?$",
		),
	),
	"greatbritishrecipes" to SiteConfig(
		url = "https://greatbritishrecipes.com",
		recipePattern = Regex(
			"^/(?!recipes/?$|about-great-british-recipes/?$|subscribe/?$|" +
				"suscribe/?$|privacy-policy(?:-2)?/?$|disclosure/?$|contact/?$|" +
				"feed/|comments/|wp-|xmlrpc|category/|tag/|author/|page/)" +
				"(?![a-z0-9-]+-recipes/?$)[a-z0-9-]+/?$",
		),
	),
	"bbcfood" to SiteConfig(
		url = "https://www.bbc.co.uk/food",
		recipePattern = Regex("^/food/recipes/[^/]+/?$"),
	),
	"bbcgoodfood" to SiteConfig(
		url = "https://www.bbcgoodfood.com",
		recipePattern = Regex("^/recipes/(?!collection/|category/)[^/]+/?$"),
	),
	"jamieoliver" to SiteConfig(
		url = "https://www.jamieoliver.com/recipes/all",
		recipePattern = Regex(
			"^/recipes/(?!all/?$|new/?$|books/|course/|dishtype/|occasion/|" +
				"special-diets/|family-favourites/|tv/|world/|ingredients?/)" +
				"[^/]+/[^/]+/?$",
		),
	),
	"maryberry" to SiteConfig(
		url = "https://www.maryberry.co.uk/recipes",
		recipePattern = Regex("^/recipes/recipe/[^/]+/?$"),
	),
	"paulhollywood" to SiteConfig(
		url = "https://www.paulhollywood.com/recipes-1",
		recipePattern = Regex("^/post/[^/]+/?$"),
	),
	"prueleith" to SiteConfig(
		url = "https://prue-leith.com/cooking",
		recipePattern = Regex(
			"^/(?!cooking(?:/|$)|tv-show(?:/|$)|home-garden(?:/|$)|fashion(?:/|$)|" +
				"travel(?:/|$)|trueprue(?:/|$)|books(?:/|$)|products(?:/|$)|" +
				"search(?:/|$)|terms-and-conditions/?$|privacy-policy/?$|contact/?$|press/?$|" +
				"uncategorized(?:/|$)|feed/|comments/|wp-|xmlrpc|category/|tag/|" +
				"author/|page/)[a-z0-9-]+/?$",
		),
	),
)

val json = Json {
	prettyPrint = true
	ignoreUnknownKeys = true
}

data class Config(
	val website: String,
	val outputDir: String,
	val mode: String,
	val urlsFile: String?,
	val simpleScraperEndpoint: String,
	val simpleScraperApiKey: String?,
	val simpleScraperTimeoutSeconds: Long,
	val recipeUrlPattern: Regex,
	val maxUrls: Int,
	val sleepMillis: Long,
	val dbDsn: String?,
	val dbHost: String,
	val dbPort: Int,
	val dbName: String?,
	val dbUser: String?,
	val dbPassword: String?,
	val precheckDb: Boolean,
	val parseNlp: Boolean = true,
	val calculateNutrition: Boolean,
	val upsertExisting: Boolean = false,
	val target: IngestionTarget = IngestionTarget.STAGING,
	val contentStatus: RecipeContentStatus = RecipeContentStatus.LEGACY_SCRAPED,
	val debug: Boolean,
)

fun printUsageAndExit(message: String? = null): Nothing {
	if (!message.isNullOrBlank()) {
		System.err.println("Error: $message")
	}
	System.err.println(
		"""
	Usage:
		./gradlew :recipe-pipeline:scrape -Pscrape.site=<website> -Pscrape.outputDir=<output_dir> [options]

	Options:
		--mode web|json                            Default: web
		--urls-file <path>                        Optional pre-discovered URL list
		--simplescraper-endpoint <url>            Default: https://simplescraper.io/extracturls
		--simplescraper-api-key <key>             Or set SIMPLESCRAPER_API_KEY
		--simplescraper-timeout <seconds>         Default: 30
		--recipe-url-pattern <regex>              Default: /recipe/
		--max-urls <n>                            Default: 50 (<=0 means no limit)
		--sleep-seconds <decimal>                 Default: 0.4
		--debug true|false                        Default: false

		--db-dsn <jdbc-url>
		--db-host <host>                          Default: localhost
		--db-port <port>                          Default: 5432
		--db-name <name>                          Default: purecipes
		--db-user <user>                          Default: postgres
		--db-password <password>                  Default: postgres
		--precheck-db true|false                  Default: true (postgres mode)
		--parse-nlp true|false                    Default: true (run :recipe-pipeline:parse via ingredient-parser-nlp)
		--calculate-nutrition true|false          Default: true (postgres import modes)
		--upsert-existing true|false              Default: true in json mode, false in web mode
		--target staging|direct                   Default: staging (write to recipe_drafts or directly to recipes)
		--content-status LEGACY_SCRAPED|OPEN_SOURCE|APPROVED
		                                          Default: LEGACY_SCRAPED (used with --target direct)

	Modes:
		web   Scrape recipes from the web, save JSON files with DB IDs, and insert into Postgres.
		json  Read previously saved JSON files from <output_dir>/ and insert/upsert them into Postgres.

	Notes:
		- Uses Python recipe-scrapers per URL, invoked from Kotlin script.
		- Requires python3 + recipe-scrapers installed.
	""".trimIndent()
	)
	kotlin.system.exitProcess(1)
}
private val allowedOptions = setOf(
	"--mode",
	"--urls-file",
	"--simplescraper-endpoint",
	"--simplescraper-api-key",
	"--simplescraper-timeout",
	"--recipe-url-pattern",
	"--max-urls",
	"--sleep-seconds",
	"--debug",
	"--db-dsn",
	"--db-host",
	"--db-port",
	"--db-name",
	"--db-user",
	"--db-password",
	"--precheck-db",
	"--parse-nlp",
	"--calculate-nutrition",
	"--upsert-existing",
	"--target",
	"--content-status",
)

fun parseOptions(scriptArgs: Array<String>): Config {
	if (scriptArgs.size < 2) printUsageAndExit("Missing required arguments: <website> <output_dir>")
	return buildConfig(
		website = scriptArgs[0],
		outputDir = scriptArgs[1],
		options = parseFlagArguments(scriptArgs.drop(2).toTypedArray()),
	)
}

private fun buildConfig(website: String, outputDir: String, options: Map<String, String>): Config {
	val mode = validateMode(options)
	val regex = parseRecipeUrlPattern(options)
	val maxUrls = options["--max-urls"]?.toIntOrExit("--max-urls must be an integer") ?: 50
	val sleepMillis = (options["--sleep-seconds"]?.toDoubleOrExit("--sleep-seconds must be a number") ?: 0.4) * 1000
	val timeout = options["--simplescraper-timeout"]?.toLongOrExit("--simplescraper-timeout must be an integer") ?: 30L
	val dbPort = options["--db-port"]?.toIntOrExit("--db-port must be an integer") ?: 5432
	val boolOptions = parseBoolOptions(options)
	val target = parseTarget(options)
	val contentStatus = parseContentStatus(options)

	return Config(
		website = website,
		outputDir = outputDir,
		mode = mode,
		urlsFile = options["--urls-file"]?.let(::expandPath),
		simpleScraperEndpoint = options["--simplescraper-endpoint"] ?: "https://simplescraper.io/extracturls",
		simpleScraperApiKey = options["--simplescraper-api-key"] ?: System.getenv("SIMPLESCRAPER_API_KEY"),
		simpleScraperTimeoutSeconds = timeout,
		recipeUrlPattern = regex,
		maxUrls = maxUrls,
		sleepMillis = sleepMillis.toLong(),
		dbDsn = options["--db-dsn"],
		dbHost = options["--db-host"] ?: "localhost",
		dbPort = dbPort,
		dbName = options["--db-name"] ?: "purecipes",
		dbUser = options["--db-user"] ?: "postgres",
		dbPassword = options["--db-password"] ?: "postgres",
		precheckDb = boolOptions.getValue("precheck"),
		parseNlp = boolOptions.getValue("parseNlp"),
		calculateNutrition = boolOptions.getValue("calculateNutrition"),
		upsertExisting = boolOptions.getValue("upsertExisting"),
		target = target,
		contentStatus = contentStatus,
		debug = boolOptions.getValue("debug"),
	)
}

private fun parseTarget(options: Map<String, String>): IngestionTarget {
	val raw = options["--target"] ?: return IngestionTarget.STAGING
	return IngestionTarget.parseOrNull(raw) ?: printUsageAndExit("--target must be staging or direct")
}

private fun parseContentStatus(options: Map<String, String>): RecipeContentStatus {
	val raw = options["--content-status"] ?: return RecipeContentStatus.LEGACY_SCRAPED
	return RecipeContentStatus.parseOrNull(raw)
		?: printUsageAndExit("--content-status must be one of ${RecipeContentStatus.entries.joinToString()}")
}

private fun validateMode(options: Map<String, String>): String {
	val mode = options["--mode"] ?: "web"
	if (mode !in setOf("web", "json")) printUsageAndExit("--mode must be web or json")
	return mode
}

private fun parseRecipeUrlPattern(options: Map<String, String>): Regex {
	return try {
		Regex(options["--recipe-url-pattern"] ?: "/recipe/", RegexOption.IGNORE_CASE)
	} catch (_: Exception) {
		printUsageAndExit("Invalid --recipe-url-pattern regex")
	}
}

private fun parseBoolOptions(options: Map<String, String>): Map<String, Boolean> {
	val boolOpts = mutableMapOf<String, Boolean>()
	boolOpts["precheck"] = (options["--precheck-db"] ?: "true").equals("true", ignoreCase = true)
	boolOpts["parseNlp"] = (options["--parse-nlp"] ?: "true").equals("true", ignoreCase = true)
	boolOpts["calculateNutrition"] =
		(options["--calculate-nutrition"] ?: "true").equals("true", ignoreCase = true)
	val defaultUpsert = if ((options["--mode"] ?: "web") == "json") "true" else "false"
	boolOpts["upsertExisting"] =
		(options["--upsert-existing"] ?: defaultUpsert).equals("true", ignoreCase = true)
	boolOpts["debug"] = (options["--debug"] ?: "false").equals("true", ignoreCase = true)
	return boolOpts
}
private fun String.toIntOrExit(msg: String): Int = this.toIntOrNull() ?: printUsageAndExit(msg)
private fun String.toDoubleOrExit(msg: String): Double = this.toDoubleOrNull() ?: printUsageAndExit(msg)
private fun String.toLongOrExit(msg: String): Long = this.toLongOrNull() ?: printUsageAndExit(msg)

private fun parseFlagArguments(args: Array<String>): Map<String, String> {
	val options = mutableMapOf<String, String>()
	var i = 0
	while (i < args.size) {
		val key = args[i]
		if (!key.startsWith("--")) {
			printUsageAndExit("Unexpected argument: $key")
		}
		val next = args.getOrNull(i + 1)
		if (next == null || next.startsWith("--")) {
			printUsageAndExit("Missing value for option $key")
		}
		if (!allowedOptions.contains(key)) {
			printUsageAndExit("Unknown option: $key")
		}
		options[key] = next
		i += 2
	}
	return options
}

fun expandPath(path: String): String {
	return if (path.startsWith("~/")) {
		File(System.getProperty("user.home"), path.removePrefix("~/")).path
	} else {
		path
	}
}

fun normalizeWebsite(input: String): String {
	val trimmed = input.trim()
	val deFlagged = trimmed.removePrefix("--")
	val lower = deFlagged.lowercase(Locale.getDefault())
	val result = when {
		knownWebsites[lower] != null -> knownWebsites[lower]!!.url
		trimmed.startsWith("http://") || trimmed.startsWith("https://") -> trimmed.trimEnd('/')
		else -> knownWebsites[trimmed.lowercase(Locale.getDefault())]?.url ?: "https://${trimmed.trimEnd('/')}"
	}
	return result
}

fun slugify(input: String): String {
	return input
		.lowercase(Locale.getDefault())
		.replace(Regex("[^a-z0-9]+"), "-")
		.trim('-')
		.ifBlank { "recipe" }
}
