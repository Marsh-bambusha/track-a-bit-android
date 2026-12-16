package dev.track

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.health.connect.client.HealthConnectClient
import androidx.health.connect.client.PermissionController
import androidx.health.connect.client.permission.HealthPermission
import androidx.health.connect.client.records.StepsRecord
import androidx.health.connect.client.request.AggregateRequest
import androidx.health.connect.client.time.TimeRangeFilter
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import dev.track.domain.Nutrition
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay

internal fun mealWeek(day: Day): List<Pair<LocalDate, Boolean>> {
    val loggedDates = day.history.filter { it.kind == "Food" }.map { it.day }.toSet()
    return (6L downTo 0L).map { offset ->
        val date = day.date.minusDays(offset)
        date to (date.toString() in loggedDates)
    }
}

@Composable
internal fun MealWeek(day: Day) {
    val week = mealWeek(day)
    val formatter = remember { DateTimeFormatter.ofPattern("EEE") }
    Panel {
        Text("7-day meal streak", style = MaterialTheme.typography.titleMedium)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            week.forEach { (date, logged) ->
                val colors = MaterialTheme.colorScheme
                Column(Modifier.weight(1f).semantics(mergeDescendants = true) {
                    contentDescription = "${date.format(formatter)} ${date.dayOfMonth}: " +
                        if (logged) "food logged" else "no food logged"
                }, horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(date.format(formatter), style = MaterialTheme.typography.labelSmall)
                    Surface(
                        shape = CircleShape,
                        color = if (logged) colors.primaryContainer else colors.surfaceVariant,
                        contentColor = if (logged) colors.onPrimaryContainer else colors.onSurfaceVariant,
                        modifier = Modifier.size(28.dp),
                    ) {
                        Box(contentAlignment = Alignment.Center) { Text(date.dayOfMonth.toString()) }
                    }
                }
            }
        }
        Text("${week.count { it.second }} of 7 days logged · ${streak(day.history, day.date)} consecutive days",
            style = MaterialTheme.typography.bodySmall)
    }
}

internal enum class MacroKind(val label: String, val grams: (Nutrition) -> Double) {
    PROTEIN("Protein", { it.protein }), CARBS("Carbs", { it.carbs }), FAT("Fat", { it.fat }),
}

@Composable
internal fun MacroDetails(day: Day, target: Nutrition, macro: MacroKind, close: () -> Unit) {
    val amount = macro.grams(day.eaten)
    val goal = macro.grams(target)
    val remaining = goal - amount
    AlertDialog(
        onDismissRequest = close,
        title = { Text(macro.label) },
        text = {
            Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("${amount.pretty()} g eaten · ${goal.pretty()} g goal")
                Text(if (remaining >= 0) "${remaining.pretty()} g remaining" else "${(-remaining).pretty()} g over goal")
                val foods = day.rows.filter { it.kind == "Food" && macro.grams(it.nutrients) > 0 }
                if (foods.isEmpty()) Text("No logged foods contribute to this total.")
                foods.groupBy { it.meal }.forEach { (meal, entries) ->
                    HorizontalDivider()
                    Text(meal.ifBlank { "Unassigned meal" }, style = MaterialTheme.typography.titleSmall)
                    entries.forEach { Text("${it.name} · ${macro.grams(it.nutrients).pretty()} g") }
                }
            }
        },
        confirmButton = { TextButton(close) { Text("Done") } },
    )
}

private val readStepsPermission = HealthPermission.getReadPermission(StepsRecord::class)

internal data class StepReading(val status: BurnStatus, val count: Long? = null)

internal suspend fun readDailySteps(client: HealthConnectClient, date: LocalDate): StepReading = try {
    if (readStepsPermission !in client.permissionController.getGrantedPermissions()) {
        StepReading(BurnStatus.NEEDS_ACCESS)
    } else {
        val zone = ZoneId.systemDefault()
        val range = TimeRangeFilter.between(date.atStartOfDay(zone).toInstant(), date.plusDays(1).atStartOfDay(zone).toInstant())
        val metric = StepsRecord.COUNT_TOTAL
        val count = client.aggregate(AggregateRequest(setOf(metric), range))[metric]
        if (count == null) StepReading(BurnStatus.EMPTY) else StepReading(BurnStatus.SYNCED, count)
    }
} catch (e: CancellationException) {
    throw e
} catch (_: SecurityException) {
    StepReading(BurnStatus.NEEDS_ACCESS)
} catch (_: Exception) {
    StepReading(BurnStatus.ERROR)
}

@Composable
internal fun DaySteps(day: Day) {
    val context = LocalContext.current
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    var refresh by remember { mutableIntStateOf(0) }
    var reading by remember(day.date) { mutableStateOf(StepReading(BurnStatus.CHECKING)) }
    val request = rememberLauncherForActivityResult(PermissionController.createRequestPermissionResultContract()) {
        refresh++
    }
    LaunchedEffect(day.date, refresh, lifecycle) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            do {
                reading = try {
                    if (HealthConnectClient.getSdkStatus(context) == HealthConnectClient.SDK_AVAILABLE)
                        readDailySteps(HealthConnectClient.getOrCreate(context), day.date)
                    else StepReading(BurnStatus.UNAVAILABLE)
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                    StepReading(BurnStatus.ERROR)
                }
                delay(60000)
            } while (day.date == LocalDate.now())
        }
    }
    val status = reading.status
    val local = day.rows.filter { it.kind == "Steps" }.sumOf { it.amount }.toLong()
    val detail = when (status) {
        BurnStatus.SYNCED -> "Health Connect"
        BurnStatus.NEEDS_ACCESS -> "Connect to read your step count"
        BurnStatus.CHECKING -> "Checking Health Connect…"
        BurnStatus.EMPTY -> "No step records in Health Connect"
        BurnStatus.ERROR -> "Step sync unavailable"
        BurnStatus.UNAVAILABLE -> "Health Connect unavailable"
    }
    Panel {
        Text("Daily steps", style = MaterialTheme.typography.titleMedium)
        Text(reading.count?.let { "$it steps" } ?: if (local > 0) "$local steps logged manually" else "No step count yet")
        Text(detail, style = MaterialTheme.typography.bodySmall)
        if (status == BurnStatus.NEEDS_ACCESS) TextButton({
            try { request.launch(setOf(readStepsPermission)) }
            catch (_: android.content.ActivityNotFoundException) { reading = StepReading(BurnStatus.UNAVAILABLE) }
        }) { Text("Connect steps") }
        if (status in setOf(BurnStatus.SYNCED, BurnStatus.EMPTY, BurnStatus.ERROR)) {
            TextButton({ refresh++ }) { Text("Sync steps") }
        }
    }
}
