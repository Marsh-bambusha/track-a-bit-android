package dev.track.data

import android.content.res.AssetManager
import dev.track.domain.Nutrition
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.DataInputStream
import java.util.zip.GZIPInputStream

internal fun barcodeKey(code: String) = code.padStart(14, '0')

internal fun Entry.reviewNutrition(): Entry {
    val n = nutrients
    // A placeholder panel must not become a zero-calorie diary entry.
    return if (n.kcal == 0.0 && n.protein == 0.0 && n.carbs == 0.0 && n.fat == 0.0)
        copy(nutrients = n.copy(kcal = -1.0, protein = -1.0, carbs = -1.0, fat = -1.0))
    else this
}

internal class BarcodeCatalog(private val assets: AssetManager) {
    suspend fun find(code: String): Entry? = withContext(Dispatchers.IO) {
        val key = barcodeKey(code)
        val india = assets.open("india-barcodes.tsv").bufferedReader().useLines { lines ->
            lines.firstOrNull { barcodeKey(it.substringBefore('\t')) == key }?.split('\t')
        }
        val local = india?.let { entry(code, it[1], it.getOrNull(2).orEmpty(), null, it.drop(3)) }
        if (local?.nutrients?.valid() == true) return@withContext local
        val bucket = key.takeLast(3).toInt()
        DataInputStream(assets.open("usda-barcodes.bin", AssetManager.ACCESS_RANDOM)).use { input ->
            val sizes = IntArray(1000) { input.readInt() }
            var offset = sizes.take(bucket).sum()
            while (offset > 0) {
                val skipped = input.skipBytes(offset)
                check(skipped > 0)
                offset -= skipped
            }
            val bytes = ByteArray(sizes[bucket])
            input.readFully(bytes)
            val row = GZIPInputStream(bytes.inputStream()).bufferedReader().useLines { lines ->
                lines.firstOrNull { it.startsWith("$key\t") }?.split('\t')
            }
            if (row == null) local else entry(code, row[4], row[1], row[3], row.drop(5))
        }
    }

    private fun entry(code: String, name: String, brand: String, grams: String?, values: List<String>): Entry {
        fun number(i: Int) = values.getOrNull(i)?.toDoubleOrNull()?.takeIf { it.isFinite() } ?: -1.0
        return Entry("", "Food", name, 100.0, Nutrition(number(0), number(1), number(2), number(3)),
            barcode = code, brand = brand.ifBlank { null },
            servingGrams = grams?.toDoubleOrNull()?.takeIf { it in 0.1..5000.0 }).reviewNutrition()
    }
}
