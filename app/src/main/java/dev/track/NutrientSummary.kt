package dev.track

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import dev.track.domain.Nutrition
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import kotlin.math.roundToInt

@Composable
@OptIn(ExperimentalMaterial3Api::class)
internal fun NutrientSummary(day: Day, close: () -> Unit) {
    var weekly by rememberSaveable { mutableStateOf(false) }
    var dateText by rememberSaveable(day.date) { mutableStateOf(day.date.toString()) }
    var showAll by rememberSaveable { mutableStateOf(false) }
    val end = LocalDate.parse(dateText)
    val start = end.minusDays(if (weekly) 6 else 0)
    val entries = day.history.filter { it.kind == "Food" && it.day >= start.toString() && it.day <= dateText }
    val total = entries.map { it.nutrients }.reduceOrNull(Nutrition::plus) ?: Nutrition()
    val energy = listOf(total.fat * 9, total.carbs * 4, total.protein * 4)
    val fractions = energy.map { if (energy.sum() > 0) it / energy.sum() else 0.0 }
    val colors = listOf(Color(0xffe6a04f), Color(0xff4bb6ae), Color(0xffa798e4))
    val dateFormat = remember { DateTimeFormatter.ofPattern("d MMM yyyy") }
    Dialog(onDismissRequest = { if (showAll) showAll = false else close() },
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        Surface(Modifier.fillMaxSize()) {
            Column(Modifier.safeDrawingPadding().padding(horizontal = 18.dp).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    TextButton({ if (showAll) showAll = false else close() }) { Text("Back") }
                    Title(if (showAll) "All nutrients" else "Macronutrients")
                }
                PrimaryTabRow(selectedTabIndex = if (weekly) 1 else 0) {
                    Tab(selected = !weekly, onClick = { weekly = false }, text = { Text("Daily") })
                    Tab(selected = weekly, onClick = { weekly = true }, text = { Text("Weekly") })
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    TextButton({ dateText = end.minusDays(if (weekly) 7 else 1).toString() }) { Text("‹") }
                    Text(if(weekly) "${start.format(dateFormat)} – ${end.format(dateFormat)}" else end.format(dateFormat),
                        Modifier.weight(1f), textAlign = androidx.compose.ui.text.style.TextAlign.Center)
                    TextButton({
                        dateText = minOf(end.plusDays(if(weekly) 7 else 1), LocalDate.now()).toString()
                    }, enabled = end < LocalDate.now()) { Text("›") }
                }
                Panel {
                    val track = MaterialTheme.colorScheme.surfaceVariant
                    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                        Canvas(Modifier.size(142.dp).padding(12.dp)) {
                            val stroke = Stroke(17.dp.toPx())
                            drawCircle(track, style = stroke)
                            var startAngle = -90f
                            fractions.forEachIndexed { index, fraction ->
                                val sweep = (fraction * 360).toFloat()
                                if (sweep > 0) drawArc(colors[index], startAngle, sweep, false, style = stroke)
                                startAngle += sweep
                            }
                        }
                        Text("${total.kcal.pretty()} kcal")
                    }
                    NutrientRow("Fat", total.fat, "g", fractions[0])
                    NutrientRow("    Saturated Fat", total.saturatedFat, "g")
                    NutrientRow("    Cholesterol", total.cholesterolMg, "mg")
                    NutrientRow("    Sodium", total.sodiumMg, "mg")
                    HorizontalDivider()
                    NutrientRow("Carbohydrates", total.carbs, "g", fractions[1])
                    NutrientRow("    Fiber", total.fiber, "g")
                    NutrientRow("    Sugars", total.sugars, "g")
                    HorizontalDivider()
                    NutrientRow("Protein", total.protein, "g", fractions[2])
                    Text("Percentages show the share of energy from the three macros.", style = MaterialTheme.typography.bodySmall)
                    if (!showAll) TextButton({ showAll = true }) { Text("View All Nutrients") }
                }
                if (showAll) Panel {
                    Title("Logged foods")
                    if (entries.isEmpty()) Text("No meals logged in this period.")
                    entries.forEach {
                        Text("${it.name} · ${it.meal}")
                        Text("Protein ${it.nutrients.protein.pretty()} g · Carbs ${it.nutrients.carbs.pretty()} g · Fat ${it.nutrients.fat.pretty()} g")
                        NutrientRow("Saturated fat", it.nutrients.saturatedFat, "g")
                        NutrientRow("Cholesterol", it.nutrients.cholesterolMg, "mg")
                        NutrientRow("Sodium", it.nutrients.sodiumMg, "mg")
                        NutrientRow("Fiber", it.nutrients.fiber, "g")
                        NutrientRow("Sugars", it.nutrients.sugars, "g")
                        HorizontalDivider()
                    }
                }
            }
        }
    }
}

@Composable
private fun NutrientRow(label: String, amount: Double?, unit: String, fraction: Double? = null) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(label, Modifier.weight(1f))
        val percentage = fraction?.let { " · ${(it * 100).roundToInt()}%" }.orEmpty()
        Text(amount?.let { "${it.pretty()} $unit$percentage" } ?: "Not available")
    }
}
