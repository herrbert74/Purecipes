package app.purecipes.rules

internal fun String.lineStartOffsets(): List<Int> = buildList {
	add(0)
	this@lineStartOffsets.forEachIndexed { index, char -> if (char == '\n') add(index + 1) }
}
