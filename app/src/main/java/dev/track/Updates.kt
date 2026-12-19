package dev.track

import android.Manifest
import android.app.*
import android.appwidget.*
import android.content.*
import android.content.pm.PackageManager
import android.os.Build
import android.widget.RemoteViews
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext
import androidx.work.*
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.components.SingletonComponent
import dev.track.data.*
import java.time.LocalDate
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.first
import kotlin.math.roundToInt

@EntryPoint @InstallIn(SingletonComponent::class)
interface Services { fun diary():DiaryDao }
private fun Context.dao()=EntryPointAccessors.fromApplication(applicationContext,Services::class.java).diary()
private fun Context.openDiary()=PendingIntent.getActivity(this,0,Intent(this,MainActivity::class.java),PendingIntent.FLAG_IMMUTABLE)
fun todayText(day:Day)=if(day.profile==null) "Set up Track a Bit"
    else "${day.eaten.kcal.roundToInt()} kcal today · ${day.remaining.roundToInt()} left"

class TodayWidget:AppWidgetProvider() {
    override fun onUpdate(context:Context,manager:AppWidgetManager,ids:IntArray) {
        val token=goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val dao=context.dao()
                render(context,Day(dao.profile().first(),dao.history().first(),LocalDate.now()))
            } finally { token.finish() }
        }
    }
    companion object {
        fun render(context:Context,day:Day) {
            val manager=AppWidgetManager.getInstance(context)
            val component=ComponentName(context,TodayWidget::class.java)
            if(manager.getAppWidgetIds(component).isEmpty()) return
            val view=RemoteViews(context.packageName,R.layout.today)
            view.setTextViewText(R.id.total,todayText(day))
            view.setOnClickPendingIntent(R.id.total,context.openDiary())
            manager.updateAppWidget(component,view)
        }
    }
}
fun weekly(rows:List<Entry>,today:LocalDate):String {
    val dates=(1L..7L).map { today.minusDays(it).toString() }
    val food=rows.filter { it.kind=="Food" && it.day in dates }
    return "Days logged · ${food.map { it.day }.distinct().size}/7 · ${food.sumOf { it.nutrients.kcal }.roundToInt()} kcal total"
}
class SummaryWorker(context:Context,params:WorkerParameters):CoroutineWorker(context,params) {
    override suspend fun doWork():Result {
        val c=applicationContext
        val manager=c.getSystemService(NotificationManager::class.java)
        if(Build.VERSION.SDK_INT>=33 && c.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)!=PackageManager.PERMISSION_GRANTED)
            return Result.success()
        manager.createNotificationChannel(NotificationChannel("weeks","Weekly summaries",NotificationManager.IMPORTANCE_DEFAULT))
        val summary=weekly(c.dao().history().first(),LocalDate.now())
        val note=Notification.Builder(c,"weeks").setContentTitle("Last seven complete days")
            .setContentText(summary).setSmallIcon(R.drawable.diary).setContentIntent(c.openDiary())
            .setVisibility(Notification.VISIBILITY_SECRET).setAutoCancel(true).build()
        manager.notify(42,note)
        return Result.success()
    }
}
internal const val WEEKLY_KEY = "weekly-diary"

internal fun scheduleWeekly(work: WorkManager, enabled: Boolean): Operation {
    if (!enabled) return work.cancelUniqueWork(WEEKLY_KEY)
    val task = PeriodicWorkRequestBuilder<SummaryWorker>(7, TimeUnit.DAYS).setInitialDelay(7, TimeUnit.DAYS).build()
    return work.enqueueUniquePeriodicWork(WEEKLY_KEY, ExistingPeriodicWorkPolicy.KEEP, task)
}

@Composable fun WeeklyOptions(profile: Profile, save: (Profile) -> Unit) {
    val context=LocalContext.current
    val work=remember { WorkManager.getInstance(context) }
    val jobs by work.getWorkInfosForUniqueWorkFlow(WEEKLY_KEY).collectAsState(initial=emptyList())
    val active=profile.weeklySummary ?: jobs.any { !it.state.isFinished }
    fun enable() {
        save(profile.copy(weeklySummary = true))
    }
    val request=rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { if(it) enable() }
    OutlinedButton({
        if(active) save(profile.copy(weeklySummary = false))
        else if(Build.VERSION.SDK_INT>=33) request.launch(Manifest.permission.POST_NOTIFICATIONS)
        else enable()
    }) { Text(if(active)"Stop weekly summary" else "Enable weekly summary") }
}
