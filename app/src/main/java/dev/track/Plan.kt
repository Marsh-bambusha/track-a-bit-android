package dev.track

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import dev.track.domain.*
import dev.track.data.Profile
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import kotlin.math.*

@Composable fun Panel(content:@Composable ColumnScope.()->Unit) {
    Surface(Modifier.fillMaxWidth(),shape=RoundedCornerShape(22.dp),color=MaterialTheme.colorScheme.surface) {
        Column(Modifier.padding(16.dp),verticalArrangement=Arrangement.spacedBy(9.dp),content=content)
    }
}
@Composable fun ProfileForm(p:Profile?,save:(Profile)->Unit,initialTheme:ThemeMode) {
    val today=LocalDate.now()
    val now=today.toEpochDay()
    val context=LocalContext.current
    var imperial by rememberSaveable { mutableStateOf(p?.imperial?:false) }
    var theme by rememberSaveable(initialTheme) { mutableStateOf(initialTheme) }
    var sex by rememberSaveable { mutableIntStateOf(if(p?.male==true) 1 else 0) }
    val levels=listOf(1.2,1.375,1.55,1.725)
    var activity by rememberSaveable { mutableIntStateOf(levels.indexOf(p?.activity?:1.2)) }
    var goal by rememberSaveable { mutableIntStateOf(1+(p?.changeKg?.sign?.toInt()?:p?.adjustment?.sign?:0)) }
    var age by rememberSaveable { mutableStateOf(p?.age?.toString().orEmpty()) }
    var height by rememberSaveable { mutableStateOf(p?.let{(it.height/cm(1.0,imperial)).pretty()}.orEmpty()) }
    var weight by rememberSaveable { mutableStateOf(p?.let{(it.weight/kg(1.0,imperial)).pretty()}.orEmpty()) }
    var target by rememberSaveable { mutableStateOf(p?.changeKg?.let{((p.weight+it)/kg(1.0,imperial)).pretty()}.orEmpty()) }
    var end by rememberSaveable { mutableLongStateOf(p?.deadline?:0L) }
    var start by rememberSaveable { mutableLongStateOf(p?.startDay?:now) }
    var own by rememberSaveable { mutableStateOf(p?.customKcal!=null && (p.onlyDay==null || p.onlyDay==now)) }
    var once by rememberSaveable { mutableStateOf(p?.onlyDay==now) }
    var limit by rememberSaveable { mutableStateOf(p?.customKcal?.toString().orEmpty()) }
    var water by rememberSaveable { mutableStateOf((p?.water?:2000).toString()) }
    val unit=if(imperial)"lb" else "kg"
    val mass=kg(weight.toDoubleOrNull()?:0.0,imperial)
    val stature=cm(height.toDoubleOrNull()?:0.0,imperial)
    val years=age.toIntOrNull()?:0
    val desired=kg(target.toDoubleOrNull()?:0.0,imperial)
    val change=desired-mass
    val directionOk=if(goal==0) desired<mass else desired>mass
    val maintenance=runCatching { targets(bmr(mass,stature,years,sex==1),levels[activity],0).kcal.toInt() }.getOrNull()
    val days=end-start
    val validPlan=goal==1 || (end>now && days>0 && directionOk &&
        desired in 30.0..400.0 && (goal!=0 || desired*10000/(stature*stature)>=18.5))
    val delta=if(goal!=1 && validPlan) dailyChange(change,days) else 0
    val estimate=maintenance?.plus(delta)
    val manual=limit.toIntOrNull()
    val valid=validPlan && estimate!=null && estimate>=1200 && (!own || (manual?:0) in 1200..10000) &&
        (water.toIntOrNull()?:0) in 1..10000
    Title(if(p==null)"Make it yours" else "Your plan")
    val details:@Composable ()->Unit={
        Panel {
            Title("About you")
            Choices(listOf("Metric","Imperial"),if(imperial)1 else 0) {
                val next=it==1
                if(next!=imperial) {
                    fun convert(s:String)=s.toDoubleOrNull()?.let{(kg(it,imperial)/kg(1.0,next)).pretty()}.orEmpty()
                    weight=convert(weight)
                    target=convert(target)
                    height=height.toDoubleOrNull()?.let{(cm(it,imperial)/cm(1.0,next)).pretty()}.orEmpty()
                    imperial=next
                }
            }
            NumberBox("Age in years",age){age=it}
            NumberBox(if(imperial)"Height (in)" else "Height (cm)",height){height=it}
            NumberBox("Weight ($unit)",weight){weight=it;start=now}
            Text("Gender")
            Choices(listOf("Female","Male"),sex){sex=it}
            Text("Usual activity")
            Choices(listOf("Low","Light","Moderate","High"),activity){activity=it}
            if(maintenance==null) Text("Enter age 18–100, height 100–250 cm and weight 30–400 kg.")
        }
    }
    if(p==null) details()
    Panel {
        Title("Weight goal")
        Choices(listOf("Lose","Maintain","Gain"),goal){if(it!=goal)start=now;goal=it}
        if(goal!=1) {
            if(mass>0) Text("Current weight  ·  $weight $unit")
            NumberBox("Target weight ($unit)",target){target=it;start=now}
            if(target.isNotBlank() && mass>0) {
                when {
                    desired !in 30.0..400.0 -> Text("Enter a target between 30 and 400 kg.")
                    !directionOk -> Text(if(goal==0) "Choose a weight below your current weight." else "Choose a weight above your current weight.")
                    goal==0 && desired*10000/(stature*stature)<18.5 -> Text("This target is below the supported range for your height.")
                    else -> Text((if(goal==0)"Loss" else "Gain")+"  ·  ${(abs(change)/kg(1.0,imperial)).pretty()} $unit")
                }
            }
            Text("When do you want to get there?")
            val chosen=LocalDate.ofEpochDay(if(end>now)end else now+56)
            Choices(listOf("4 weeks","8 weeks","12 weeks"),listOf(28L,56L,84L).indexOf(end-now)){
                start=now;end=now+28L*(it+1)
            }
            OutlinedButton({
                android.app.DatePickerDialog(context,{_,y,m,d->
                    start=now;end=LocalDate.of(y,m+1,d).toEpochDay()
                },chosen.year,chosen.monthValue-1,chosen.dayOfMonth).apply {
                    datePicker.minDate=today.plusDays(1).atStartOfDay(java.time.ZoneId.systemDefault()).toInstant().toEpochMilli()
                }.show()
            },Modifier.fillMaxWidth()) {
                Text(if(end<=now)"Pick a target date" else chosen.format(DateTimeFormatter.ofPattern("dd MMM yyyy")))
            }
            if(validPlan && abs(change)*7700/days>500) Text("This pace exceeds the estimate range. The adjustment stops at 500 kcal/day. Consider a later date.")
        }
        if(maintenance!=null) Text("Maintenance  ·  $maintenance kcal/day")
        if(validPlan && estimate!=null) {
            if(estimate>=1200) {
                Title("$estimate kcal/day")
                Text("Estimated intake. Weight change varies.",style=MaterialTheme.typography.bodySmall)
            } else Text("Estimate below the supported range. Change the goal or date.")
        }
    }
    Panel {
        Title("Calorie limit")
        Choices(listOf("Use estimate","Set my own"),if(own)1 else 0){own=it==1}
        if(own) {
            NumberBox("My limit (kcal)",limit){limit=it}
            Choices(listOf("Every day","Today only"),if(once)1 else 0){once=it==1}
            if((manual?:0) !in 1200..10000) Text("Supported range is 1,200–10,000 kcal.")
            if(once) Text("Tomorrow returns to the estimate.")
        }
        if(valid) Text("Today's target  ·  ${if(own)manual else estimate} kcal",color=MaterialTheme.colorScheme.primary)
    }
    if(p!=null) details()
    Panel {
        Title("Preferences")
        NumberBox("Daily water (ml)",water){water=it}
        Choices(listOf("Light theme","Dark theme","System default"),theme.ordinal){theme=ThemeMode.entries[it]}
    }
    Button({
        save(Profile(years,stature,mass,sex==1,levels[activity],delta,water.toInt(),imperial,theme==ThemeMode.DARK,
            followSystem=theme==ThemeMode.SYSTEM,
            changeKg=change.takeIf{goal!=1},startDay=start.takeIf{goal!=1},deadline=end.takeIf{goal!=1},
            customKcal=manual.takeIf{own},onlyDay=now.takeIf{own && once},weeklySummary=p?.weeklySummary))
    },modifier=Modifier.fillMaxWidth().height(52.dp),enabled=valid) { Text("Save profile") }
}

@Composable fun NumberBox(label:String,value:String,maxLength:Int=10,update:(String)->Unit) {
    OutlinedTextField(value,{update(it.take(maxLength))},label={Text(label)},modifier=Modifier.fillMaxWidth(),
        shape=RoundedCornerShape(14.dp),singleLine=true,keyboardOptions=androidx.compose.foundation.text.KeyboardOptions(
            keyboardType=androidx.compose.ui.text.input.KeyboardType.Decimal))
}
