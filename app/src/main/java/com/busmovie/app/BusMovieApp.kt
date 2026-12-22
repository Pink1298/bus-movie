package com.busmovie.app

import android.app.Application
import android.content.ComponentCallbacks2
import android.content.Context
import coil.Coil
import coil.ImageLoader
import coil.ImageLoaderFactory
import coil.disk.DiskCache
import coil.memory.MemoryCache
import com.busmovie.app.core.data.local.BusMovieDatabase
import com.busmovie.app.core.data.local.UserPreferencesRepository
import com.busmovie.app.core.data.repository.MovieRepository
import com.busmovie.app.core.network.KkphimApiService
import com.busmovie.app.core.network.KkphimCatalogDataSource
import com.busmovie.app.core.network.OkHttpProvider
import com.busmovie.app.core.network.VsmovApiService
import com.busmovie.app.core.network.VsmovCatalogDataSource
import com.busmovie.app.core.platform.CrashReporter
import com.busmovie.app.core.platform.NetworkMonitor
import com.busmovie.app.core.player.DeviceCapabilityInspector
import com.busmovie.app.core.player.DeviceDisplayCapabilities
import com.busmovie.app.core.update.AppUpdateManager
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.serialization.json.Json
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import retrofit2.Retrofit
import retrofit2.converter.kotlinx.serialization.asConverterFactory
import java.io.File

class AppContainer(context: Context) {
    private val appContext = context.applicationContext

    private val apiOkHttpClient: OkHttpClient =
        OkHttpProvider.createApiClient(appContext, isDebug = BuildConfig.DEBUG)
    val okHttpClient: OkHttpClient =
        OkHttpProvider.createStreamingClient(isDebug = BuildConfig.DEBUG)
    val imageOkHttpClient: OkHttpClient =
        OkHttpProvider.createImageClient(isDebug = BuildConfig.DEBUG)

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

    private val kkphimRetrofit: Retrofit = Retrofit.Builder()
        .baseUrl("https://phimapi.com/")
        .client(apiOkHttpClient)
        .addConverterFactory(json.asConverterFactory("application/json".toMediaType()))
        .build()

    val kkphimApiService: KkphimApiService = kkphimRetrofit.create(KkphimApiService::class.java)

    val database: BusMovieDatabase = BusMovieDatabase.create(appContext)
    val preferencesRepository: UserPreferencesRepository = UserPreferencesRepository(appContext)
    val movieRepository: MovieRepository = MovieRepository(
        vsmovDataSource = VsmovCatalogDataSource(apiService),
        kkphimDataSource = KkphimCatalogDataSource(kkphimApiService),
        watchProgressDao = database.watchProgressDao(),
        favoriteDao = database.favoriteDao(),
        sourceModeFlow = preferencesRepository.preferences.map { it.movieSourceMode }.distinctUntilChanged()
    )

    val appUpdateManager: AppUpdateManager = AppUpdateManager(
        context = appContext,
        okHttpClient = okHttpClient,
        preferencesRepository = preferencesRepository,
        manifestUrl = BuildConfig.UPDATE_MANIFEST_URL,
        githubReleaseUrl = BuildConfig.GITHUB_RELEASES_API_URL,
        currentVersionCode = BuildConfig.VERSION_CODE,
        currentVersionName = BuildConfig.VERSION_NAME
    )

    val networkMonitor: NetworkMonitor = NetworkMonitor(appContext)
    val deviceCapabilities: DeviceDisplayCapabilities by lazy {
        DeviceCapabilityInspector.inspect(appContext)
    }
}

class BusMovieApp : Application(), ImageLoaderFactory {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        CrashReporter.install(this)
        container = AppContainer(this)
        container.appUpdateManager.cleanupOldApks()
    }

    override fun newImageLoader(): ImageLoader {
        val isLowRam = runCatching { container.deviceCapabilities.isLowRamDevice }.getOrDefault(true)
        return ImageLoader.Builder(this)
            .okHttpClient(container.imageOkHttpClient)
            .memoryCache {
                MemoryCache.Builder(this)
                    .maxSizePercent(if (isLowRam) 0.10 else 0.18)
                    .build()
            }
            .diskCache {
                DiskCache.Builder()
                    .directory(File(cacheDir, "coil_image_cache"))
                    .maxSizeBytes(32L * 1024L * 1024L)
                    .build()
            }
            .allowRgb565(true)
            .crossfade(!isLowRam)
            .build()
    }

    override fun onTrimMemory(level: Int) {
        super.onTrimMemory(level)
        if (level >= ComponentCallbacks2.TRIM_MEMORY_RUNNING_LOW) {
            runCatching { Coil.imageLoader(this).memoryCache?.clear() }
        }
    }

    override fun onLowMemory() {
        super.onLowMemory()
        runCatching { Coil.imageLoader(this).memoryCache?.clear() }
    }
}
