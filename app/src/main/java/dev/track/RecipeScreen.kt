package dev.track

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.track.data.Ingredient
import dev.track.data.ImportedIngredient
import dev.track.data.RecipeDraft
import dev.track.data.Recipe
import dev.track.domain.Nutrition

@Composable
internal fun RecipeScreen(day: Day, model: DiaryModel, meals: List<String>, initialMeal: Int) {
    val recipes by model.recipes.collectAsStateWithLifecycle(emptyList())
    var editing by remember { mutableStateOf(false) }
    var importing by remember { mutableStateOf(false) }
    var draft by remember { mutableStateOf<RecipeDraft?>(null) }
    var selectedId by rememberSaveable { mutableLongStateOf(0) }
    val selected = recipes.firstOrNull { it.id == selectedId }
    Title("Recipes")
    if (importing) {
        RecipeImportScreen({ importing = false }) {
            draft = it
            importing = false
            editing = true
        }
    } else if (editing) {
        RecipeEditor(model, meals, initialMeal, draft, { editing = false; draft = null }) {
            model.saveRecipe(it)
            editing = false
            draft = null
        }
    } else if (selected != null) {
        RecipePortion(selected, meals, initialMeal, { selectedId = 0 }) { servings, meal ->
            model.logRecipe(selected, day.date, meal, servings)
            selectedId = 0
        }
    } else {
        Button({ editing = true }) { Text("Create recipe") }
        OutlinedButton({ importing = true }) { Text("Import recipe") }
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
    draft: RecipeDraft?,
    cancel: () -> Unit,
    save: (Recipe) -> Unit,
) {
    val name by field("Recipe name", draft?.name.orEmpty())
    val servings by field("Total servings", if(draft == null) "1" else draft.servings?.pretty().orEmpty())
    val ingredients = remember { mutableStateListOf<Ingredient>() }
    val unreviewed = remember(draft) { mutableStateListOf<ImportedIngredient>().apply { addAll(draft?.ingredients.orEmpty()) } }
    var reviewing by remember { mutableStateOf<ImportedIngredient?>(null) }
    var searching by remember { mutableStateOf(false) }
    var manual by remember { mutableStateOf(false) }
    val recipe = Recipe(name.trim(), servings.toDoubleOrNull() ?: 0.0, ingredients.toList())
    if (unreviewed.isNotEmpty()) Text("Review imported ingredients before saving.")
    unreviewed.toList().forEach { line ->
        Panel {
            Text(line.text)
            if (line.grams == null) Text("Confirm the weight in grams.")
            TextButton({ reviewing = line; manual = false; model.clearResults(); searching = true }) { Text("Match food") }
            TextButton({ reviewing = line; manual = true }) { Text("Enter nutrition") }
            TextButton({ unreviewed.remove(line); if (reviewing == line) { reviewing = null; manual = false } }) { Text("Discard line") }
        }
    }
    ingredients.forEachIndexed { index, part ->
        Panel {
            Text("${part.name} · ${part.grams.pretty()} g")
            Text("${part.nutrition.kcal.pretty()} kcal")
            TextButton({ ingredients.removeAt(index) }) { Text("Remove ${part.name}") }
        }
    }
    OutlinedButton({ reviewing = null; manual = false; model.clearResults(); searching = true }) { Text("Search ingredient") }
    if (!manual) OutlinedButton({ reviewing = null; manual = true }) { Text("Enter ingredient manually") }
    if (manual) key(reviewing) {
        ManualIngredient(reviewing?.name.orEmpty(), reviewing?.grams?.pretty() ?: if(reviewing == null) "100" else "") {
            ingredients.add(it)
            reviewing?.let(unreviewed::remove)
            reviewing = null
            manual = false
        }
    }
    if (searching) FoodSearchWindow(
        model, meals, initialMeal, reviewing?.grams?.pretty() ?: if(reviewing == null) "100" else "",
        onClose = { model.clearResults(); searching = false; reviewing = null },
        ingredientMode = true,
        initialQuery = reviewing?.name.orEmpty(),
    ) { food, grams, _ ->
        ingredients.add(Ingredient(food.name, grams, food.nutrients))
        reviewing?.let(unreviewed::remove)
        reviewing = null
        model.clearResults()
        searching = false
    }
    if (recipe.valid()) NutritionDetails("Per serving", recipe.total * (1.0 / recipe.servings))
    Button({ save(recipe) }, enabled = recipe.valid() && unreviewed.isEmpty()) { Text("Save recipe") }
    TextButton(cancel) { Text("Cancel recipe") }
}

@Composable
private fun ManualIngredient(initialName: String, initialGrams: String, add: (Ingredient) -> Unit) {
    Panel {
        val name by field("Ingredient name", initialName)
        val grams by field("Ingredient weight (g)", initialGrams)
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
