package app.purecipes.recipepipeline.ai

internal fun parseOptionalIntArg(args: Array<String>, prefix: String): Int? {
	val raw = args.firstOrNull { it.startsWith(prefix) }?.removePrefix(prefix)?.trim() ?: return null
	return raw.toIntOrNull() ?: error("Invalid integer for $prefix: $raw")
}

internal fun parseOptionalStringArg(args: Array<String>, prefix: String): String? =
	args.firstOrNull { it.startsWith(prefix) }
		?.removePrefix(prefix)
		?.trim()
		?.takeIf(String::isNotBlank)

internal fun hasFlag(args: Array<String>, flag: String): Boolean = args.contains(flag)
