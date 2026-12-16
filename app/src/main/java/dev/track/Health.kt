package dev.track

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext
import androidx.health.connect.client.HealthConnectClient
import androidx.health.connect.client.PermissionController
import androidx.health.connect.client.permission.HealthPermission
import androidx.health.connect.client.records.*
import androidx.health.connect.client.records.metadata.Metadata
import androidx.health.connect.client.request.ReadRecordsRequest
import androidx.health.connect.client.time.TimeRangeFilter
import androidx.health.connect.client.units.Mass
import dev.track.data.Entry
import java.time.*
import kotlinx.coroutines.*

private const val notice="Track a Bit reads steps, workouts and weight for the selected day. The Day screen can request read-only access to active calories and steps separately. These totals stay in memory. Only entries you choose on Move are copied to Health Connect. Other authorized apps may read them. Removing a diary row does not remove a Health Connect copy. Manage access and copies in Health Connect settings."
class PrivacyActivity:ComponentActivity() {
    override fun onCreate(savedInstanceState:Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { MaterialTheme { Surface { Text(notice) } } }
    }
}
private val permissions=setOf(StepsRecord::class,WeightRecord::class,ExerciseSessionRecord::class)
    .flatMap { listOf(HealthPermission.getReadPermission(it),HealthPermission.getWritePermission(it)) }.toSet()

fun toHealth(row:Entry,end:ZonedDateTime):androidx.health.connect.client.records.Record {
    val metadata=Metadata.manualEntry(clientRecordId="diary-${row.day}-${row.kind}-${row.id}")
    val time=end.toInstant()
    return when(row.kind) {
        "Weight" -> WeightRecord(time,end.offset,Mass.kilograms(row.amount),metadata)
        "Steps" -> {
            val start=end.toLocalDate().atStartOfDay(end.zone)
            require(start<end)
            StepsRecord(start.toInstant(),start.offset,time,end.offset,row.amount.toLong(),metadata)
        }
        "Workout" -> {
            val start=end.minusMinutes(row.amount.toLong())
            ExerciseSessionRecord(startTime=start.toInstant(),startZoneOffset=start.offset,endTime=time,
                endZoneOffset=end.offset,exerciseType=ExerciseSessionRecord.EXERCISE_TYPE_OTHER_WORKOUT,
                title=row.name,metadata=metadata)
        }
        else -> error("Unsupported entry")
    }
}
suspend fun healthReport(client:HealthConnectClient,date:LocalDate):String {
    val range=TimeRangeFilter.between(date.atStartOfDay(),date.plusDays(1).atStartOfDay())
    val steps=client.aggregate(androidx.health.connect.client.request.AggregateRequest(
        metrics=setOf(StepsRecord.COUNT_TOTAL),timeRangeFilter=range))[StepsRecord.COUNT_TOTAL]?:0L
    val weights=client.readRecords(ReadRecordsRequest(WeightRecord::class,range)).records
    val sessions=client.readRecords(ReadRecordsRequest(ExerciseSessionRecord::class,range)).records
    return buildString {
        append("Steps · $steps")
        weights.forEach { append("\nWeight · ${it.weight.inKilograms.pretty()} kg") }
        sessions.forEach { append("\n${it.title?:"Workout"} · ${Duration.between(it.startTime,it.endTime).toMinutes()} min") }
    }
}
@Composable fun HealthPanel(day:Day,model:DiaryModel) {
    Title("Health Connect")
    val count by field("Step count")
    OutlinedButton({model.add(Entry(day.date.toString(),"Steps","Steps",count.toDouble()))},
        enabled=(count.toIntOrNull()?:0) in 1..1000000) { Text("Log steps locally") }
    val context=LocalContext.current
    if(HealthConnectClient.getSdkStatus(context)!=HealthConnectClient.SDK_AVAILABLE) {
        Text("Health Connect is unavailable on this device.")
        return
    }
    val client=remember { HealthConnectClient.getOrCreate(context) }
    var allowed by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf("") }
    val scope=rememberCoroutineScope()
    fun runAction(block:suspend ()->String) {
        scope.launch {
            message=try { block() }
            catch(e:CancellationException) { throw e }
            catch(e:SecurityException) { allowed=false; "Check permissions in Health Connect." }
            catch(e:Exception) { "Could not sync. Check the date, time and access." }
        }
    }
    val request=rememberLauncherForActivityResult(PermissionController.createRequestPermissionResultContract()) {
        allowed=it.containsAll(permissions)
        if(!allowed) message="Allow all six permissions for two-way access."
    }
    Text(notice)
    if(!allowed) OutlinedButton({request.launch(permissions)}) { Text("Connect health data") }
    else {
        Button({runAction { healthReport(client,day.date) }}) { Text("Read selected day") }
        Text("Set the weigh-in or workout end time. Steps cover midnight to this time. Send one daily step total to avoid overlap.")
        val end by field("Local time (HH:mm)",LocalTime.now().withSecond(0).withNano(0).toString())
        day.rows.filter { it.kind in setOf("Weight","Workout","Steps") }.forEach { row ->
            OutlinedButton({
                runAction {
                    val time=day.date.atTime(LocalTime.parse(end)).atZone(ZoneId.systemDefault())
                    require(!time.toInstant().isAfter(Instant.now()))
                    client.insertRecords(listOf(toHealth(row,time)))
                    "Submitted to Health Connect"
                }
            }) { Text("Send ${row.name} · ${row.amount.pretty()} "+when(row.kind){"Weight"->"kg";"Workout"->"min";else->"steps"}) }
        }
    }
    if(message.isNotEmpty()) Text(message)
}
