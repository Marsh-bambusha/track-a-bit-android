package dev.track.data

import com.google.gson.GsonBuilder
import com.google.gson.JsonElement
import com.google.gson.stream.JsonReader
import com.google.gson.stream.JsonToken
import java.io.InputStream
import java.time.Instant
import java.time.LocalDate

const val BACKUP_VERSION = 1

data class DiaryBackup(
    val schemaVersion: Int = BACKUP_VERSION,
    val exportedAt: String = Instant.now().toString(),
    val profile: Profile,
    val entries: List<Entry>,
    val recipes: List<Recipe>,
)

class BackupProblem(val explanation: String) : Exception(explanation)

object BackupJson {
    private val gson = GsonBuilder().serializeNulls().create()
    private const val MAX_BYTES = 8 * 1024 * 1024
    private fun tooLarge(): Nothing = throw BackupProblem("This backup exceeds the 8 MB limit.")
    private fun invalid(): Nothing = throw BackupProblem("Invalid backup. Choose a complete Track a Bit JSON file.")

    fun encode(data: DiaryBackup): ByteArray {
        validate(data)
        return gson.toJson(data).toByteArray().also { if (it.size > MAX_BYTES) tooLarge() }
    }

    fun decode(input: InputStream): DiaryBackup {
        try {
            val bytes = java.io.ByteArrayOutputStream()
            val block = ByteArray(8192)
            while (true) {
                val count = input.read(block)
                if (count < 0) break
                if (bytes.size() + count > MAX_BYTES) tooLarge()
                bytes.write(block, 0, count)
            }
            val reader = JsonReader(bytes.toByteArray().decodeToString(throwOnInvalidSequence = true).reader())
            val tree = gson.getAdapter(JsonElement::class.java).read(reader).asJsonObject
            if (reader.peek() != JsonToken.END_DOCUMENT) invalid()
            val version = tree.get("schemaVersion") ?: invalid()
            if (version.toString() != BACKUP_VERSION.toString())
                throw BackupProblem("Unsupported backup schemaVersion. This app supports version 1.")
            // Earlier format 1 backups stored only the explicit light/dark choice.
            tree.getAsJsonObject("profile").let { if (!it.has("followSystem")) it.addProperty("followSystem", false) }
            val data = gson.fromJson(tree, DiaryBackup::class.java)
            // Reject missing required fields and silent Gson defaults or type coercion.
            if (tree != gson.toJsonTree(data)) invalid()
            validate(data)
            return data
        } catch (e: BackupProblem) {
            throw e
        } catch (e: java.io.IOException) {
            if (e is com.google.gson.stream.MalformedJsonException || e is java.io.EOFException) invalid()
            throw e
        } catch (_: RuntimeException) {
            invalid()
        } catch (_: StackOverflowError) {
            invalid()
        }
    }

    private fun validate(data: DiaryBackup) {
        require(data.schemaVersion == BACKUP_VERSION)
        Instant.parse(data.exportedAt)
        with(data.profile) {
            requireNotNull(weeklySummary)
            require(id == 1 && age in 18..100 && height in 100.0..250.0 && weight in 30.0..400.0)
            require(activity in listOf(1.2, 1.375, 1.55, 1.725) && water in 1..10000)
            require(customKcal == null || customKcal in 1200..10000)
            require(changeKg == null || changeKg.isFinite())
            listOfNotNull(startDay, deadline, onlyDay).forEach { require(LocalDate.ofEpochDay(it).year in 1..9999) }
        }
        require(data.entries.map { it.id }.toSet().size == data.entries.size)
        require(data.recipes.map { it.id }.toSet().size == data.recipes.size)
        data.entries.forEach { row ->
            requireNotNull(row.meal)
            require(row.id in 1 until Long.MAX_VALUE && row.name.isNotBlank())
            require(row.kind in listOf("Food", "Recipe", "Steps", "Water", "Workout", "Weight"))
            require((row.kind == "Recipe" && row.day.isEmpty()) || LocalDate.parse(row.day).year in 1..9999)
            require(row.amount.isFinite() && row.amount > 0 && row.energy.isFinite())
            require(row.servingGrams == null || row.servingGrams.isFinite() && row.servingGrams > 0)
            with(row.nutrients) {
                require(listOfNotNull(kcal, protein, carbs, fat, saturatedFat, cholesterolMg, sodiumMg,
                    fiber, sugars).all { it.isFinite() && it >= 0 })
            }
        }
        data.recipes.forEach { require(it.id in 1 until Long.MAX_VALUE && it.valid()) }
    }
}
