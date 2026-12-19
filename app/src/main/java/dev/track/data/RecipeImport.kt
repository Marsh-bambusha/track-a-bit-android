package dev.track.data

internal data class ImportedIngredient(val text: String, val name: String, val grams: Double?)
internal data class RecipeDraft(val name: String, val servings: Double?, val ingredients: List<ImportedIngredient>)

private val servingsLine = Regex("^(?:serves|servings|yield|makes)\\s*[:–-]?\\s*(\\d+(?:\\.\\d+)?)\\s*(?:servings?)?$", RegexOption.IGNORE_CASE)
private val weighed = Regex("^(\\d+(?:\\.\\d+)?)\\s*(kg|grams?|g)\\b\\s+(.+)$", RegexOption.IGNORE_CASE)
private val instructions = Regex("^(?:instructions?|directions?|method|steps|preparation)(?:\\s*:.*)?$", RegexOption.IGNORE_CASE)
private val volume = Regex("^(?:\\d+\\s+)?(?:\\d+/\\d+|\\d+(?:\\.\\d+)?|[¼½¾⅓⅔])\\s+(?:cups?|tbsp|tsp|teaspoons?|tablespoons?|ml|pieces?)\\b\\s+(?:of\\s+)?(.+)$", RegexOption.IGNORE_CASE)

internal fun parseRecipeDraft(text: String): RecipeDraft {
    val lines = text.lineSequence().map { it.trim().trimStart('-', '•', '*').trim() }
        .filter { it.isNotEmpty() }.take(202).toList()
    val heading = lines.indexOfFirst { it.equals("ingredients", true) || it.equals("ingredients:", true) }
    val title = if (heading > 0) lines.take(heading).firstOrNull { servingsLine.matchEntire(it) == null } else null
    val servings = lines.firstNotNullOfOrNull { servingsLine.matchEntire(it)?.groupValues?.get(1)?.toDoubleOrNull() }
    val ingredients = lines.drop(if (heading >= 0) heading + 1 else 0).takeWhile { !instructions.matches(it) }
        .filter { !servingsLine.matches(it) && !it.equals(title) }.take(100).map { line ->
            val match = weighed.matchEntire(line)
            if (match == null) ImportedIngredient(line, volume.matchEntire(line)?.groupValues?.get(1) ?: line, null)
            else ImportedIngredient(line, match.groupValues[3],
                match.groupValues[1].toDouble() * if (match.groupValues[2].equals("kg", true)) 1000 else 1)
        }
    return RecipeDraft(title?.take(100).orEmpty(), servings?.takeIf { it in 0.1..500.0 }, ingredients)
}
