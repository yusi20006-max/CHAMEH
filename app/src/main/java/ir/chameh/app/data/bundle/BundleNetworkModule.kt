package ir.chameh.app.data.bundle

import com.squareup.moshi.Moshi
import ir.chameh.app.BuildConfig
import ir.chameh.app.data.remote.GanjoorNetworkModule
import java.util.concurrent.TimeUnit
import okhttp3.OkHttpClient

/**
 * Factory for the bundle data source (issue #79, phase 1).
 *
 * The feature ships **disabled by default**: [BuildConfig.CHAMEH_BUNDLE_DATA_ENABLED] is false
 * until the `chameh-data` release exists, its manifest/SHA-256 are verified, bookmark
 * preservation is proven against real data, and the owner approves activation. While disabled,
 * [provideBundleDataSource] returns null and downloads use the Ganjoor API exactly as before.
 * The catalog also stays on the API in this phase because the current manifest has no
 * collection list.
 */
object BundleNetworkModule {

  private const val CONNECT_TIMEOUT_SEC = 15L
  private const val READ_TIMEOUT_SEC = 60L
  private const val WRITE_TIMEOUT_SEC = 15L

  // Generous whole-call cap for multi-megabyte poet bundles; the 45s API call timeout would
  // abort large bundle downloads on slow links.
  private const val CALL_TIMEOUT_SEC = 600L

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
      // GitHub release downloads redirect https -> https, which stays allowed; an https -> http
      // downgrade redirect is refused.
      .followSslRedirects(false)
      .addInterceptor { chain ->
        val request =
          chain
            .request()
            .newBuilder()
            .header("Accept", "application/json, application/gzip")
            .header("User-Agent", "Chameh-Android/${BuildConfig.VERSION_NAME}")
            .build()
        chain.proceed(request)
      }
      .build()

  /** Production entry point: null while the feature flag is off (the default). */
  fun provideBundleDataSource(): BundleDataSource? {
    if (!BuildConfig.CHAMEH_BUNDLE_DATA_ENABLED) {
      return null
    }
    return createBundleDataSource(baseUrl = BuildConfig.CHAMEH_BUNDLE_BASE_URL)
  }

  fun createBundleDataSource(
    baseUrl: String = BuildConfig.CHAMEH_BUNDLE_BASE_URL,
    okHttpClient: OkHttpClient = createOkHttpClient(),
    moshi: Moshi = GanjoorNetworkModule.createMoshi(),
  ): BundleDataSource {
    require(baseUrl.startsWith("https://")) {
      "Production bundle base URL must enforce HTTPS."
    }
    return createBundleDataSourceInternal(
      baseUrl = baseUrl,
      okHttpClient = okHttpClient,
      moshi = moshi,
    )
  }

  /** Test-only entry point allowing a local MockWebServer base URL. */
  internal fun createBundleDataSourceInternal(
    baseUrl: String,
    okHttpClient: OkHttpClient = createOkHttpClient(),
    moshi: Moshi = GanjoorNetworkModule.createMoshi(),
    maxAttempts: Int = 2,
    retryDelayMillis: Long = 1_000L,
  ): BundleDataSource =
    OkHttpBundleDataSource(
      client = okHttpClient,
      baseUrl = baseUrl,
      moshi = moshi,
      maxAttempts = maxAttempts,
      retryDelayMillis = retryDelayMillis,
    )
}
