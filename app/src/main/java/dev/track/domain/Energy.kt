package dev.track.domain

import kotlin.math.roundToInt

data class Nutrition(
    val kcal: Double=0.0, val protein: Double=0.0, val carbs: Double=0.0, val fat: Double=0.0,
    val saturatedFat: Double?=null, val cholesterolMg: Double?=null, val sodiumMg: Double?=null,
    val fiber: Double?=null, val sugars: Double?=null,
) {
    operator fun times(scale: Double) = Nutrition(kcal*scale, protein*scale, carbs*scale, fat*scale,
        saturatedFat?.times(scale), cholesterolMg?.times(scale), sodiumMg?.times(scale),
        fiber?.times(scale), sugars?.times(scale))
    operator fun plus(other: Nutrition) = Nutrition(kcal+other.kcal,protein+other.protein,carbs+other.carbs,fat+other.fat,
        sumKnown(saturatedFat,other.saturatedFat), sumKnown(cholesterolMg,other.cholesterolMg),
        sumKnown(sodiumMg,other.sodiumMg), sumKnown(fiber,other.fiber), sumKnown(sugars,other.sugars))
    fun valid() = kcal in 0.0..1000.0 && listOf(protein,carbs,fat).all { it in 0.0..100.0 } &&
        listOfNotNull(saturatedFat, fiber, sugars).all { it in 0.0..100.0 } &&
        listOfNotNull(cholesterolMg, sodiumMg).all { it in 0.0..100000.0 }
}
private fun sumKnown(a: Double?, b: Double?): Double? = if (a != null && b != null) a + b else null
fun kg(value: Double, imperial: Boolean) = if(imperial) value * 0.45359237 else value
fun cm(value: Double, imperial: Boolean) = if(imperial) value * 2.54 else value
// Mifflin-St Jeor: 10 kg + 6.25 cm - 5 years + 5 (male) or -161 (female).
fun bmr(weight: Double, height: Double, age: Int, male: Boolean): Double {
    require(weight in 30.0..400.0 && height in 100.0..250.0 && age in 18..100)
    return 10*weight + 6.25*height - 5*age + if(male) 5 else -161
}
fun targets(base: Double, activity: Double, adjustment: Int): Nutrition {
    val total = (base * activity + adjustment).roundToInt().toDouble()
    return Nutrition(total,total*.25/4,total*.5/4,total*.25/9)
}
fun burned(met: Double, weight: Double, minutes: Int) = met*3.5*weight*minutes/200

/** A rough planning estimate. Weight change is not linear. */
fun dailyChange(changeKg:Double,days:Long):Int {
    require(days>0 && changeKg.isFinite())
    return (changeKg*7700/days).roundToInt().coerceIn(-500,500)
}
