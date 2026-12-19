package dev.track

import androidx.compose.runtime.*
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import dev.track.data.*
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.first
import org.junit.*
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import androidx.lifecycle.viewModelScope

class DeviceTest {
    @get:Rule val compose=createComposeRule()
    private val db=Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext(),DiaryDb::class.java).build()
    private val dao=db.diary()
    private val model=DiaryModel(Repository(dao,object:FoodApi {
        override suspend fun lookup(code:String)=Lookup(null)
        override suspend fun search(query:String)=Response(listOf(Product("Oats",Facts(350.0,12.0,60.0,6.0))))
    },IndianFoodCatalog.fromAssets(ApplicationProvider.getApplicationContext<android.app.Application>().assets)))
    @After fun close() { model.viewModelScope.cancel(); db.close() }
    @Test fun history()=runBlocking {
        val date="2026-12-01"
        dao.add(Entry(date,"Food","Apple",70.0),Entry(date,"Workout","Run",30.0),Entry(date,"Weight","Weight",65.0))
        val rows=dao.history().first()
        assertEquals(listOf("Weight","Workout","Food"),rows.map{it.kind})
        dao.remove(rows.first())
        assertEquals(2,dao.history().first().size)
        val recipe = Recipe("Test batch", 3.0,
            listOf(Ingredient("Test food", 100.0, dev.track.domain.Nutrition(90.0, 3.0, 2.0, 1.0))))
        dao.addRecipe(recipe)
        assertEquals(recipe.ingredients, dao.recipes().first().single().ingredients)
    }
    private fun input(label:String,value:String) {
        compose.onNodeWithText(label).performScrollTo().performTextReplacement(value)
    }
    private fun tap(label:String) { compose.onNodeWithText(label).performScrollTo().performClick() }
    private fun waitFor(label:String) {
        compose.waitUntil(15000) { compose.onAllNodesWithText(label).fetchSemanticsNodes().isNotEmpty() }
    }
    private fun tab(label:String) { compose.onNodeWithText(label).performClick() }
    private fun startDiary() {
        runBlocking { dao.save(Profile(30,180.0,80.0,true,1.2,0,2000,false,false)) }
        compose.setContent { val day by model.day.collectAsState(); day?.let { Diary(it,model) } }
        waitFor("2136 kcal left")
    }
    @Test fun movementAndWater() {
        startDiary()
        tap("+ 250 ml")
        waitFor("Water · 250 / 2000 ml")
        tab("Move")
        input("Exercise","Walk")
        input("Minutes","30")
        tap("Log workout")
        input("Step count","900")
        tap("Log steps locally")
        compose.waitUntil(12000) { model.day.value?.rows?.any{it.energy==126.0}==true }
        tab("Weight")
        input("Weight (kg)","80")
        tap("Log weight")
        tap("Previous")
        input("Weight (kg)","81")
        tap("Log weight")
        waitFor("By entry · oldest first · kg")
        tap("Next")
        tab("Day")
        waitFor("Walk")
        waitFor("126 kcal burned")
        waitFor("2136 kcal left")
        waitFor("900 steps")
        waitFor("80 kg")
    }
    @Test fun lookupAndSettings() {
        startDiary()
        tab("Food")
        compose.onNodeWithText("Camera").assertIsDisplayed()
        compose.onNodeWithText("Barcode").assertIsDisplayed()
        tap("Search")
        val search = compose.onNodeWithText("Dish or product")
        search.assertIsDisplayed().performTextReplacement("dal makhani")
        waitFor("Dal makhani (home)")
        compose.onNodeWithText("Dish or product").assertIsDisplayed()
        search.performTextReplacement("reliance semolina suji")
        waitFor("(Reliance) Semolina Suji Rawa")
        search.performTextReplacement("test oat product")
        waitFor("Oats")
        compose.onNodeWithText("Oats").performClick()
        waitFor("Queue serving")
        tap("Queue serving")
        compose.onNodeWithContentDescription("Log selected items").performClick()
        compose.waitUntil(10000) { model.day.value?.eaten?.kcal==350.0 }
        tab("Day")
        waitFor("1786 kcal left")
        tap("Remove")
        waitFor("2136 kcal left")
        tab("Profile")
        tap("Imperial")
        compose.onNodeWithText("Imperial").assertIsSelected()
        tap("Dark theme")
        compose.onNodeWithText("Dark theme").assertIsSelected()
        tap("Gain")
        compose.onNodeWithText("Gain").assertIsSelected()
        input("Target weight (lb)","180.4")
        tap("8 weeks")
        input("Daily water (ml)","2200")
        compose.onNodeWithText("Save profile").assertIsEnabled()
        tap("Save profile")
        compose.waitUntil(10000) { model.day.value?.profile?.let{it.imperial && it.dark && it.adjustment==249}==true }
        tab("Day")
        waitFor("Water · 0 / 2200 ml")
    }
    @Test fun mealDetailsAndRecipe() {
        startDiary()
        tab("Food")
        tap("Recipes")
        tap("Import recipe")
        input("Recipe text", "Test bowl\nServes 2\nIngredients:\n100 g Test grain\nMethod:\nCook.")
        tap("Review ingredients")
        compose.onNodeWithText("Save recipe").assertIsNotEnabled()
        tap("Enter nutrition")
        input("Ingredient calories", "100")
        input("Ingredient protein (g)", "10")
        input("Ingredient carbs (g)", "10")
        input("Ingredient fat (g)", "2")
        tap("Add manual ingredient")
        tap("Save recipe")
        waitFor("Use recipe")
        tap("Use recipe")
        input("Servings eaten", "0.5")
        tap("Log recipe serving")
        compose.waitUntil(10000) { model.day.value?.eaten?.kcal == 25.0 }
        tab("Day")
        waitFor("7-day meal streak")
        waitFor("Steps")
        tap("Protein")
        waitFor("Macronutrients")
        tap("View All Nutrients")
        waitFor("Test bowl · Breakfast")
    }

    @Test fun readsRecipeFilesOnDevice() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<android.app.Application>()
        val text = java.io.File.createTempFile("recipe-test", ".txt", context.cacheDir)
        val pdf = java.io.File.createTempFile("recipe-test", ".pdf", context.cacheDir)
        try {
            text.writeText("Test bowl\nServes 2\nIngredients:\n100 g rice")
            val fromText = readRecipeDocument(context, android.net.Uri.fromFile(text))
            assertEquals(2.0, parseRecipeDraft(fromText).servings)
            val document = android.graphics.pdf.PdfDocument()
            try {
                val page = document.startPage(android.graphics.pdf.PdfDocument.PageInfo.Builder(420, 560, 1).create())
                val paint = android.graphics.Paint().apply { textSize = 30f; color = android.graphics.Color.BLACK }
                page.canvas.drawText("Ingredients", 25f, 55f, paint)
                page.canvas.drawText("100 g rice", 25f, 100f, paint)
                document.finishPage(page)
                pdf.outputStream().use(document::writeTo)
            } finally {
                document.close()
            }
            val fromPdf = readRecipeDocument(context, android.net.Uri.fromFile(pdf))
            assertTrue(fromPdf.contains("rice", ignoreCase = true))
        } finally {
            text.delete()
            pdf.delete()
        }
    }

    @Test fun personalPlan() {
        startDiary()
        tap("Edit goal")
        tap("Lose")
        compose.onNodeWithText("Save profile").assertIsNotEnabled()
        tap("8 weeks")
        input("Target weight (kg)","82")
        compose.onNodeWithText("Save profile").assertIsNotEnabled()
        input("Target weight (kg)","78")
        waitFor("Loss  ·  2 kg")
        waitFor("1861 kcal/day")
        tap("Set my own")
        input("My limit (kcal)","1900")
        tap("Today only")
        tap("Save profile")
        compose.waitUntil(10000) { model.day.value?.remaining==1900.0 }
        tab("Day")
        waitFor("1900 kcal left")
        tap("Edit goal")
        compose.onNodeWithText("Target weight (kg)").assertTextContains("78")
    }
    @Test fun onboardingAndFood() {
        compose.setContent { val day by model.day.collectAsState(); day?.let { Diary(it,model) } }
        waitFor("Age in years")
        compose.onNodeWithText("Gender").assertExists()
        input("Age in years","30")
        input("Height (cm)","180")
        input("Weight (kg)","80")
        tap("Male")
        compose.onNodeWithText("Save profile").assertIsEnabled()
        tap("Save profile")
        waitFor("2136 kcal left")
        compose.onNodeWithText("Food").performClick()
        input("Serving (g)","150")
        input("Food name","Banana")
        input("Calories (kcal)","90")
        input("Protein (g)","1")
        input("Carbs (g)","22")
        input("Fat (g)","0.3")
        compose.onNodeWithText("Log and save food").assertIsEnabled()
        tap("Log and save food")

        compose.waitUntil(10000) { model.day.value?.eaten?.kcal==135.0 }
        compose.onNodeWithText("Day").performClick()
        waitFor("2001 kcal left")
        compose.onNodeWithText("Breakfast Banana").assertExists()
    }
}
