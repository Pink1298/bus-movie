package com.busmovie.app.core.network

import android.content.Context
import android.util.Log
import okhttp3.Cache
import okhttp3.ConnectionPool
import okhttp3.Dispatcher
import okhttp3.Interceptor
import okhttp3.OkHttpClient
import java.io.File
import java.util.concurrent.TimeUnit

object OkHttpProvider {
    private const val TAG = "BusMovieHttp"
    private const val API_CACHE_BYTES = 20L * 1024L * 1024L

    fun createApiClient(context: Context, isDebug: Boolean = false): OkHttpClient {
        val cacheDir = File(context.applicationContext.cacheDir, "http_api_cache")
        val dispatcher = Dispatcher().apply {
            maxRequests = 48
            maxRequestsPerHost = 10
        }
        return OkHttpClient.Builder()
            .dispatcher(dispatcher)
            .cache(Cache(cacheDir, API_CACHE_BYTES))
            .connectionPool(ConnectionPool(6, 5, TimeUnit.MINUTES))
            .connectTimeout(12, TimeUnit.SECONDS)
            .readTimeout(20, TimeUnit.SECONDS)
            .writeTimeout(15, TimeUnit.SECONDS)
            .retryOnConnectionFailure(true)
            .followRedirects(true)
            .followSslRedirects(true)
            .addInterceptor(headerInterceptor(isDebug))
            .build()
    }

    /**
     * Dedicated streaming client with isolated dispatcher & HTTP/2 keep-alive so poster/API
     * traffic never starves HLS/DASH media segment fetches.
     */
    fun createStreamingClient(isDebug: Boolean = false): OkHttpClient {
        val dispatcher = Dispatcher().apply {
            maxRequests = 64
            maxRequestsPerHost = 12
        }
        return OkHttpClient.Builder()
            .dispatcher(dispatcher)
            .connectionPool(ConnectionPool(10, 5, TimeUnit.MINUTES))
            .connectTimeout(10, TimeUnit.SECONDS)
            .readTimeout(25, TimeUnit.SECONDS)
            .writeTimeout(15, TimeUnit.SECONDS)
            .pingInterval(30, TimeUnit.SECONDS)
            .retryOnConnectionFailure(true)
            .followRedirects(true)
            .followSslRedirects(true)
            .addInterceptor(headerInterceptor(isDebug))
            .build()
    }

    /**
     * Lightweight image loader client so poster preloads stay capped and never saturate slow Wi-Fi
     * sockets needed by active video playback.
     */
    fun createImageClient(isDebug: Boolean = false): OkHttpClient {
        val dispatcher = Dispatcher().apply {
            maxRequests = 8
            maxRequestsPerHost = 4
        }
        return OkHttpClient.Builder()
            .dispatcher(dispatcher)
            .connectionPool(ConnectionPool(4, 2, TimeUnit.MINUTES))
            .connectTimeout(10, TimeUnit.SECONDS)
            .readTimeout(15, TimeUnit.SECONDS)
            .retryOnConnectionFailure(true)
            .followRedirects(true)
            .followSslRedirects(true)
            .addInterceptor(headerInterceptor(isDebug))
            .build()
    }

    private fun headerInterceptor(isDebug: Boolean): Interceptor = Interceptor { chain ->
        val request = chain.request().newBuilder()
            .header("User-Agent", "BusMovieAndroid/1.0 (ExoPlayer/Media3)")
            .header("Accept", "application/json, */*")
            .build()
        if (isDebug) {
            Log.d(TAG, "${request.method} ${UrlSanitizer.sanitize(request.url.toString())}")
        }
        chain.proceed(request)
    }
}
