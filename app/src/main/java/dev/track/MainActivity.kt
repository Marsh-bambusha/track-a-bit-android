package dev.track

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.viewModels
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.*
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dagger.hilt.android.AndroidEntryPoint
import dev.track.data.*
import dev.track.domain.*
import java.time.LocalDate
import java.util.Locale
import kotlin.math.roundToInt

@AndroidEntryPoint
class MainActivity:ComponentActivity() {
    private val model by viewModels<DiaryModel>()
    private val backup by viewModels<BackupModel>()
    override fun onCreate(savedInstanceState:Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            val day by model.day.collectAsStateWithLifecycle()
            day?.let { current ->
                LaunchedEffect(current.profile?.weeklySummary) {
                    current.profile?.weeklySummary?.let { enabled ->
                        scheduleWeekly(androidx.work.WorkManager.getInstance(applicationContext), enabled)
                    }
                }
                LaunchedEffect(current) {
                    TodayWidget.render(this@MainActivity,current.copy(date=LocalDate.now()))
                }
                Diary(current,model,backup)
            }
        }
    }
}

@Composable fun field(label:String, initial:String=""):MutableState<String> {
    val state=rememberSaveable { mutableStateOf(initial) }
    OutlinedTextField(state.value,{state.value=it.take(100)},label={Text(label)},singleLine=true,shape=androidx.compose.foundation.shape.RoundedCornerShape(14.dp),modifier=Modifier.fillMaxWidth())
    return state
}
@Composable fun Choices(options:List<String>, selected:Int, choose:(Int)->Unit) {
    FlowRow(horizontalArrangement=Arrangement.spacedBy(6.dp)) {
        options.forEachIndexed { i,label -> FilterChip(selected==i,{choose(i)},{Text(label)},shape=androidx.compose.foundation.shape.CircleShape) }
    }
}
fun Double.pretty()=String.format(Locale.US,"%.1f",this).removeSuffix(".0")
@Composable fun Title(text:String)=Text(text,style=MaterialTheme.typography.titleLarge,fontWeight=androidx.compose.ui.text.font.FontWeight.Bold)
enum class ThemeMode { LIGHT, DARK, SYSTEM }

