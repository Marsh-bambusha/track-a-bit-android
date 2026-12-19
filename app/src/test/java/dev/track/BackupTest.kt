package dev.track

import dev.track.data.*
import dev.track.domain.Nutrition
import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test

class BackupTest {
    private val nutrients = Nutrition(110.5, 4.0, 18.0, 2.5, sodiumMg = 12.3)
    private val sample = DiaryBackup(
        exportedAt = "2026-01-02T12:34:56Z",
        profile = Profile(35, 160.0, 60.0, false, 1.375, 100, 1800, true, true,
            changeKg = 2.0, startDay = 20000, deadline = 20070, customKcal = 2000, onlyDay = 20005, weeklySummary = true),
        entries = listOf("Food", "Recipe", "Weight", "Water", "Workout", "Steps").mapIndexed { i, kind ->
            Entry(if (kind == "Recipe") "" else "2026-01-02", kind, "Sample", 100.0,
                nutrients, "Lunch", 2.0, i + 1L, "0123456789012", "Sample brand", 45.0)
        },
        recipes = listOf(Recipe("Sample", 2.5, listOf(Ingredient("Test", 50.0, nutrients)), 44)),
    )

    @Test fun roundTrip() {
        assertEquals(sample, BackupJson.decode(BackupJson.encode(sample).inputStream()))
        val system = sample.copy(profile = sample.profile.copy(followSystem = true))
        assertEquals(system, BackupJson.decode(BackupJson.encode(system).inputStream()))
        val legacy = BackupJson.encode(sample).decodeToString().replace(",\"followSystem\":false", "")
        assertEquals(sample, BackupJson.decode(legacy.byteInputStream()))
    }

    @Test fun unknownVersion() {
        val error = assertThrows(BackupProblem::class.java) {
            BackupJson.decode("""{"schemaVersion":55}""".byteInputStream())
        }
        assertTrue(error.explanation.contains("Unsupported"))
    }

    @Test fun rejectInvalidDocuments() {
        val json = BackupJson.encode(sample).decodeToString()
        for (invalid in listOf("", "{}", json.dropLast(3), json + "{}", json.replace("\"age\":35", "\"age\":0"),
            json.replace("\"weeklySummary\":true", "\"unknown\":true"), json.replace("\"id\":3,", "\"id\":2,"))) {
            assertThrows(BackupProblem::class.java) { BackupJson.decode(invalid.byteInputStream()) }
        }
    }
}
