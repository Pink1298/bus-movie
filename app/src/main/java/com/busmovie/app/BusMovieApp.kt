package com.busmovie.app

import android.app.Application
import android.content.Context
import com.busmovie.app.core.data.local.BusMovieDatabase
import com.busmovie.app.core.data.local.UserPreferencesRepository
import com.busmovie.app.core.data.repository.MovieRepository
import com.busmovie.app.core.network.OkHttpProvider
import com.busmovie.app.core.network.VsmovApiService
import com.busmovie.app.core.platform.NetworkMonitor
import com.busmovie.app.core.player.DeviceCapabilityInspector
import com.busmovie.app.core.player.DeviceDisplayCapabilities
import kotlinx.serialization.json.Json
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import retrofit2.Retrofit
import retrofit2.converter.kotlinx.serialization.asConverterFactory

class AppContainer(context: Context) {
    private val appContext = context.applicationContext

    private val apiOkHttpClient: OkHttpClient =
        OkHttpProvider.createApiClient(appContext, isDebug = BuildConfig.DEBUG)
    val okHttpClient: OkHttpClient =
        OkHttpProvider.createStreamingClient(isDebug = BuildConfig.DEBUG)

    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
        coerceInputValues = true
        explicitNulls = false
    }

    private val retrofit: Retrofit = Retrofit.Builder()
        .baseUrl("https://vsmov.com/api/")
        .client(apiOkHttpClient)
        .addConverterFactory(json.asConverterFactory("application/json".toMediaType()))
        .build()

    val apiService: VsmovApiService = retrofit.create(VsmovApiService::class.java)

    val database: BusMovieDatabase = BusMovieDatabase.create(appContext)
    val preferencesRepository: UserPreferencesRepository = UserPreferencesRepository(appContext)
    val movieRepository: MovieRepository = MovieRepository(
        api = apiService,
        watchProgressDao = database.watchProgressDao(),
        favoriteDao = database.favoriteDao()
    )

    val networkMonitor: NetworkMonitor = NetworkMonitor(appContext)
    val deviceCapabilities: DeviceDisplayCapabilities by lazy {
        DeviceCapabilityInspector.inspect(appContext)
    }
}

class BusMovieApp : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
    }
}
