package dev.track

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.*
import androidx.health.connect.client.HealthConnectClient
import androidx.health.connect.client.PermissionController
import androidx.health.connect.client.permission.HealthPermission
import androidx.health.connect.client.records.ActiveCaloriesBurnedRecord
import androidx.health.connect.client.request.AggregateRequest
import androidx.health.connect.client.time.TimeRangeFilter
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import java.time.LocalDate
import java.time.ZoneId
import kotlin.math.roundToInt
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay

private val readBurn=HealthPermission.getReadPermission(ActiveCaloriesBurnedRecord::class)
enum class BurnStatus { UNAVAILABLE, CHECKING, NEEDS_ACCESS, EMPTY, SYNCED, ERROR }
data class BurnReading(val status:BurnStatus,val kcal:Double?=null) {
    fun displayed(day:Day)=(kcal?:day.workoutKcal).roundToInt()
}
suspend fun readBurned(client:HealthConnectClient,date:LocalDate):BurnReading {
    return try {
        if(readBurn !in client.permissionController.getGrantedPermissions())
            return BurnReading(BurnStatus.NEEDS_ACCESS)
        val zone=ZoneId.systemDefault()
        val interval=TimeRangeFilter.between(date.atStartOfDay(zone).toInstant(),date.plusDays(1).atStartOfDay(zone).toInstant())
        val metric=ActiveCaloriesBurnedRecord.ACTIVE_CALORIES_TOTAL
        val value=client.aggregate(AggregateRequest(setOf(metric),interval))[metric]?.inKilocalories
        if(value==null) BurnReading(BurnStatus.EMPTY) else BurnReading(BurnStatus.SYNCED,value)
    } catch(e:CancellationException) { throw e }
      catch(e:SecurityException) { BurnReading(BurnStatus.NEEDS_ACCESS) }
      catch(e:Exception) { BurnReading(BurnStatus.ERROR) }
}

@Composable
internal fun HealthConnectSummary(day: Day) {
    val context = LocalContext.current
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    var refresh by remember { mutableIntStateOf(0) }
    var burn by remember(day.date) { mutableStateOf(BurnReading(BurnStatus.CHECKING)) }
    var steps by remember(day.date) { mutableStateOf(StepReading(BurnStatus.CHECKING)) }
    val permissions = rememberLauncherForActivityResult(PermissionController.createRequestPermissionResultContract()) {
        refresh++
    }
    LaunchedEffect(day.date, refresh, lifecycle) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            do {
                try {
                    if (HealthConnectClient.getSdkStatus(context) == HealthConnectClient.SDK_AVAILABLE) {
                        val client = HealthConnectClient.getOrCreate(context)
                        burn = readBurned(client, day.date)
                        steps = readDailySteps(client, day.date)
                    } else {
                        burn = BurnReading(BurnStatus.UNAVAILABLE)
                        steps = StepReading(BurnStatus.UNAVAILABLE)
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                    burn = BurnReading(BurnStatus.ERROR)
                    steps = StepReading(BurnStatus.ERROR)
                }
                delay(60000)
            } while (day.date == LocalDate.now())
        }
    }
    val needed = buildSet {
        if (burn.status == BurnStatus.NEEDS_ACCESS) add(readBurn)
        if (steps.status == BurnStatus.NEEDS_ACCESS) add(readStepsPermission)
    }
    val local = day.rows.filter { it.kind == "Steps" }.sumOf { it.amount }.toLong()
    Panel {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Text("Health Connect", style = MaterialTheme.typography.titleMedium)
            val available = listOf(burn.status, steps.status).any { it !in setOf(BurnStatus.UNAVAILABLE, BurnStatus.CHECKING) }
            if (available) TextButton({
                if (needed.isEmpty()) refresh++ else try {
                    permissions.launch(needed)
                } catch (_: android.content.ActivityNotFoundException) {
                    burn = BurnReading(BurnStatus.UNAVAILABLE)
                    steps = StepReading(BurnStatus.UNAVAILABLE)
                }
            }) { Text(if (needed.isEmpty()) "Sync" else "Connect") }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            HealthMetric("Steps", steps.count?.let { "$it steps" } ?: if (local > 0) "$local steps" else "—",
                if (steps.count != null) "Synced" else if (local > 0) "Manually logged" else metricStatus(steps.status),
                Modifier.weight(1f))
            HealthMetric("Calories burned", "${burn.displayed(day)} kcal burned",
                if (burn.status == BurnStatus.SYNCED) "Active energy" else "Workout estimate",
                Modifier.weight(1f))
        }
    }
}

private fun metricStatus(status: BurnStatus): String = when(status) {
    BurnStatus.CHECKING -> "Checking"
    BurnStatus.NEEDS_ACCESS -> "Access needed"
    BurnStatus.ERROR -> "Sync failed"
    BurnStatus.UNAVAILABLE -> "Unavailable"
    else -> "No step records"
}

@Composable
private fun HealthMetric(label: String, value: String, status: String, modifier: Modifier) {
    Surface(modifier, shape = MaterialTheme.shapes.medium, color = MaterialTheme.colorScheme.surfaceVariant) {
        Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(label, style = MaterialTheme.typography.labelMedium)
            Text(value, style = MaterialTheme.typography.titleMedium)
            Text(status, style = MaterialTheme.typography.bodySmall)
        }
    }
}
