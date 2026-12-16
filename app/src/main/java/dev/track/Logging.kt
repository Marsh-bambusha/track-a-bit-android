package dev.track

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.Alignment
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.sp
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.patrykandpatrick.vico.compose.chart.Chart
import com.patrykandpatrick.vico.compose.chart.line.lineChart
import com.patrykandpatrick.vico.compose.axis.horizontal.rememberBottomAxis
import com.patrykandpatrick.vico.compose.axis.vertical.rememberStartAxis
import com.patrykandpatrick.vico.core.entry.entryModelOf
import dev.track.data.*
import dev.track.domain.*

@Composable fun Food(day:Day,model:DiaryModel) {
    Title("Log food")
    val meals=listOf("Breakfast","Lunch","Dinner","Snacks")
    var meal by rememberSaveable { mutableIntStateOf(0) }
    var mode by rememberSaveable { mutableIntStateOf(0) }
    var searchOpen by rememberSaveable { mutableStateOf(false) }
    var photo by remember { mutableStateOf<android.graphics.Bitmap?>(null) }
    var digits by rememberSaveable { mutableStateOf("") }
    var message by remember { mutableStateOf("") }
    val camera=rememberLauncherForActivityResult(ActivityResultContracts.TakePicturePreview()) { picture ->
        if(picture!=null) { photo=picture;mode=0 }
    }
    val context=androidx.compose.ui.platform.LocalContext.current
    FoodActions(mode,photo!=null) { action ->
        message=""
        when(action) {
            0 -> { model.clearResults(); searchOpen = true }
            1 -> try { camera.launch(null) }
                catch(e:android.content.ActivityNotFoundException){message="No camera app available. Enter the food manually."}
                catch(e:SecurityException){message="Camera unavailable. Enter the food manually."}
            2 -> {
                mode=3
                model.clearResults()
                com.google.mlkit.vision.codescanner.GmsBarcodeScanning.getClient(context).startScan()
                    .addOnSuccessListener { code ->
                        if(mode==3) {
                            val value=code.rawValue.orEmpty()
                            if(value.matches(Regex("[0-9]{8,14}"))) {digits=value;model.search(value)}
                            else message="Use a numeric product barcode."
                        }
                    }.addOnFailureListener {
                        if(mode==3) message="Scanner unavailable. Type the barcode below."
                    }
            }
        }
    }
    if(message.isNotBlank()) Text(message)
    Row(horizontalArrangement=Arrangement.spacedBy(8.dp)) {
        FilterChip(mode==0,{mode=0},{Text("Custom food")})
        FilterChip(mode==2,{mode=2},{Text("Saved")})
        FilterChip(mode==4,{model.clearResults();mode=4},{Text("Recipes")})
    }
    if (mode == 4) {
        RecipeScreen(day, model, meals, meal)
        return
    }
    if(mode==0 && photo!=null) {
        Image(photo!!.asImageBitmap(),"Meal preview",Modifier.fillMaxWidth().height(130.dp))
        Text("Photo reference only. Enter nutrition below. The app discards the preview when you leave Food.")
        TextButton({photo=null}){Text("Remove photo")}
    }
    Choices(meals,meal){meal=it}
    val grams by field("Serving (g)","100")
    val amount=grams.toDoubleOrNull()?:0.0
    val valid=amount in 0.1..5000.0
    if(!valid) Text("Enter 0.1 to 5000 g.")
    fun log(item:Entry,custom:Boolean=false) {
        model.add(item.copy(id=0,day=day.date.toString(),kind="Food",meal=meals[meal],amount=amount),custom)
    }
    if (searchOpen) {
        FoodSearchWindow(model, meals, meal, grams, onClose = {
            model.clearResults()
            searchOpen = false
        }, onCreateCustom = {
            model.clearResults()
            mode = 0
            searchOpen = false
        }) { food, serving, mealIndex ->
            model.add(food.copy(id=0, day=day.date.toString(), kind="Food", meal=meals[mealIndex], amount=serving))
            model.clearResults()
            searchOpen = false
        }
    }
    if(mode==0) {
        val name by field("Food name")
        Text("Nutrition per 100 g")
        val calories by field("Calories (kcal)")
        val protein by field("Protein (g)")
        val carbs by field("Carbs (g)")
        val fat by field("Fat (g)")
        val n=Nutrition(calories.toDoubleOrNull()?:-1.0,protein.toDoubleOrNull()?:-1.0,
            carbs.toDoubleOrNull()?:-1.0,fat.toDoubleOrNull()?:-1.0)
        if (valid && n.valid()) NutritionDetails("Selected portion", n * (amount / 100.0))
        OutlinedButton({
            model.saveCustomFood(name, n)
            mode = 2
        }, enabled = name.isNotBlank() && n.valid()) { Text("Save custom food") }
        Button({log(Entry("","Food",name.trim(),100.0,n),true)},enabled=valid && name.isNotBlank() && n.valid()) {
            Text("Log and save food")
        }
    } else {
        val state by model.searchState.collectAsStateWithLifecycle()

        if(mode==3) {
                Text("Open Food Facts · ODbL")
                NumberBox("Barcode number",digits,14){ digits=it }
                Button({model.search(digits)},enabled=digits.matches(Regex("[0-9]{8,14}")) && state.message!="Searching…"){Text("Look up barcode")}
            if(state.message.isNotBlank()) Text(state.message)
        }
        val items=if(mode!=2) state.foods else day.history.filter { it.kind=="Recipe" }
            .sortedByDescending { it.id }.distinctBy { it.name.lowercase(java.util.Locale.ROOT) }
        if(mode==2 && items.isEmpty()) Text("Custom foods appear here for reuse.")
        @Composable fun FoodMatch(item: Entry) {
            Text(item.name)
            with(item.nutrients) { Text("${kcal.pretty()} kcal · P ${protein.pretty()} · C ${carbs.pretty()} · F ${fat.pretty()} g per 100 g") }
            if (valid) NutritionDetails("Selected portion", item.nutrients * (amount / 100.0))
            OutlinedButton({log(item)},enabled=valid){Text("Log serving")}
        }
        items.forEach { FoodMatch(it) }
    }
}

