package dev.track.data

import android.content.res.AssetManager
import dev.track.domain.Nutrition
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.text.Normalizer
import java.util.Locale

class IndianFoodCatalog(private val assets: AssetManager? = null, private val load: () -> List<String>) {
    private val barcodes by lazy { assets?.let(::BarcodeCatalog) }
    suspend fun barcode(code: String) = barcodes?.find(code)

    private data class Match(val entry: Entry, val key: String)

    private val index by lazy {
        load().mapNotNull { row ->
            val fields = row.split('\t')
            if (fields.size != 5 || fields[0].isBlank()) return@mapNotNull null
            val kcal = fields[1].toDoubleOrNull() ?: return@mapNotNull null
            val protein = fields[2].toDoubleOrNull() ?: return@mapNotNull null
            val carbs = fields[3].toDoubleOrNull() ?: return@mapNotNull null
            val fat = fields[4].toDoubleOrNull() ?: return@mapNotNull null
            val nutrition = Nutrition(kcal, protein, carbs, fat)
            if (!nutrition.valid()) return@mapNotNull null
            Match(Entry("", "Food", fields[0], 100.0, nutrition), searchKey(fields[0]))
        }
    }

    suspend fun search(query: String): List<Entry> = withContext(Dispatchers.IO) {
        val key = searchKey(query)
        if (key.isBlank()) return@withContext emptyList()
        val words = key.split(' ')
        index.asSequence()
            .filter { match -> words.all { it in match.key } }
            .sortedBy { if (it.key.startsWith(key)) 0 else 1 }
            .take(30)
            .map { it.entry }
            .toList()
    }

    companion object {
        private val accents = Regex("\\p{M}+")
        private val separators = Regex("[^\\p{L}\\p{N}]+")

        private fun searchKey(text: String): String =
            Normalizer.normalize(text.lowercase(Locale.ROOT), Normalizer.Form.NFD)
                .replace(accents, "")
                .replace(separators, " ")
                .trim()

        fun fromAssets(assets: AssetManager) = IndianFoodCatalog(assets) {
            listOf("katori-recipes.tsv", "india-packaged-foods.tsv", "off-india-products.tsv").flatMap { file ->
                assets.open(file).bufferedReader(Charsets.UTF_8).use { it.readLines() }
            }
        }
    }
}
