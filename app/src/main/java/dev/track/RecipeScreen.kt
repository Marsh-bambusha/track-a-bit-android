package dev.track

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.track.data.Ingredient
import dev.track.data.Recipe
import dev.track.domain.Nutrition

@Composable
internal fun RecipeScreen(day: Day, model: DiaryModel, meals: List<String>, initialMeal: Int) {
    val recipes by model.recipes.collectAsStateWithLifecycle(emptyList())
    var editing by remember { mutableStateOf(false) }
    var selectedId by rememberSaveable { mutableLongStateOf(0) }
    val selected = recipes.firstOrNull { it.id == selectedId }
    Title("Recipes")
    if (editing) {
        RecipeEditor(model, meals, initialMeal, { editing = false }) {
            model.saveRecipe(it)
            editing = false
        }
    } else if (selected != null) {
        RecipePortion(selected, meals, initialMeal, { selectedId = 0 }) { servings, meal ->
            model.logRecipe(selected, day.date, meal, servings)
            selectedId = 0
        }
    } else {
        Button({ editing = true }) { Text("Create recipe") }
        if (recipes.isEmpty()) Text("Save a recipe to log it again later.")
        recipes.forEach { recipe ->
            Panel {
                Text(recipe.name, style = MaterialTheme.typography.titleMedium)
                Text("${recipe.servings.pretty()} servings · ${recipe.totalGrams.pretty()} g of ingredients")
                OutlinedButton({ selectedId = recipe.id }) { Text("Use recipe") }
            }
        }
    }
}

@Composable
private fun RecipeEditor(
    model: DiaryModel,
    meals: List<String>,
    initialMeal: Int,
    cancel: () -> Unit,
    save: (Recipe) -> Unit,
) {
    val name by field("Recipe name")
    val servings by field("Total servings", "1")
    val ingredients = remember { mutableStateListOf<Ingredient>() }
    var searching by remember { mutableStateOf(false) }
    var manual by remember { mutableStateOf(false) }
    val recipe = Recipe(name.trim(), servings.toDoubleOrNull() ?: 0.0, ingredients.toList())
    ingredients.forEachIndexed { index, part ->
        Panel {
            Text("${part.name} · ${part.grams.pretty()} g")
            Text("${part.nutrition.kcal.pretty()} kcal")
            TextButton({ ingredients.removeAt(index) }) { Text("Remove ${part.name}") }
        }
    }
    OutlinedButton({ model.clearResults(); searching = true }) { Text("Search ingredient") }
    if (!manual) OutlinedButton({ manual = true }) { Text("Enter ingredient manually") }
    if (manual) ManualIngredient {
        ingredients.add(it)
        manual = false
    }
    if (searching) FoodSearchWindow(
        model, meals, initialMeal, "100",
        onClose = { model.clearResults(); searching = false },
        ingredientMode = true,
    ) { food, grams, _ ->
        ingredients.add(Ingredient(food.name, grams, food.nutrients))
        model.clearResults()
        searching = false
    }
    if (recipe.valid()) NutritionDetails("Per serving", recipe.total * (1.0 / recipe.servings))
    Button({ save(recipe) }, enabled = recipe.valid()) { Text("Save recipe") }
    TextButton(cancel) { Text("Cancel recipe") }
}

@Composable
private fun ManualIngredient(add: (Ingredient) -> Unit) {
    Panel {
        val name by field("Ingredient name")
        val grams by field("Ingredient weight (g)", "100")
        Text("Nutrition per 100 g")
        val kcal by field("Ingredient calories")
        val protein by field("Ingredient protein (g)")
        val carbs by field("Ingredient carbs (g)")
        val fat by field("Ingredient fat (g)")
        val item = Ingredient(
            name.trim(), grams.toDoubleOrNull() ?: 0.0,
            Nutrition(kcal.toDoubleOrNull() ?: -1.0, protein.toDoubleOrNull() ?: -1.0,
                carbs.toDoubleOrNull() ?: -1.0, fat.toDoubleOrNull() ?: -1.0),
        )
        Button({ add(item) }, enabled = item.valid()) { Text("Add manual ingredient") }
    }
}

@Composable
private fun RecipePortion(
    recipe: Recipe,
    meals: List<String>,
    initialMeal: Int,
    back: () -> Unit,
    log: (Double, String) -> Unit,
) {
    Title(recipe.name)
    Text("${recipe.servings.pretty()} servings in the batch")
    recipe.ingredients.forEach { Text("${it.name} · ${it.grams.pretty()} g") }
    NutritionDetails("Whole recipe", recipe.total)
    NutritionDetails("Per serving", recipe.total * (1.0 / recipe.servings))
    val input by field("Servings eaten", "1")
    var meal by rememberSaveable { mutableIntStateOf(initialMeal) }
    Choices(meals, meal) { meal = it }
    val eaten = input.toDoubleOrNull()
    val portion = eaten?.takeIf { it > 0 && it <= recipe.servings }
    if (portion != null) {
        NutritionDetails("Selected portion", recipe.total * (portion / recipe.servings))
    } else {
        Text("Enter more than 0 and up to ${recipe.servings.pretty()} servings.")
    }
    Button({ portion?.let { log(it, meals[meal]) } }, enabled = portion != null) { Text("Log recipe serving") }
    TextButton(back) { Text("Back to recipes") }
}
