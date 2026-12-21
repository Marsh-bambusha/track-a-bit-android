package dev.track.data

import com.google.gson.annotations.SerializedName
import com.google.gson.annotations.JsonAdapter
import com.google.gson.JsonDeserializer
import com.google.gson.JsonDeserializationContext
import com.google.gson.JsonElement
import java.lang.reflect.Type
import dev.track.domain.Nutrition
import javax.inject.Inject
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import retrofit2.http.*

data class Response(@SerializedName("hits") val products:List<Product>?)
data class Product(@SerializedName("product_name") val name:String?,val nutriments:Facts?,
    @field:JsonAdapter(BrandReader::class) val brands: String? = null,
    val serving_quantity: Double? = null, val serving_quantity_unit: String? = null, val code: String? = null)

// Search returns brand tags, while barcode lookup can return a plain label.
class BrandReader : JsonDeserializer<String> {
    override fun deserialize(json: JsonElement, type: Type, context: JsonDeserializationContext): String? {
        if (json.isJsonPrimitive && json.asJsonPrimitive.isString) return json.asString
        if (!json.isJsonArray) return null
        return json.asJsonArray.mapNotNull {
            if (it.isJsonPrimitive && it.asJsonPrimitive.isString)
                it.asString.removePrefix("xx:").replace('-', ' ').trim().ifBlank { null }
            else null
        }.distinct().joinToString(", ").ifBlank { null }
    }
}
data class Facts(@SerializedName("energy-kcal_100g") val calories:Double?, val proteins_100g:Double?,
    val carbohydrates_100g:Double?, val fat_100g:Double?,
    @SerializedName("saturated-fat_100g") val saturatedFat: Double? = null,
    val cholesterol_100g: Double? = null, val sodium_100g: Double? = null,
    val fiber_100g: Double? = null, val sugars_100g: Double? = null)

private fun Product.toFood(barcode: String? = null): Entry? {
    val label = name?.trim()?.takeIf { it.isNotEmpty() } ?: return null
    val f = nutriments
    val nutrition = Nutrition(f?.calories ?: -1.0, f?.proteins_100g ?: -1.0,
        f?.carbohydrates_100g ?: -1.0, f?.fat_100g ?: -1.0,
        f?.saturatedFat, f?.cholesterol_100g?.times(1000), f?.sodium_100g?.times(1000),
        f?.fiber_100g, f?.sugars_100g)
    val grams = serving_quantity?.takeIf { serving_quantity_unit == "g" && it in 0.1..5000.0 }
    return Entry("", "Food", label, 100.0, nutrition, barcode = barcode, brand = brands, servingGrams = grams)
}
data class Lookup(val product:Product?)
interface FoodApi {
    @GET("api/v2/product/{code}.json?fields=product_name,nutriments,brands,serving_quantity,serving_quantity_unit")
    suspend fun lookup(@Path("code") code:String):Lookup
    @GET("https://search.openfoodfacts.org/search?page_size=20&fields=code,product_name,nutriments,brands,serving_quantity,serving_quantity_unit")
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
    suspend fun lookupBarcode(code: String): Result<Entry?> = try {
        require(code.matches(Regex("[0-9]{8,14}")))
        Result.success(dao.barcodeFood(code) ?: resolveProduct(code))
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Result.failure(e)
    }

    private suspend fun resolveProduct(code: String): Entry? {
        val local = indianFoods.barcode(code)
        if (local?.nutrients?.valid() == true) return local
        var failure: Exception? = null
        suspend fun attempt(fetch: suspend () -> Product?): Entry? = try {
            fetch()?.toFood(code)?.reviewNutrition()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (e !is retrofit2.HttpException || e.code() != 404) failure = e
            null
        }
        val direct = attempt { api.lookup(code).product }
        if (direct?.nutrients?.valid() == true) return direct
        val indexed = attempt {
            api.search(code).products?.firstOrNull { product ->
                product.code?.let { barcodeKey(it) == barcodeKey(code) } == true
            }
        }
        return indexed?.takeIf { it.nutrients.valid() } ?: direct ?: local ?: indexed
            ?: failure?.let { throw it }
    }

    suspend fun saveBarcodeFood(food: Entry): Entry {
        val code = requireNotNull(food.barcode)
        require(code.matches(Regex("[0-9]{8,14}")) && food.name.isNotBlank() && food.nutrients.valid())
        require(food.servingGrams == null || food.servingGrams in 0.1..5000.0)
        val existing = dao.barcodeFood(code)
        val saved = food.copy(id = existing?.id ?: 0, day = "", kind = "Recipe", amount = 100.0, meal = "", energy = 0.0)
        dao.putFood(saved)
        return saved
    }

    suspend fun recordFoods(entries: List<Entry>) {
        require(entries.all { it.kind == "Food" && it.amount in 0.1..5000.0 && it.nutrients.valid() })
        if(entries.isNotEmpty()) dao.add(*entries.map {
            it.copy(id = 0, nutrients = it.nutrients * (it.amount / 100))
        }.toTypedArray())
    }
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
        Result.success(products.mapNotNull { it.toFood()?.takeIf { food -> food.nutrients.valid() } })
    } catch(e:CancellationException) { throw e }
      catch(e:Exception) { Result.failure(e) }
}
