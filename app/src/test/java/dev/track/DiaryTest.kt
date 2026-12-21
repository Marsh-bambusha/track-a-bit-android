package dev.track

import androidx.lifecycle.viewModelScope
import app.cash.turbine.test
import dev.track.domain.*
import dev.track.data.*
import io.mockk.*
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.test.*
import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test
import java.io.IOException
import java.time.LocalDate

@OptIn(ExperimentalCoroutinesApi::class)
class DiaryTest {
    @Test fun mixedBrandFormats() {
        val json = """{"hits":[{"brands":["xx:mattfield-farms",null,"xx:other"]},{"brands":"Bake-Co"},{"brands":[]},{},{"brands":{}}]}"""
        val hits = com.google.gson.Gson().fromJson(json, dev.track.data.Response::class.java).products!!
        org.junit.jupiter.api.Assertions.assertEquals(listOf("mattfield farms, other", "Bake-Co", null, null, null), hits.map { it.brands })
    }
    @Test fun recipeImportPreservesUncertainMeasures() {
        val draft = parseRecipeDraft("Rice bowl\nServes 4\nIngredients:\n200 g rice\n1 cup peas\n0.5 kg carrots\nMethod:\nCook until tender.")
        assertEquals("Rice bowl", draft.name)
        assertEquals(4.0, draft.servings)
        assertEquals(listOf(200.0, null, 500.0), draft.ingredients.map { it.grams })
        assertEquals("rice", draft.ingredients.first().name)
        assertNull(parseRecipeDraft("Two eggs").servings)
    }

    @Test fun nutrientTotalsPreserveUnknownValues() {
        val known = Nutrition(150.0, 10.0, 5.0, 1.0, sodiumMg = 600.0)
        assertEquals(150.0, (known * 0.25).sodiumMg)
        assertEquals(1200.0, (known + known).sodiumMg)
        assertNull((known + Nutrition(10.0)).sodiumMg)
    }

    @Test fun barcodePrefersSavedEditAndDistinguishesMissing() = runTest {
        val repo = repository()
        val code = "12345678"
        val local = banana.copy(barcode = code, kind = "Recipe", id = 9)
        coEvery { dao.barcodeFood(code) } returns local
        assertEquals(local, repo.lookupBarcode(code).getOrThrow())
        coVerify(exactly = 0) { api.lookup(code) }
        val edited = repo.saveBarcodeFood(local.copy(name = "Edited"))
        assertEquals(9L, edited.id)
        coVerify { dao.putFood(edited) }
        coEvery { dao.barcodeFood(code) } returns null
        coEvery { api.lookup(code) } returns Lookup(null)
        coEvery { api.search(code) } returns dev.track.data.Response(listOf(
            Product("Wrong", null, code = "99999999")))
        assertNull(repo.lookupBarcode(code).getOrThrow())
        coEvery { api.search(code) } returns dev.track.data.Response(listOf(
            Product("Mustard", Facts(0.0, 0.0, 0.0, 0.0), code = code)))
        val match = requireNotNull(repo.lookupBarcode(code).getOrThrow())
        assertEquals("Mustard", match.name)
        assertFalse(match.nutrients.valid())
    }
    @Test fun recipePortionAndMealWeek() {
        val ingredient = Ingredient("Test food", 200.0, Nutrition(100.0, 10.0, 5.0, 2.0))
        val recipe = Recipe("Test batch", 4.0, listOf(ingredient))
        val logged = recipe.portion(today.toString(), "Lunch", 1.5)
        assertEquals(75.0, logged.amount)
        assertEquals(Nutrition(75.0, 7.5, 3.75, 1.5), logged.nutrients)
        assertThrows(IllegalArgumentException::class.java) { recipe.portion(today.toString(), "Lunch", 5.0) }
        assertEquals(recipe.ingredients, RecipeConverters().decodeIngredients(RecipeConverters().encodeIngredients(recipe.ingredients)))
        val week = mealWeek(Day(user, listOf(logged, logged.copy(day = today.minusDays(6).toString())), today))
        assertEquals(7, week.size)
        assertEquals(listOf(true,false,false,false,false,false,true), week.map { it.second })
    }