@Composable internal fun FoodSearchSources() {
    val links = androidx.compose.ui.platform.LocalUriHandler.current
    Text("After you pause typing, search text can be sent to Open Food Facts.")
    TextButton({ links.openUri("https://world.openfoodfacts.org/") }) { Text("Open Food Facts (ODbL)") }
    TextButton({ links.openUri("https://getkatori.com/data") }) { Text("Katori recipe data (CC BY 4.0)") }
    TextButton({ links.openUri("https://data.mendeley.com/datasets/rhswn9z9xr/1") }) {
        Text("Indian Packaged Foods dataset (CC BY 4.0)")
    }
    TextButton({ links.openUri("https://huggingface.co/datasets/PackSense/packsense-india") }) {
        Text("PackSense / Open Food Facts data (ODbL)")
    }
}
@Composable fun Exercise(day:Day,p:Profile,model:DiaryModel) {
    Title("Workout")
    val name by field("Exercise")
    val duration by field("Minutes")
    val minutes=duration.toIntOrNull()?:0
    val levels=listOf(3.0,5.0,8.0)
    var intensity by rememberSaveable { mutableIntStateOf(0) }
    Choices(listOf("Easy · 3 MET","Steady · 5 MET","Hard · 8 MET"),intensity){intensity=it}
    val energy=burned(levels[intensity],p.weight,minutes)
    Button({model.add(Entry(day.date.toString(),"Workout",name.trim(),minutes.toDouble(),energy=energy))},
        enabled=name.isNotBlank() && minutes in 1..1440){Text("Log workout")}
    Title("Workout history")
    day.history.filter{it.kind=="Workout"}.forEach {
        Text("${it.day} · ${it.name}\n${it.amount.toInt()} min · ~${it.energy.pretty()} kcal")
    }
}
fun weightLabel(value:Double,p:Profile)= (value/kg(1.0,p.imperial)).pretty()+if(p.imperial)" lb" else " kg"
@Composable fun Weights(day:Day,p:Profile,model:DiaryModel) {
    Title("Weigh in")
    val input by field(if(p.imperial)"Weight (lb)" else "Weight (kg)")
    val value=kg(input.toDoubleOrNull()?:0.0,p.imperial)
    Button({model.add(Entry(day.date.toString(),"Weight","Weight",value))},enabled=value in 30.0..400.0){Text("Log weight")}
    val rows=day.history.filter { it.kind=="Weight" }
    Title("Weight history")
    if(rows.size>=2) {
        Text("By entry · oldest first · "+if(p.imperial)"lb" else "kg")
        val points=rows.reversed().map { (it.amount/kg(1.0,p.imperial)).toFloat() }
        Chart(chart=lineChart(),model=entryModelOf(*points.toTypedArray()),startAxis=rememberStartAxis(),
            bottomAxis=rememberBottomAxis(),modifier=Modifier.fillMaxWidth().height(200.dp))
    } else Text("Add two entries to see your trend.")
    rows.forEach { Text("${it.day} · ${weightLabel(it.amount,p)}") }
}

@Composable private fun FoodActions(mode:Int,hasPhoto:Boolean,choose:(Int)->Unit) {
    Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(7.dp)) {
        listOf("Search","Camera","Barcode").forEachIndexed { i,label ->
            val selected=when(i){0->mode==1;1->hasPhoto && mode==0;else->mode==3}
            val palette=MaterialTheme.colorScheme
            Surface(onClick={choose(i)},modifier=Modifier.weight(1f),shape=RoundedCornerShape(18.dp),
                color=if(selected)palette.primary else palette.secondaryContainer,
                contentColor=if(selected)palette.onPrimary else palette.onSecondaryContainer) {
                Column(Modifier.padding(vertical=13.dp),horizontalAlignment=Alignment.CenterHorizontally,
                    verticalArrangement=Arrangement.spacedBy(6.dp)) {
                    val c=LocalContentColor.current
                    Canvas(Modifier.size(26.dp)) {
                        val u=size.width/24
                        val outline=Stroke(1.8f*u)
                        when(i) {
                            0 -> {drawCircle(c,7*u,Offset(10*u,10*u),style=outline)
                                drawLine(c,Offset(15*u,15*u),Offset(21*u,21*u),2*u)}
                            1 -> {drawRoundRect(c,Offset(2*u,6*u),androidx.compose.ui.geometry.Size(20*u,15*u),
                                androidx.compose.ui.geometry.CornerRadius(3*u),style=outline)
                                drawCircle(c,4*u,Offset(12*u,13*u),style=outline)
                                drawLine(c,Offset(8*u,3*u),Offset(16*u,3*u),2*u)}
                            else -> listOf(2,5,8,10,14,17,21).forEach { x ->
                                drawLine(c,Offset(x*u,4*u),Offset(x*u,20*u),if(x%2==0)2*u else u)
                            }
                        }
                    }
                    Text(label,fontSize=13.sp)
                }
            }
        }
    }
    Text("Search by food name. Camera gives a reference photo.",style=MaterialTheme.typography.bodySmall)
}
