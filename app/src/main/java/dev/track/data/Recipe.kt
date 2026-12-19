package dev.track.data

import androidx.room.Entity
import androidx.room.PrimaryKey
import androidx.room.TypeConverter
import com.google.gson.Gson
import dev.track.domain.Nutrition

data class Ingredient(val name: String, val grams: Double, val per100g: Nutrition) {
    val nutrition get() = per100g * (grams / 100.0)
    fun valid() = name.isNotBlank() && grams in 0.1..5000.0 && per100g.valid()
}

@Entity
data class Recipe(
    val name: String,
    val servings: Double,
    val ingredients: List<Ingredient>,
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
) {
    val totalGrams get() = ingredients.sumOf { it.grams }
    val total get() = ingredients.map(Ingredient::nutrition).reduceOrNull(Nutrition::plus) ?: Nutrition()
    fun valid() = name.isNotBlank() && servings in 0.1..500.0 &&
        ingredients.isNotEmpty() && ingredients.all(Ingredient::valid)

    fun portion(day: String, meal: String, servingsEaten: Double): Entry {
        require(valid() && servingsEaten.isFinite() && servingsEaten > 0 && servingsEaten <= servings)
        val fraction = servingsEaten / servings
        return Entry(day, "Food", name, totalGrams * fraction, total * fraction, meal)
    }
}

class RecipeConverters {
    private val gson = Gson()

    @TypeConverter fun encodeIngredients(ingredients: List<Ingredient>): String = gson.toJson(ingredients)

    @TypeConverter fun decodeIngredients(json: String): List<Ingredient> =
        gson.fromJson(json, Array<Ingredient>::class.java).toList()
}