    @Test fun dailyStepsReadsOnlyAfterPermission() = runTest {
        val client = mockk<androidx.health.connect.client.HealthConnectClient>()
        val controller = mockk<androidx.health.connect.client.PermissionController>()
        every { client.permissionController } returns controller
        coEvery { controller.getGrantedPermissions() } returns emptySet()
        assertEquals(BurnStatus.NEEDS_ACCESS, readDailySteps(client, today).status)
        coVerify(exactly = 0) { client.aggregate(any()) }
        coEvery { controller.getGrantedPermissions() } returns setOf("android.permission.health.READ_STEPS")
        val result = mockk<androidx.health.connect.client.aggregate.AggregationResult>()
        val metric = androidx.health.connect.client.records.StepsRecord.COUNT_TOTAL
        every { result[metric] } returns 1234L
        coEvery { client.aggregate(any()) } returns result
        assertEquals(StepReading(BurnStatus.SYNCED, 1234), readDailySteps(client, today))
        every { result[metric] } returns null
        assertEquals(BurnStatus.EMPTY, readDailySteps(client, today).status)
    }
    private val dao=mockk<DiaryDao>(relaxed=true)
    private val api=mockk<FoodApi>()
    private val user=Profile(30,180.0,80.0,true,1.2,0,2000,false,false)
    private val rows=MutableStateFlow(emptyList<Entry>())
    private val today=LocalDate.now()
    private val banana=Entry(today.toString(),"Food","Banana",150.0,Nutrition(90.0,1.0,22.0,0.3))
    private fun repository():Repository {
        every { dao.profile() } returns flowOf(user)
        every { dao.history() } returns rows
        return Repository(dao,api,IndianFoodCatalog {
            listOf("Dal makhani (home)\t108\t4.9\t12.8\t4.6", "Invalid\tNaN\t0\t0\t0")
        })
    }
    @Test fun healthRecords() {
        val end=today.atTime(12,0).atZone(java.time.ZoneOffset.UTC)
        val steps=toHealth(Entry(today.toString(),"Steps","Steps",900.0),end) as androidx.health.connect.client.records.StepsRecord
        assertEquals(900L,steps.count)
        val weight=toHealth(Entry(today.toString(),"Weight","Weight",80.0),end) as androidx.health.connect.client.records.WeightRecord
        assertEquals(80.0,weight.weight.inKilograms)
        val exercise=toHealth(Entry(today.toString(),"Workout","Run",30.0),end) as androidx.health.connect.client.records.ExerciseSessionRecord
        assertEquals(end.minusMinutes(30).toInstant(),exercise.startTime)
    }
    @Test fun widget() {
        assertEquals("90 kcal today · 2046 left",todayText(Day(user,listOf(banana),today)))
    }
    @Test fun week() {
        val rows=listOf(banana,banana.copy(day=today.minusDays(7).toString()),banana.copy(day=today.minusDays(8).toString()))
        assertEquals("Days logged · 1/7 · 90 kcal total",weekly(rows,today))
    }
    @Test fun mealStreak() {
        val yesterday=banana.copy(day=today.minusDays(1).toString())
        assertEquals(2,streak(listOf(banana,banana,yesterday,banana.copy(day=today.minusDays(3).toString())),today))
        assertEquals(0,streak(listOf(yesterday,banana.copy(kind="Recipe")),today))
    }
    @Test fun export() {
        val text=csv(listOf(banana.copy(name="=A, \"B\""),banana.copy(kind="Recipe")))
        assertTrue(text.contains("\"'=A, \"\"B\"\"\""))
        assertEquals(2,text.trim().lines().size)
        assertTrue(text.contains("150.0,g,90.0"))
    }
    @Test fun burnedCalories()=runTest {
        val walk=Entry(today.toString(),"Workout","Walk",30.0,energy=126.0)
        val day=Day(user,listOf(walk,walk.copy(day=today.minusDays(1).toString()),banana),today)
        val client=mockk<androidx.health.connect.client.HealthConnectClient>()
        val controller=mockk<androidx.health.connect.client.PermissionController>()
        every { client.permissionController } returns controller
        coEvery { controller.getGrantedPermissions() } returns emptySet()
        val denied=readBurned(client,today)
        assertEquals(BurnStatus.NEEDS_ACCESS,denied.status)
        assertEquals(126,denied.displayed(day))
        coVerify(exactly=0) { client.aggregate(any()) }
        coEvery { controller.getGrantedPermissions() } returns setOf("android.permission.health.READ_ACTIVE_CALORIES_BURNED")
        val result=mockk<androidx.health.connect.client.aggregate.AggregationResult>()
        coEvery { client.aggregate(any()) } returns result
        val metric=androidx.health.connect.client.records.ActiveCaloriesBurnedRecord.ACTIVE_CALORIES_TOTAL
        every { result[metric] } returns androidx.health.connect.client.units.Energy.kilocalories(345.0)
        assertEquals(345,readBurned(client,today).displayed(day))
        every { result[metric] } returns null
        assertEquals(126,readBurned(client,today).displayed(day))
        assertEquals(0,BurnReading(BurnStatus.SYNCED,0.0).displayed(day))
        assertEquals(2046.0,day.remaining)
    }
    @Test fun goalTimeline() {
        val start=today.toEpochDay()
        assertEquals(-275,dailyChange(-2.0,56))
        assertEquals(275,dailyChange(2.0,56))
        assertEquals(500,dailyChange(4.0,3))
        assertThrows(IllegalArgumentException::class.java){dailyChange(1.0,0)}
        val plan=user.copy(adjustment=-275,startDay=start,deadline=start+56,customKcal=1900,onlyDay=start)
        assertEquals(1900.0,plan.goal(today).kcal)
        assertEquals(1861.0,plan.goal(today.plusDays(1)).kcal)
        assertEquals(2136.0,plan.goal(today.plusDays(57)).kcal)
        assertEquals(1900.0,plan.copy(onlyDay=null).goal(today.plusDays(2)).kcal)
    }
    @Test fun estimates() {
        assertEquals(1780.0,bmr(80.0,180.0,30,true))
        assertEquals(1614.0,bmr(80.0,180.0,30,false))
        assertThrows(IllegalArgumentException::class.java){ bmr(1.0,180.0,30,true) }
        assertEquals(45.359237,kg(100.0,true),0.00001)
        assertEquals(177.8,cm(70.0,true),0.0001)
        assertEquals(70.0,kg(70.0,false))
        assertEquals(180.0,cm(180.0,false))
        assertEquals(210.0,burned(5.0,80.0,30))
        assertEquals(2136.0,user.goal().kcal)
        for(delta in listOf(-250,0,250)) with(targets(1780.0,1.2,delta)) {
            assertEquals(2136.0+delta,kcal)
            assertEquals(kcal,4*protein+4*carbs+9*fat,0.001)
        }
    }
    @Test fun barcode()=runTest {
        coEvery { api.lookup("12345678") } returns Lookup(Product("Milk",Facts(62.0,3.0,5.0,3.0)))
        assertEquals("Milk",repository().search("12345678").getOrThrow().single().name)
        coVerify(exactly=0) { api.search(any()) }
    }
    @Test fun search()=runTest {
        val repo=repository()
        coEvery { api.search("empty") } returns Response(null)
        coEvery { api.search("bad") } throws IOException()
        coEvery { api.search("fruit") } returns Response(listOf(Product(null,null),
            Product("Banana",Facts(90.0,1.0,22.0,0.3)),Product("Incomplete",Facts(null,null,null,null))))
        assertTrue(repo.search("empty").getOrThrow().isEmpty())
        assertTrue(repo.search("bad").isFailure)
        assertEquals(banana.nutrients,repo.search(" fruit ").getOrThrow().single().nutrients)
    }
    @Test fun indianSearchUsesOfflineCatalog()=runTest {
        val repo=repository()
        val dal=repo.search("  MAKHANI dal ",indianOnly=true).getOrThrow().single()
        assertEquals("Dal makhani (home)",dal.name)
        assertEquals(Nutrition(108.0,4.9,12.8,4.6),dal.nutrients)
        assertTrue(repo.search("invalid",indianOnly=true).getOrThrow().isEmpty())
        assertTrue(repo.search("..",indianOnly=true).getOrThrow().isEmpty())
        coVerify(exactly=0) { api.search(any()) }
        coVerify(exactly=0) { api.lookup(any()) }
    }
    @Test fun foodPickerOnlineSearchUsesGlobalProductNames()=runTest {
        coEvery { api.search("Maggi") } returns Response(
            listOf(Product("Maggi", Facts(450.0, 8.0, 62.0, 18.0))),
        )
        val result = repository().searchOnlineForPicker(" Maggi ").getOrThrow()
        assertEquals("Maggi", result.single().name)
        coVerify(exactly=1) { api.search("Maggi") }
        coVerify(exactly=0) { api.lookup(any()) }
    }
    @Test fun saves()=runTest {
        val repo=repository()
        repo.save(user)
        repo.record(banana,true)
        val portion=banana.copy(nutrients=banana.nutrients*1.5)
        coVerify { dao.add(portion,banana.copy(kind="Recipe",amount=100.0)) }
        repo.record(banana)
        coVerify { dao.add(portion) }
        val water=Entry(today.toString(),"Water","Water",250.0)
        repo.record(water)
        repo.remove(water)
        coVerify { dao.add(water);dao.remove(water);dao.save(user) }
    }
    @Test fun dashboard()=runTest {
        Dispatchers.setMain(UnconfinedTestDispatcher(testScheduler))
        val model=DiaryModel(repository())
        try {
            model.day.test {
                var first=awaitItem()
                if(first==null) first=awaitItem()
                assertEquals(2136.0,first!!.remaining)
                rows.value=listOf(banana.copy(amount=100.0),Entry(today.toString(),"Water","Water",250.0))
                val updated=awaitItem()!!
                assertEquals(2046.0,updated.remaining)
                assertEquals(250.0,updated.water)
                model.select(today.minusDays(1))
                assertEquals(0.0,awaitItem()!!.eaten.kcal)
            }
        } finally { model.viewModelScope.cancel(); Dispatchers.resetMain() }
    }
}