@Composable fun Diary(day:Day,model:DiaryModel,backup:BackupModel?=null) {
    val p=day.profile
    val context=androidx.compose.ui.platform.LocalContext.current
    val prefs=remember { context.getSharedPreferences("appearance", 0) }
    var welcomeTheme by rememberSaveable {
        mutableStateOf(ThemeMode.entries.find { it.name == prefs.getString("theme", null) } ?: ThemeMode.SYSTEM)
    }
    val theme = when {
        p == null -> welcomeTheme
        p.followSystem -> ThemeMode.SYSTEM
        p.dark -> ThemeMode.DARK
        else -> ThemeMode.LIGHT
    }
    val dark = if (theme == ThemeMode.SYSTEM) isSystemInDarkTheme() else theme == ThemeMode.DARK
    val palette=if(dark) darkColorScheme(primary=Color(0xffb6ed73),background=Color(0xff101715),surface=Color(0xff1b2622),
            onPrimary=Color(0xff13270c),secondaryContainer=Color(0xff344b36),onSecondaryContainer=Color(0xffddf6ca))
        else lightColorScheme(primary=Color(0xff156045),background=Color(0xfff0f4ef),surface=Color.White,
            secondaryContainer=Color(0xffd9f2cd),onSecondaryContainer=Color(0xff183723))
    var page by rememberSaveable { mutableIntStateOf(0) }
    var skipped by rememberSaveable { mutableStateOf(false) }
    androidx.activity.compose.BackHandler(enabled = skipped && p == null) { skipped = false }
    var seenRevision by rememberSaveable { mutableIntStateOf(0) }
    LaunchedEffect(backup?.revision) {
        if (backup != null && backup.revision > seenRevision) {
            seenRevision = backup.revision
            android.widget.Toast.makeText(context, "Diary restored.", android.widget.Toast.LENGTH_SHORT).show()
            page = 0
            model.select(LocalDate.now())
            model.clearResults()
        }
    }
    LaunchedEffect(model) { model.messages.collect { android.widget.Toast.makeText(context,it,android.widget.Toast.LENGTH_SHORT).show() } }
    MaterialTheme(colorScheme=palette) {
        Scaffold(bottomBar={
            if(p!=null) NavigationBar(containerColor=palette.surface) {
                listOf("Day","Food","Move","Weight","Profile").forEachIndexed { i,label ->
                    NavigationBarItem(page==i,{page=i},enabled=backup?.busy!=true,icon={NavGlyph(i)},label={Text(label)})
                }
            }
        }) { padding ->
            key(page,p==null,day.date,backup?.revision,skipped) {
                Column(Modifier.padding(padding).fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal=16.dp,vertical=12.dp),
                    verticalArrangement=Arrangement.spacedBy(12.dp)) {
                    Brand()
                    if(p==null && backup!=null && !backup.signedIn && !skipped) {
                        BackupScreen(backup, welcome = true, onSkip = { skipped = true }) {
                            Text("Theme", style = MaterialTheme.typography.labelLarge)
                            Choices(listOf("Light", "Dark", "System default"), theme.ordinal) {
                                welcomeTheme = ThemeMode.entries[it]
                                prefs.edit().putString("theme", welcomeTheme.name).apply()
                            }
                        }
                    } else if(p==null || page==4) {
                        if(backup!=null && p==null && backup.signedIn) BackupScreen(backup, welcome = false, onboarding = true)
                        ProfileForm(p,model::save,theme)
                        if(backup!=null && p!=null) BackupScreen(backup, welcome = false)
                        if(p!=null) { ExportButton(day.history); WeeklyOptions(p,model::save) }
                    }
                    else {
                        Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween,verticalAlignment=Alignment.CenterVertically) {
                            TextButton({model.select(day.date.minusDays(1))}) { Text("Previous") }
                            TextButton({model.select(LocalDate.now())}) { Text(if(day.date==LocalDate.now()) "Today" else day.date.format(java.time.format.DateTimeFormatter.ofPattern("d MMM yy"))) }
                            TextButton({model.select(day.date.plusDays(1))},enabled=day.date<LocalDate.now()) { Text("Next") }
                        }
                        when(page) {
                            0 -> Dashboard(day,p,model){page=4}
                            1 -> Food(day,model)
                            2 -> { Exercise(day,p,model); HealthPanel(day,model) }
                            3 -> Weights(day,p,model)
                        }
                    }
                    Spacer(Modifier.height(32.dp))
                }
            }
        }
    }
}

@Composable fun Dashboard(day:Day,p:Profile,model:DiaryModel,edit:()->Unit) {

    EnergyOverview(day,p,edit)
    Panel {
        Text("Water · ${day.water.toInt()} / ${p.water} ml",style=MaterialTheme.typography.titleMedium)
        LinearProgressIndicator(progress={ (day.water/p.water).toFloat().coerceIn(0f,1f) },modifier=Modifier.fillMaxWidth().height(7.dp),color=Color(0xff46b2ed))
        Row(horizontalArrangement=Arrangement.spacedBy(8.dp)) { listOf(250,500).forEach { amount ->
            FilledTonalButton({model.add(Entry(day.date.toString(),"Water","Water",amount.toDouble()))},Modifier.weight(1f)){Text("+ $amount ml")}
        } }
    }
    Title("Diary")
    if(day.rows.isEmpty()) Text("Add a meal, workout or weight to start this day.")
    day.rows.forEach { row ->
        Row(verticalAlignment=Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(listOf(row.meal,row.name).joinToString(" ").trim())
                Text(when(row.kind) {
                    "Food" -> "${row.amount.pretty()} g · ${row.nutrients.kcal.pretty()} kcal"
                    "Steps" -> "${row.amount.toInt()} steps"
                    "Water" -> "${row.amount.pretty()} ml"
                    "Workout" -> "${row.amount.pretty()} min · ${row.energy.pretty()} kcal burned"
                    else -> weightLabel(row.amount,p)
                },style=MaterialTheme.typography.bodySmall)
            }
            TextButton({model.remove(row)}) { Text("Remove") }
        }
    }
}
