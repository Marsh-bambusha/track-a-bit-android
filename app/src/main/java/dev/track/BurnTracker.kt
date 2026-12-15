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

@Composable fun BurnTracker(day:Day) {
    val context=LocalContext.current
    val lifecycle=LocalLifecycleOwner.current.lifecycle
    var refresh by remember { mutableIntStateOf(0) }
    var reading by remember(day.date) { mutableStateOf(BurnReading(BurnStatus.CHECKING)) }
    val request=rememberLauncherForActivityResult(PermissionController.createRequestPermissionResultContract()) {
        refresh++
    }
    LaunchedEffect(day.date,refresh,lifecycle) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            do {
                reading=try {
                    if(HealthConnectClient.getSdkStatus(context)==HealthConnectClient.SDK_AVAILABLE)
                        readBurned(HealthConnectClient.getOrCreate(context),day.date)
                    else BurnReading(BurnStatus.UNAVAILABLE)
                } catch(e:CancellationException) {throw e}
                  catch(e:Exception) {BurnReading(BurnStatus.ERROR)}
                delay(60000)
            } while(day.date==LocalDate.now())
        }
    }
    val status=reading.status
    val source=when(status) {
        BurnStatus.SYNCED -> "Health Connect · active energy"
        BurnStatus.EMPTY -> "Workout estimate · no synced data"
        BurnStatus.ERROR -> "Workout estimate · sync failed"
        BurnStatus.UNAVAILABLE -> "Workout estimate · Health Connect unavailable"
        else -> "Workout estimate"
    }
    HorizontalDivider(color=Color.White.copy(alpha=.16f))
    Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text("${reading.displayed(day)} kcal burned",fontSize=17.sp,color=Color.White,fontWeight=FontWeight.Bold)
            Text(source,fontSize=12.sp,lineHeight=16.sp,color=Color(0xffd4e6df))
        }
        if(status!=BurnStatus.UNAVAILABLE && status!=BurnStatus.CHECKING) {
            TextButton({
                if(status==BurnStatus.NEEDS_ACCESS) {
                    try { request.launch(setOf(readBurn)) }
                    catch(e:android.content.ActivityNotFoundException){reading=BurnReading(BurnStatus.UNAVAILABLE)}
                } else refresh++
            }) { Text(if(status==BurnStatus.NEEDS_ACCESS)"Connect" else "Sync",color=Color(0xffc1f480)) }
        }
    }
}
