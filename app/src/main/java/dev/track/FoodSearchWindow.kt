package dev.track

import android.app.Activity
import android.content.Intent
import android.speech.RecognizerIntent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.track.data.Entry
import dev.track.data.Recipe
import dev.track.domain.Nutrition
import java.util.Locale


@Composable
internal fun FoodSearchWindow(
    model: DiaryModel,
    meals: List<String>,
    initialMeal: Int,
    initialGrams: String,
    onClose: () -> Unit,
    onCreateCustom: (() -> Unit)? = null,
    ingredientMode: Boolean = false,
    day: Day? = null,
    onBatch: ((List<Entry>) -> Unit)? = null,
    initialQuery: String = "",
    onLog: (Entry, Double, Int) -> Unit,
) {
    var query by rememberSaveable { mutableStateOf(initialQuery) }
    var selectedFood by remember { mutableStateOf<Entry?>(null) }
    var showSources by rememberSaveable { mutableStateOf(false) }
    var tab by rememberSaveable { mutableIntStateOf(0) }
    var meal by rememberSaveable { mutableIntStateOf(initialMeal) }
    var limit by remember(query, tab) { mutableIntStateOf(10) }
    var showMeals by remember { mutableStateOf(false) }
    var barcodeOpen by rememberSaveable { mutableStateOf(false) }
    var error by remember { mutableStateOf("") }
    val queued = remember { mutableStateListOf<Entry>() }
    val results by model.searchState.collectAsStateWithLifecycle()
    val recipes by model.recipes.collectAsStateWithLifecycle(emptyList())
    val recent = remember(day?.history) {
        day?.history.orEmpty().filter { it.kind == "Food" }
            .groupBy { it.day to it.meal }.entries.take(12)
    }
    val saved = day?.history.orEmpty().filter { it.kind == "Recipe" }.distinctBy { it.name.lowercase(Locale.ROOT) }
    fun matches(name: String) = query.isBlank() || name.contains(query.trim(), ignoreCase = true)
    fun queue(food: Entry, grams: Double) {
        if (grams in 0.1..5000.0 && food.nutrients.valid()) {
            queued.add(food.copy(id=0, day=day?.date?.toString().orEmpty(), kind="Food", amount=grams))
        } else error = "Open the item to check its nutrition and serving size."
    }
    fun recipeFood(recipe: Recipe) = Entry("", "Food", recipe.name, 100.0,
        recipe.total * (100.0 / recipe.totalGrams), brand = "Saved recipe",
        servingGrams = recipe.totalGrams / recipe.servings)

    val voice = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            result.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)?.firstOrNull()?.let {
                query = it.take(100)
            }
        }
    }
    Dialog(
        onDismissRequest = { if (selectedFood != null) selectedFood = null else onClose() },
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false),
    ) {
        val keyboard = LocalSoftwareKeyboardController.current
        Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
            Column(Modifier.fillMaxSize().safeDrawingPadding().imePadding().padding(horizontal = 14.dp)) {
                val selected = selectedFood
                if (selected != null) {
                    TextButton({ selectedFood = null }) { Text("Back") }
                    val serving = if (ingredientMode) initialGrams else selected.servingGrams?.pretty() ?: initialGrams
                    FoodServing(selected, meals, meal, serving, ingredientMode, onBatch != null) { food, grams, index ->
                        if (!ingredientMode && onBatch != null) {
                            meal = index
                            queue(food, grams)
                            selectedFood = null
                        } else onLog(food, grams, index)
                    }
                } else {
                    val focus = remember { FocusRequester() }
                    LaunchedEffect(Unit) { focus.requestFocus() }
                    LaunchedEffect(query, tab) {
                        error = ""
                        if (tab == 0) model.searchFoodPicker(query) else model.clearResults()
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        TextButton(onClose) {
                            Text("←", Modifier.semantics { contentDescription = "Back" })
                        }
                        OutlinedTextField(
                            value = query,
                            onValueChange = { query = it.take(100) },
                            label = { Text("Dish or product") },
                            placeholder = { Text("Search for ${meals[meal].lowercase(Locale.ROOT)}") },
                            trailingIcon = {
                                TextButton({
                                    try {
                                        voice.launch(Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
                                            .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM))
                                    } catch (_: android.content.ActivityNotFoundException) {
                                        error = "Voice search is unavailable on this device."
                                    }
                                }) { Text("🎙", Modifier.semantics { contentDescription = "Voice search" }) }
                            },
                            shape = CircleShape,
                            colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = MaterialTheme.colorScheme.primary, unfocusedBorderColor = MaterialTheme.colorScheme.primary),
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                            modifier = Modifier.weight(1f).focusRequester(focus),
                        )
                    }
                    if (!ingredientMode) Row(Modifier.fillMaxWidth().selectableGroup()) {
                        listOf("All", "My Foods", "Meals", "Recipes").forEachIndexed { index, label ->
                            Column(Modifier.weight(1f).selectable(tab == index, role = Role.Tab, onClick = { tab = index }),
                                horizontalAlignment = Alignment.CenterHorizontally) {
                                Text(label, Modifier.padding(vertical = 12.dp), style = MaterialTheme.typography.labelLarge)
                                HorizontalDivider(thickness = 2.dp, color = if (tab == index) MaterialTheme.colorScheme.primary else Color.Transparent)
                            }
                        }
                    }
                    if (error.isNotBlank()) Text(error, color = MaterialTheme.colorScheme.error)
                    val candidates = when (tab) {
                        0 -> (results.foods + saved.filter { query.length >= 2 && matches(it.name) } +
                            recipes.filter { query.length >= 2 && matches(it.name) }.map(::recipeFood))
                            .distinctBy { it.name.lowercase(Locale.ROOT) to it.nutrients }
                        1 -> saved.filter { matches(it.name) }
                        3 -> recipes.filter { matches(it.name) }.map(::recipeFood)
                        else -> emptyList()
                    }
                    LazyColumn(Modifier.weight(1f).fillMaxWidth(), contentPadding = PaddingValues(vertical = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (tab == 0 && results.message.isNotBlank()) item {
                            Text(results.message, style = MaterialTheme.typography.bodySmall)
                        }
                        items(candidates.take(limit)) { food ->
                            SearchFoodCard(food, {
                                keyboard?.hide()
                                selectedFood = food
                            }, if (ingredientMode || onBatch == null) null else {
                                { queue(food, food.servingGrams ?: initialGrams.toDoubleOrNull() ?: 100.0) }
                            })
                        }
                        if (candidates.size > limit) item {
                            Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                                TextButton({ limit += 10 }) { Text("Show More ⌄") }
                            }
                        }
                        if (tab in listOf(0, 1) && onCreateCustom != null) item {
                            TextButton({ keyboard?.hide(); onCreateCustom() }) { Text("Create custom food") }
                        }
                        if (tab in listOf(0, 2) && !ingredientMode) {
                            item { Title("Recent Meals") }
                            val shownMeals = recent.filter { (group, foods) ->
                                matches(group.second) || foods.any { matches(it.name) }
                            }
                            if (shownMeals.isEmpty()) item { Text("No matching meals.") }
                            items(shownMeals) { (group, foods) ->
                                Card(Modifier.fillMaxWidth()) {
                                    Column(Modifier.padding(14.dp)) {
                                        Text(group.second.ifBlank { "Meal" }, fontWeight = FontWeight.Bold)
                                        Text("${group.first} · ${foods.sumOf { it.nutrients.kcal }.pretty()} kcal · ${foods.size} items")
                                        Text(foods.joinToString { it.name })
                                        if (onBatch != null) TextButton({
                                            foods.filter { it.amount > 0 }.forEach {
                                                queue(it.copy(nutrients = it.nutrients * (100.0 / it.amount)), it.amount)
                                            }
                                        }) { Text("Add meal") }
                                    }
                                }
                            }
                        }
                        item { TextButton({ keyboard?.hide(); showSources = true }) { Text("Sources") } }
                    }
                    if (!ingredientMode && onBatch != null) {
                        if (queued.isNotEmpty()) TextButton({ queued.removeAt(queued.lastIndex) }) {
                            Text("Remove last · ${queued.last().name}")
                        }
                        Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalAlignment = Alignment.CenterVertically) {
                            Box(Modifier.weight(1f)) {
                                OutlinedButton({ showMeals = true }) { Text("${meals[meal]} ⌄") }
                                DropdownMenu(showMeals, { showMeals = false }) {
                                    meals.forEachIndexed { index, label ->
                                        DropdownMenuItem(text = { Text(label) }, onClick = { meal = index; showMeals = false })
                                    }
                                }
                            }
                            OutlinedButton({ keyboard?.hide(); barcodeOpen = true }) { Text("Barcode") }
                            Button({ onBatch(queued.map { it.copy(meal = meals[meal]) }) }, enabled = queued.isNotEmpty()) {
                                Text("✓ ${queued.size}", Modifier.semantics { contentDescription = "Log selected items" })
                            }
                        }
                    }
                }
            }
        }
    }
    if (barcodeOpen) BarcodeFoodDialogs(model, { barcodeOpen = false }) { food, grams ->
        queue(food, grams)
        barcodeOpen = false
    }
    if (showSources) AlertDialog(
        onDismissRequest = { showSources = false },
        title = { Text("Food data sources") },
        text = { Column(Modifier.verticalScroll(rememberScrollState())) { FoodSearchSources() } },
        confirmButton = { TextButton({ showSources = false }) { Text("Done") } },
    )
}

