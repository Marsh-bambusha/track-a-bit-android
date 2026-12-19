package dev.track

import android.app.Application
import androidx.room.Room
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.HiltAndroidApp
import dagger.hilt.components.SingletonComponent
import dev.track.data.*
import javax.inject.Singleton
import okhttp3.OkHttpClient
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory

@HiltAndroidApp class Tracker: Application()
@Module @InstallIn(SingletonComponent::class)
object Wiring {
    @Provides @Singleton fun indianFoods(app: Application): IndianFoodCatalog =
        IndianFoodCatalog.fromAssets(app.assets)

    @Provides @Singleton fun diary(app:Application):DiaryDao =
        Room.databaseBuilder(app,DiaryDb::class.java,"diary.db")
            .addMigrations(DiaryDb.planMigration, DiaryDb.recipeMigration, DiaryDb.foodMigration,
                DiaryDb.weeklyMigration, DiaryDb.themeMigration).build().diary()
    @Provides @Singleton fun api():FoodApi {
        val client=OkHttpClient.Builder().addInterceptor {
            it.proceed(it.request().newBuilder().header("User-Agent","TrackABit/1.0 (Android dev.track)").build())
        }.build()
        return Retrofit.Builder().baseUrl("https://world.openfoodfacts.org/").client(client)
            .addConverterFactory(GsonConverterFactory.create()).build().create(FoodApi::class.java)
    }
}
