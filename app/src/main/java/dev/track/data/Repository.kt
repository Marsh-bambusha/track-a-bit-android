package dev.track.data

import com.google.gson.annotations.SerializedName
import dev.track.domain.Nutrition
import javax.inject.Inject
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import retrofit2.http.*

data class Response(@SerializedName("hits") val products:List<Product>?)
data class Product(@SerializedName("product_name") val name:String?,val nutriments:Facts?)
data class Facts(@SerializedName("energy-kcal_100g") val calories:Double?, val proteins_100g:Double?,
    val carbohydrates_100g:Double?, val fat_100g:Double?)
data class Lookup(val product:Product?)
interface FoodApi {
    @GET("api/v2/product/{code}.json?fields=product_name,nutriments")
    suspend fun lookup(@Path("code") code:String):Lookup
    @GET("https://search.openfoodfacts.org/search?page_size=20&fields=product_name,nutriments")
    suspend fun search(@Query("q") query:String):Response
}
class Repository @Inject constructor(
    private val dao: DiaryDao,
    private val api: FoodApi,
    private val indianFoods: IndianFoodCatalog,
) {
    val profile=dao.profile()
    val history=dao.history()
    fun recipes() = dao.recipes()
    suspend fun saveRecipe(recipe: Recipe) {
        require(recipe.valid())
        dao.addRecipe(recipe)
    }
    suspend fun logRecipe(recipe: Recipe, day: String, meal: String, servings: Double) =
        dao.add(recipe.portion(day, meal, servings))

    suspend fun saveCustomFood(name: String, nutrition: Nutrition) {
        require(name.isNotBlank() && nutrition.valid())
        dao.add(Entry("", "Recipe", name.trim(), 100.0, nutrition))
    }
    suspend fun save(profile:Profile)=dao.save(profile)
    suspend fun remove(entry:Entry)=dao.remove(entry)
    suspend fun record(entry:Entry, custom:Boolean=false) {
        if(entry.kind!="Food") { dao.add(entry); return }
        require(entry.amount in 0.1..5000.0 && entry.nutrients.valid())
        val portion=entry.copy(nutrients=entry.nutrients*(entry.amount/100))
        if(custom) dao.add(portion,entry.copy(kind="Recipe",amount=100.0)) else dao.add(portion)
    }
    suspend fun search(query:String, indianOnly:Boolean=false):Result<List<Entry>> {
        if (indianOnly) {
            return try {
                Result.success(indianFoods.search(query))
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Result.failure(e)
            }
        }
        return searchOpenFoodFacts(query)
    }

    private val searchLock = Mutex()
    private var lastOnlineSearchMs: Long? = null

    suspend fun searchOnlineForPicker(query: String): Result<List<Entry>> {
        val text = query.trim()
        if (text.isEmpty()) return Result.success(emptyList())
        searchLock.withLock {
            val now = System.nanoTime() / 1_000_000
            val elapsed = lastOnlineSearchMs?.let { now - it } ?: 7000L
            delay((7000L - elapsed).coerceAtLeast(0))
            lastOnlineSearchMs = System.nanoTime() / 1_000_000
        }
        return searchOpenFoodFacts(text, allowBarcode = false)
    }

    private suspend fun searchOpenFoodFacts(query:String, allowBarcode:Boolean=true):Result<List<Entry>> = try {
        val text=query.trim()
        val products=if(allowBarcode && text.matches(Regex("[0-9]{8,14}"))) listOfNotNull(api.lookup(text).product)
            else api.search(text).products.orEmpty()
        Result.success(products.mapNotNull {
            val f=it.nutriments ?: return@mapNotNull null
            if(it.name.isNullOrBlank()) return@mapNotNull null
            val n=Nutrition(f.calories?:return@mapNotNull null,f.proteins_100g?:return@mapNotNull null,
                f.carbohydrates_100g?:return@mapNotNull null,f.fat_100g?:return@mapNotNull null)
            if(n.valid()) Entry("","Food",it.name,100.0,n) else null
        })
    } catch(e:CancellationException) { throw e }
      catch(e:Exception) { Result.failure(e) }
}
