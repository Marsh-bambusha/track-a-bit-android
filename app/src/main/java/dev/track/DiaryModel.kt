package dev.track

import androidx.lifecycle.*
import dagger.hilt.android.lifecycle.HiltViewModel
import dev.track.data.*
import dev.track.domain.*
import java.time.LocalDate
import javax.inject.Inject
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*

data class Day(val profile:Profile?, val history:List<Entry>, val date:LocalDate) {
    val rows=history.filter { it.day==date.toString() && it.kind!="Recipe" }
    val eaten=rows.filter { it.kind=="Food" }.map(Entry::nutrients).reduceOrNull(Nutrition::plus) ?: Nutrition()
    val water=rows.filter { it.kind=="Water" }.sumOf { it.amount }
    val workoutKcal=rows.filter { it.kind=="Workout" }.sumOf { it.energy }
    val remaining=(profile?.goal(date)?.kcal?:0.0)-eaten.kcal
}
data class Results(
    val foods: List<Entry> = emptyList(),
    val message: String = "",
)
@HiltViewModel
class DiaryModel @Inject constructor(private val repo:Repository):ViewModel() {
    private val date=MutableStateFlow(LocalDate.now())
    val day=combine(repo.profile,repo.history,date,::Day)
        .stateIn(viewModelScope,SharingStarted.WhileSubscribed(5000),null)
    private val results=MutableStateFlow(Results())
    val searchState=results.asStateFlow()
    private val feedback=MutableSharedFlow<String>()
    val messages=feedback.asSharedFlow()
    private var pending:Job?=null
    fun select(value:LocalDate) { date.value=value }
    fun clearResults() {
        pending?.cancel()
        results.value=Results()
    }
    fun search(query:String, indianOnly:Boolean=false) {
        pending?.cancel()
        pending=viewModelScope.launch {
            results.value=Results(message="Searching…")
            results.value=repo.search(query,indianOnly).fold(
                { Results(it,if(it.isEmpty()) "No complete matches. Try manual entry." else "") },
                { Results(message="Search unavailable. You can still enter food manually.") })
        }
    }

    fun searchFoodPicker(query: String) {
        clearResults()
        if (query.trim().length < 2) return
        pending = viewModelScope.launch {
            delay(150)
            val local = repo.search(query, indianOnly = true).getOrDefault(emptyList())
            results.value = Results(local, "Checking online for more matches…")
            // Keep catalog results responsive while batching online requests.
            delay(1050)
            results.value = repo.searchOnlineForPicker(query).fold(
                { online ->
                    val combined = (local + online).distinctBy {
                        it.name.trim().lowercase(java.util.Locale.ROOT) to it.nutrients
                    }
                    Results(combined, if (combined.isEmpty()) "No matches. Try a different name." else "")
                },
                { Results(local, "Online search unavailable. Try again or enter the food manually.") },
            )
        }
    }
    private fun write(operation:suspend ()->Unit) {
        viewModelScope.launch {
            try { operation(); feedback.emit("Saved") }
            catch(e:CancellationException){throw e}
            catch(e:Exception){feedback.emit("Could not save. Check your entry and try again.")}
        }
    }
    fun save(profile:Profile)=write { repo.save(profile) }
    fun add(row:Entry,custom:Boolean=false)=write { repo.record(row,custom) }
    val recipes by lazy { repo.recipes() }
    suspend fun lookupBarcode(code: String) = repo.lookupBarcode(code)
    suspend fun saveBarcodeFood(food: Entry) = repo.saveBarcodeFood(food)
    fun logFoods(entries: List<Entry>) = write { repo.recordFoods(entries) }
    fun saveRecipe(recipe: Recipe) = write { repo.saveRecipe(recipe) }
    fun logRecipe(recipe: Recipe, date: LocalDate, meal: String, servings: Double) =
        write { repo.logRecipe(recipe, date.toString(), meal, servings) }
    fun saveCustomFood(name: String, nutrition: Nutrition) = write { repo.saveCustomFood(name, nutrition) }
    fun remove(row:Entry)=write { repo.remove(row) }
}

fun streak(history:List<Entry>,end:LocalDate):Int {
    val logged=history.filter { it.kind=="Food" }.map { it.day }.toSet()
    var count=0
    while(end.minusDays(count.toLong()).toString() in logged) count++
    return count
}
