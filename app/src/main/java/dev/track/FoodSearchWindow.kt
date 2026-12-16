package dev.track

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.track.data.Entry

@Composable
internal fun FoodSearchWindow(
    model: DiaryModel,
    meals: List<String>,
    initialMeal: Int,
    initialGrams: String,
    onClose: () -> Unit,
    onCreateCustom: (() -> Unit)? = null,
    ingredientMode: Boolean = false,
    onLog: (Entry, Double, Int) -> Unit,
) {
    var query by rememberSaveable { mutableStateOf("") }
    var selectedFood by remember { mutableStateOf<Entry?>(null) }
    var showSources by rememberSaveable { mutableStateOf(false) }
    val results by model.searchState.collectAsStateWithLifecycle()

    Dialog(
        onDismissRequest = { if (selectedFood != null) selectedFood = null else onClose() },
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false),
    ) {
        val keyboard = LocalSoftwareKeyboardController.current
        Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
            Column(Modifier.fillMaxSize().safeDrawingPadding().imePadding().padding(horizontal = 16.dp)) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    TextButton({ if (selectedFood != null) selectedFood = null else onClose() }) {
                        Text(if (selectedFood != null) "Back" else "Close")
                    }
                    Text("Search food", Modifier.weight(1f), style = MaterialTheme.typography.titleLarge)
                    if (selectedFood == null) TextButton({
                        keyboard?.hide()
                        showSources = true
                    }) { Text("Sources") }
                }
                val selected = selectedFood
                if (selected == null) {
                    val focus = remember { FocusRequester() }
                    LaunchedEffect(Unit) { focus.requestFocus() }
                    LaunchedEffect(query) { model.searchFoodPicker(query) }
                    OutlinedTextField(
                        value = query,
                        onValueChange = { query = it.take(100) },
                        label = { Text("Dish or product") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                        modifier = Modifier.fillMaxWidth().focusRequester(focus),
                    )
                    if (onCreateCustom != null) TextButton({
                        keyboard?.hide()
                        onCreateCustom()
                    }) { Text("Create custom food") }
                    Box(Modifier.fillMaxWidth().weight(1f)) {
                        if (query.trim().length < 2) {
                            Text("Type at least two characters to search.", Modifier.padding(vertical = 12.dp))
                        } else key(query) {
                            LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(vertical = 8.dp)) {
                                if (results.message.isNotBlank()) item {
                                    Text(results.message, Modifier.padding(vertical = 8.dp), style = MaterialTheme.typography.bodySmall)
                                }
                                items(results.foods) { food ->
                                    Column(
                                        Modifier.fillMaxWidth().clickable {
                                            keyboard?.hide()
                                            selectedFood = food
                                        }.padding(vertical = 12.dp),
                                    ) {
                                        Text(food.name, style = MaterialTheme.typography.titleMedium)
                                        FoodNutrition(food)
                                    }
                                    HorizontalDivider()
                                }
                            }
                        }
                    }
                } else {
                    FoodServing(selected, meals, initialMeal, initialGrams, ingredientMode, onLog)
                }
            }
        }
    }
    if (showSources) AlertDialog(
        onDismissRequest = { showSources = false },
        title = { Text("Food data sources") },
        text = { Column(Modifier.verticalScroll(rememberScrollState())) { FoodSearchSources() } },
        confirmButton = { TextButton({ showSources = false }) { Text("Done") } },
    )
}

@Composable
private fun FoodServing(
    food: Entry,
    meals: List<String>,
    initialMeal: Int,
    initialGrams: String,
    ingredientMode: Boolean,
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
            Text(if (ingredientMode) "Add ingredient" else "Log serving")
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
