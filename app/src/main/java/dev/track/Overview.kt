package dev.track

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.*
import dev.track.data.Profile
import kotlin.math.roundToInt

private val lime=Color(0xffc1f480)
private val ink=Color(0xff102c25)
@Composable fun Brand() {
    val color=MaterialTheme.colorScheme.primary
    Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(9.dp)) {
        Canvas(Modifier.size(24.dp)) {
            drawArc(color,135f,270f,false,style=Stroke(3.dp.toPx(),cap=StrokeCap.Round))
            drawCircle(color,3.dp.toPx())
        }
        Text("TRACK A BIT",fontWeight=FontWeight.Black,letterSpacing=2.sp,fontSize=13.sp,color=color)
    }
}
@Composable fun NavGlyph(index:Int) {
    val c=LocalContentColor.current
    Canvas(Modifier.size(23.dp)) {
        val u=size.width/24
        fun line(x:Int,y:Int,a:Int,b:Int)=drawLine(c,Offset(x*u,y*u),Offset(a*u,b*u),2*u,StrokeCap.Round)
        fun circle(x:Int,y:Int,r:Int)=drawCircle(c,r*u,Offset(x*u,y*u),style=Stroke(2*u))
        when(index) {
            0 -> { circle(12,12,9);line(12,6,12,12);line(12,12,16,14) }
            1 -> { line(6,3,6,21);line(3,3,3,10);line(9,3,9,10);line(3,10,9,10);line(18,3,18,21);line(18,3,14,13);line(14,13,18,13) }
            2 -> { line(2,13,7,13);line(7,13,10,5);line(10,5,14,19);line(14,19,17,11);line(17,11,22,11) }
            3 -> { drawRoundRect(c,Offset(3*u,3*u),Size(18*u,18*u),CornerRadius(4*u),style=Stroke(2*u));line(12,12,16,7);line(8,13,16,13) }
            4 -> { circle(12,7,4);drawArc(c,180f,180f,false,Offset(4*u,14*u),Size(16*u,13*u),style=Stroke(2*u)) }
        }
    }
}
@Composable fun EnergyOverview(day:Day,p:Profile,edit:()->Unit) {
    val goal=p.goal(day.date)
    val used=(day.eaten.kcal/goal.kcal).toFloat()
    val left=day.remaining.roundToInt()
    val label=when { p.customKcal!=null && (p.onlyDay==null || p.onlyDay==day.date.toEpochDay())->"Custom limit"
        p.deadline!=null && day.date.toEpochDay()>p.deadline -> "Maintain"
        p.adjustment<0 -> "Lose weight";p.adjustment>0 -> "Gain weight";else -> "Maintain" }
    MealWeek(day)
    Column(Modifier.fillMaxWidth().background(Brush.linearGradient(listOf(ink,Color(0xff1b5142))),RoundedCornerShape(26.dp)).padding(17.dp),
        verticalArrangement=Arrangement.spacedBy(12.dp)) {
        Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.SpaceBetween) {
            Text(label,color=Color.White,fontWeight=FontWeight.SemiBold)
            Surface(onClick=edit,color=lime,shape=CircleShape) {
                Text("Edit goal",Modifier.padding(horizontal=14.dp,vertical=8.dp),color=ink,fontSize=13.sp,fontWeight=FontWeight.Bold)
            }
        }
        Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(8.dp)) {
            Column(Modifier.weight(1f)) {
                Text(if(left>=0)"$left kcal left" else "${-left} kcal over",fontSize=23.sp,fontWeight=FontWeight.Bold,color=Color.White)
                Text("${day.eaten.kcal.roundToInt()} of ${goal.kcal.toInt()} kcal",fontSize=13.sp,color=Color(0xffd4e6df))
            }
            Box(Modifier.size(70.dp),contentAlignment=Alignment.Center) {
                Canvas(Modifier.fillMaxSize().padding(5.dp)) {
                    val stroke=Stroke(7.dp.toPx(),cap=StrokeCap.Round)
                    drawCircle(Color.White.copy(alpha=.16f),style=stroke)
                    drawArc(if(used>1)Color(0xffffb78a) else lime,-90f,360f*used.coerceIn(0f,1f),false,style=stroke)
                }
                Text("${(used*100).roundToInt()}%",color=lime,fontWeight=FontWeight.Bold,fontSize=14.sp)
            }
        }
        BurnTracker(day)
    }
    DaySteps(day)
    var selectedMacro by remember { mutableStateOf<MacroKind?>(null) }
    Panel {
        Text("Macros",fontWeight=FontWeight.Bold,fontSize=17.sp)
        Macro(MacroKind.PROTEIN,day.eaten.protein,goal.protein,Color(0xff32bd90)) { selectedMacro = MacroKind.PROTEIN }
        Macro(MacroKind.CARBS,day.eaten.carbs,goal.carbs,Color(0xffeea854)) { selectedMacro = MacroKind.CARBS }
        Macro(MacroKind.FAT,day.eaten.fat,goal.fat,Color(0xff9b8af2)) { selectedMacro = MacroKind.FAT }
    }
    selectedMacro?.let { MacroDetails(day, goal, it) { selectedMacro = null } }
}
@Composable private fun Macro(kind:MacroKind,value:Double,target:Double,color:Color,onClick:()->Unit) {
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp)).clickable(onClick = onClick)
        .padding(vertical = 6.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
        Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween) {
            Text(kind.label,fontSize=14.sp)
            Text("${value.pretty()} / ${target.pretty()} g  ›",fontSize=13.sp)
        }
        LinearProgressIndicator(progress={ (value/target).toFloat().coerceIn(0f,1f) },
            modifier=Modifier.fillMaxWidth().height(6.dp),color=color,trackColor=color.copy(alpha=.18f))
    }
}
