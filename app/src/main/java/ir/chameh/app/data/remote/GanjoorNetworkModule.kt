package ir.chameh.app.data.remote

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import ir.chameh.app.BuildConfig
import ir.chameh.app.domain.model.GanjoorSourceMetadata
import ir.chameh.app.domain.repository.GanjoorRepository
import java.util.concurrent.TimeUnit
import okhttp3.OkHttpClient
import retrofit2.Retrofit
import retrofit2.converter.moshi.MoshiConverterFactory

/**
 * Lightweight network factory configuring HTTPS-only Retrofit/OkHttp/Moshi clients
 * for the public Ganjoor API with strict timeouts and zero PII headers.
 */
object GanjoorNetworkModule {

  private const val CONNECT_TIMEOUT_SEC = 15L
  private const val READ_TIMEOUT_SEC = 30L
  private const val WRITE_TIMEOUT_SEC = 15L
  private const val CALL_TIMEOUT_SEC = 45L

  fun createMoshi(): Moshi =
    Moshi.Builder()
      .addLast(KotlinJsonAdapterFactory())
      .build()

  fun createOkHttpClient(
    connectTimeoutSeconds: Long = CONNECT_TIMEOUT_SEC,
    readTimeoutSeconds: Long = READ_TIMEOUT_SEC,
    writeTimeoutSeconds: Long = WRITE_TIMEOUT_SEC,
    callTimeoutSeconds: Long = CALL_TIMEOUT_SEC,
  ): OkHttpClient =
    OkHttpClient.Builder()
      .connectTimeout(connectTimeoutSeconds, TimeUnit.SECONDS)
      .readTimeout(readTimeoutSeconds, TimeUnit.SECONDS)
      .writeTimeout(writeTimeoutSeconds, TimeUnit.SECONDS)
      .callTimeout(callTimeoutSeconds, TimeUnit.SECONDS)
      .addInterceptor { chain ->
        val request =
          chain
            .request()
            .newBuilder()
            .header("Accept", "application/json")
            .header("User-Agent", "Chameh-Android/${BuildConfig.VERSION_NAME}")
            .build()
        chain.proceed(request)
      }
      .build()

  fun createGanjoorApi(
    baseUrl: String = GanjoorSourceMetadata.BASE_URL,
    okHttpClient: OkHttpClient = createOkHttpClient(),
    moshi: Moshi = createMoshi(),
  ): GanjoorApi {
    require(baseUrl.startsWith("https://")) {
      "Production Ganjoor base URL must enforce HTTPS."
    }
    return createApiInternal(
      baseUrl = baseUrl,
      okHttpClient = okHttpClient,
      moshi = moshi,
    )
  }

  internal fun createApiInternal(
    baseUrl: String,
    okHttpClient: OkHttpClient = createOkHttpClient(),
    moshi: Moshi = createMoshi(),
  ): GanjoorApi =
    Retrofit.Builder()
      .baseUrl(baseUrl)
      .client(okHttpClient)
      .addConverterFactory(MoshiConverterFactory.create(moshi))
      .build()
      .create(GanjoorApi::class.java)

  fun provideConnectivityChecker(context: Context): NetworkConnectivityChecker {
    val appContext = context.applicationContext
    return NetworkConnectivityChecker {
      val manager =
        appContext.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
          ?: return@NetworkConnectivityChecker true
      val network = manager.activeNetwork ?: return@NetworkConnectivityChecker false
      val capabilities =
        manager.getNetworkCapabilities(network) ?: return@NetworkConnectivityChecker false
      capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
    }
  }

  fun provideGanjoorRepository(context: Context): GanjoorRepository {
    val api = createGanjoorApi()
    val dataSource =
      GanjoorRemoteDataSource(
        api = api,
        connectivityChecker = provideConnectivityChecker(context),
      )
    return GanjoorRepositoryImpl(remoteDataSource = dataSource)
  }
}
