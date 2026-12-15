package dev.track.data

import com.google.gson.annotations.SerializedName
import dev.track.domain.Nutrition
import javax.inject.Inject
import kotlinx.coroutines.CancellationException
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
class Repository @Inject constructor(private val dao:DiaryDao, private val api:FoodApi) {
    val profile=dao.profile()
    val history=dao.history()
    suspend fun save(profile:Profile)=dao.save(profile)
    suspend fun remove(entry:Entry)=dao.remove(entry)
    suspend fun record(entry:Entry, custom:Boolean=false) {
        if(entry.kind!="Food") { dao.add(entry); return }
        require(entry.amount in 0.1..5000.0 && entry.nutrients.valid())
        val portion=entry.copy(nutrients=entry.nutrients*(entry.amount/100))
        if(custom) dao.add(portion,entry.copy(kind="Recipe",amount=100.0)) else dao.add(portion)
    }
    suspend fun search(query:String):Result<List<Entry>> = try {
        val text=query.trim()
        val products=if(text.matches(Regex("[0-9]{8,14}"))) listOfNotNull(api.lookup(text).product)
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
