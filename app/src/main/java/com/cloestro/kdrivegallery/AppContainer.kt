package com.cloestro.kdrivegallery

import android.content.Context
import androidx.room.Room
import coil3.ImageLoader
import coil3.network.okhttp.OkHttpNetworkFetcherFactory
import com.cloestro.kdrivegallery.data.api.KDriveApi
import com.cloestro.kdrivegallery.data.api.RateLimitInterceptor
import com.cloestro.kdrivegallery.data.auth.AuthRepository
import com.cloestro.kdrivegallery.data.db.AppDatabase
import com.cloestro.kdrivegallery.data.metadata.PhotoMetadataRepository
import com.cloestro.kdrivegallery.data.repository.AlbumRepository
import com.cloestro.kdrivegallery.data.repository.MediaRepository
import com.jakewharton.retrofit2.converter.kotlinx.serialization.asConverterFactory
import kotlinx.serialization.json.Json
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.logging.HttpLoggingInterceptor
import retrofit2.Retrofit

class AppContainer(context: Context) {
    private val appContext = context.applicationContext

    val authRepository = AuthRepository(appContext)

    private val json = Json {
        ignoreUnknownKeys = true
        coerceInputValues = true
        explicitNulls = false
    }

    private val logging = HttpLoggingInterceptor().apply {
        level = HttpLoggingInterceptor.Level.BASIC
    }

    val okHttpClient: OkHttpClient = OkHttpClient.Builder()
        .addInterceptor { chain ->
            val request = chain.request()
            val token = authRepository.accessToken()
            val isKDriveHost = request.url.host.endsWith("infomaniak.com")
            if (token.isNullOrBlank() || !isKDriveHost || request.header("Authorization") != null) {
                chain.proceed(request)
            } else {
                chain.proceed(
                    request.newBuilder()
                        .header("Authorization", "Bearer $token")
                        .build(),
                )
            }
        }
        .addInterceptor(RateLimitInterceptor())
        .addInterceptor(logging)
        .build()

    val api: KDriveApi = Retrofit.Builder()
        .baseUrl(KDriveApi.BASE_URL)
        .client(okHttpClient)
        .addConverterFactory(json.asConverterFactory("application/json".toMediaType()))
        .build()
        .create(KDriveApi::class.java)

    val db: AppDatabase = Room.databaseBuilder(appContext, AppDatabase::class.java, "kdrive-gallery.db")
        .fallbackToDestructiveMigration()
        .build()

    val mediaRepository = MediaRepository(api = api, mediaDao = db.mediaDao(), authRepository = authRepository, okHttpClient = okHttpClient)

    val albumRepository = AlbumRepository(albumDao = db.albumDao(), mediaDao = db.mediaDao())

    val metadataRepository = PhotoMetadataRepository(appContext, okHttpClient)

    val imageLoader: ImageLoader = ImageLoader.Builder(appContext)
        .components {
            add(OkHttpNetworkFetcherFactory(callFactory = { okHttpClient }))
        }
        .build()
}
