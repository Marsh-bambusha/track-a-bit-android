package dev.track

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import com.google.mlkit.vision.codescanner.GmsBarcodeScanning
import dev.track.data.Entry
import dev.track.domain.Nutrition
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

private val productCode = Regex("[0-9]{8,14}")
private enum class ScanStage { INPUT, LOADING, FOUND, MISSING, EDIT }

@Composable
internal fun BarcodeFoodDialogs(
    model: DiaryModel,
    close: () -> Unit,
    pick: (Entry, Double) -> Unit,
) {
    val context = LocalContext.current
    var code by rememberSaveable { mutableStateOf("") }
    var initialScan by rememberSaveable { mutableStateOf(true) }
    var stage by remember { mutableStateOf(ScanStage.INPUT) }
    var food by remember { mutableStateOf<Entry?>(null) }
    var error by remember { mutableStateOf("") }

    fun scan() {
        error = ""
        stage = ScanStage.INPUT
        try {
            GmsBarcodeScanning.getClient(context).startScan()
                .addOnSuccessListener {
                    val scanned = it.rawValue.orEmpty()
                    if (productCode.matches(scanned)) {
                        code = scanned
                        stage = ScanStage.LOADING
                    } else error = "Use a numeric product barcode."
                }
                .addOnFailureListener { error = "Scanner unavailable. Enter the barcode below." }
        } catch (_: Exception) {
            error = "Scanner unavailable. Enter the barcode below."
        }
    }
    LaunchedEffect(Unit) {
        if (initialScan) {
            initialScan = false
            scan()
        }
    }
    LaunchedEffect(stage) {
        if (stage == ScanStage.LOADING) {
            model.lookupBarcode(code).fold(
                { food = it; stage = if (it == null) ScanStage.MISSING else ScanStage.FOUND },
                { error = "Barcode lookup failed. Check the connection and retry."; stage = ScanStage.INPUT },
            )
        }
    }

    when (stage) {
        ScanStage.INPUT -> AlertDialog(
            onDismissRequest = close, title = { Text("Barcode") },
            text = {
                Column {
                    if (error.isNotEmpty()) Text(error)
                    NumberBox("Barcode number", code, 14) { code = it }
                    TextButton(::scan) { Text("Scan Again") }
                }
            },
            confirmButton = { TextButton({ stage = ScanStage.LOADING }, enabled = productCode.matches(code)) { Text("Look up barcode") } },
            dismissButton = { TextButton(close) { Text("Cancel") } },
        )
        ScanStage.LOADING -> AlertDialog(
            onDismissRequest = close, title = { Text("Looking up barcode") },
            text = { CircularProgressIndicator() },
            confirmButton = { TextButton(close) { Text("Cancel") } },
        )
        ScanStage.MISSING -> AlertDialog(
            onDismissRequest = close, title = { Text("Food Not Found") },
            text = { Text("We couldn't match this barcode. Please try again or create a new food.") },
            dismissButton = { TextButton(::scan) { Text("Scan Again") } },
            confirmButton = { TextButton({ stage = ScanStage.EDIT }) { Text("Create Food") } },
        )
        ScanStage.FOUND -> food?.let { match ->
            var grams by remember(match) { mutableStateOf((match.servingGrams ?: 100.0).pretty()) }
            val amount = grams.toDoubleOrNull()?.takeIf { it in 0.1..5000.0 } ?: 0.0
            AlertDialog(
                onDismissRequest = close, title = { Text(match.name) },
                text = {
                    Column(Modifier.verticalScroll(rememberScrollState())) {
                        match.brand?.let { Text(it) }
                        Text("Barcode $code")
                        if (match.nutrients.valid()) {
                            NumberBox("Serving (g)", grams) { grams = it }
                            NutritionDetails("Selected portion", match.nutrients * (amount / 100.0))
                        } else Text("Nutrition is incomplete. Edit the food before adding it.")
                    }
                },
                dismissButton = { TextButton({ stage = ScanStage.EDIT }) { Text("Edit food") } },
                confirmButton = {
                    TextButton({ pick(match, amount) }, enabled = match.nutrients.valid() && amount in 0.1..5000.0) {
                        Text("Add serving")
                    }
                },
            )
        }
        ScanStage.EDIT -> FoodEditor(food, code, { stage = if (food == null) ScanStage.MISSING else ScanStage.FOUND },
            save = model::saveBarcodeFood) {
            food = it
            stage = ScanStage.FOUND
        }
    }
}

@Composable
internal fun FoodEditor(
    initial: Entry?, barcode: String, close: () -> Unit, save: suspend (Entry) -> Entry, saved: (Entry) -> Unit,
) {
    val scope = rememberCoroutineScope()
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf("") }
    val n = initial?.nutrients
    fun value(number: Double?) = number?.takeIf { it >= 0 }?.toString().orEmpty()
    val labels = listOf("Food name", "Brand", "Serving size (g)", "Calories", "Protein (g)", "Carbohydrates (g)",
        "Fat (g)", "Saturated fat (g)", "Cholesterol (mg)", "Sodium (mg)", "Fiber (g)", "Sugars (g)")
    var values by rememberSaveable {
        mutableStateOf(arrayListOf(initial?.name.orEmpty(), initial?.brand.orEmpty(), value(initial?.servingGrams),
            value(n?.kcal), value(n?.protein), value(n?.carbs), value(n?.fat), value(n?.saturatedFat),
            value(n?.cholesterolMg), value(n?.sodiumMg), value(n?.fiber), value(n?.sugars)))
    }
    val name = values[0]
    val brand = values[1]
    val serving = values[2]
    val grams = serving.toDoubleOrNull()
    val numbers = values.drop(3).map { it.toDoubleOrNull() }
    val result = Nutrition(numbers[0] ?: -1.0, numbers[1] ?: -1.0, numbers[2] ?: -1.0, numbers[3] ?: -1.0,
        numbers[4], numbers[5], numbers[6], numbers[7], numbers[8])
    val valid = name.isNotBlank() && result.valid() && (serving.isBlank() || (grams != null && grams in 0.1..5000.0)) &&
        values.drop(7).all { it.isBlank() || it.toDoubleOrNull() != null }
    AlertDialog(onDismissRequest = { if (!busy) close() },
        title = { Text(if (initial == null) "Create food" else "Edit food") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Text("Barcode $barcode · saved on this device")
                Text("Enter nutrients per 100 g. Leave unknown values blank.")
                labels.forEachIndexed { i, label ->
                    OutlinedTextField(values[i], { text ->
                        values = ArrayList(values).apply { set(i, text.take(100)) }
                    }, label = { Text(label) }, singleLine = true, modifier = Modifier.fillMaxWidth())
                }
                if (error.isNotEmpty()) Text(error)
            }
        },
        dismissButton = { TextButton(close, enabled = !busy) { Text("Cancel") } },
        confirmButton = {
            TextButton({
                busy = true
                scope.launch {
                    try {
                        saved(save(Entry("", "Recipe", name.trim(), 100.0, result,
                            barcode = barcode, brand = brand.trim().ifBlank { null }, servingGrams = grams)))
                    } catch (e: CancellationException) {
                        throw e
                    } catch (_: Exception) {
                        error = "Couldn't save the food. Try again."
                    } finally {
                        busy = false
                    }
                }
            }, enabled = valid && !busy) { Text("Save food") }
        },
    )
}