@Composable
private fun SearchFoodCard(food: Entry, open: () -> Unit, add: (() -> Unit)?) {
    Card(Modifier.fillMaxWidth().clickable(onClick = open)) {
        Row(Modifier.padding(12.dp), horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically) {
            Text(if (food.brand == "Saved recipe") "🥣" else "🍽")
            Column(Modifier.weight(1f)) {
                Text(food.name, fontWeight = FontWeight.Bold)
                food.brand?.takeIf { it.isNotBlank() }?.let { Text(it, style = MaterialTheme.typography.bodySmall) }
                val grams = food.servingGrams ?: 100.0
                Text("${(food.nutrients.kcal * grams / 100).pretty()} kcal per ${grams.pretty()} g",
                    style = MaterialTheme.typography.bodySmall)
                if (food.day.isNotBlank()) Text("📅 ${food.day}", style = MaterialTheme.typography.labelSmall)
            }
            if (add != null) FilledIconButton(add) {
                Text("+", Modifier.semantics { contentDescription = "Queue ${food.name}" })
            }
        }
    }
}

@Composable
private fun FoodServing(
    food: Entry,
    meals: List<String>,
    initialMeal: Int,
    initialGrams: String,
    ingredientMode: Boolean,
    queueMode: Boolean,
    onLog: (Entry, Double, Int) -> Unit,
) {
    var meal by rememberSaveable { mutableIntStateOf(initialMeal) }
    Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(food.name, style = MaterialTheme.typography.headlineSmall)
        if (!ingredientMode) Choices(meals, meal) { meal = it }
        val amount = PortionGrams(initialGrams)
        NutritionDetails("Selected portion", food.nutrients * (amount / 100.0))
        NutritionDetails("Per 100 g", food.nutrients)
        Button({ onLog(food, amount, meal) }, enabled = amount in 0.1..5000.0) {
            Text(when {
                ingredientMode -> "Add ingredient"
                queueMode -> "Queue serving"
                else -> "Log serving"
            })
        }
    }
}

@Composable
internal fun PortionGrams(initial: String): Double {
    var input by rememberSaveable { mutableStateOf(initial) }
    NumberBox("Serving (g)", input) { input = it }
    val grams = input.toDoubleOrNull()?.takeIf { it in 0.1..5000.0 } ?: 0.0
    val presets = listOf(25, 50, 100)
    Choices(presets.map { "$it g" }, presets.indexOfFirst { it.toDouble() == grams }) {
        input = presets[it].toString()
    }
    return grams
}

@Composable
internal fun NutritionDetails(label: String, nutrition: dev.track.domain.Nutrition) {
    Panel {
        Text(label, style = MaterialTheme.typography.titleMedium)
        Text("${nutrition.kcal.pretty()} kcal")
        Text("Protein ${nutrition.protein.pretty()} g · Carbs ${nutrition.carbs.pretty()} g · Fat ${nutrition.fat.pretty()} g")
    }
}

@Composable
private fun FoodNutrition(food: Entry) {
    val nutrients = food.nutrients
    Text(
        "${nutrients.kcal.pretty()} kcal · P ${nutrients.protein.pretty()} · C ${nutrients.carbs.pretty()} · F ${nutrients.fat.pretty()} g per 100 g",
        style = MaterialTheme.typography.bodySmall,
    )
}
