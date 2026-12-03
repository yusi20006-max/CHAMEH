package ir.chameh.app.data.remote

import com.squareup.moshi.JsonDataException
import com.squareup.moshi.JsonEncodingException
import ir.chameh.app.domain.model.RemoteError
import java.io.EOFException
import java.io.IOException
import java.net.ConnectException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import javax.net.ssl.SSLException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import retrofit2.HttpException

fun interface NetworkConnectivityChecker {
  fun isNetworkAvailable(): Boolean
}

/**
 * Executes network calls against [GanjoorApi] on a background dispatcher and maps transport,
 * HTTP, timeout, and JSON serialization errors into typed [RemoteError] failures.
 */
class GanjoorRemoteDataSource(
  private val api: GanjoorApi,
  private val connectivityChecker: NetworkConnectivityChecker = NetworkConnectivityChecker { true },
  private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
) {

  suspend fun getPoets(): Result<List<GanjoorPoetDto>> =
    executeSafe {
      api.getPoets()
    }

  suspend fun getPoetById(id: Int): Result<GanjoorPoetCompleteDto> {
    if (id <= 0) {
      return Result.failure(RemoteError.MalformedPayload("شناسهٔ شاعر معتبر نیست."))
    }
    return executeSafe {
      api.getPoetById(id = id, catPoems = false)
    }
  }

  suspend fun getCategoryById(id: Int, includePoems: Boolean = true): Result<GanjoorCatResponseDto> {
    if (id <= 0) {
      return Result.failure(RemoteError.MalformedPayload("شناسهٔ مجموعه معتبر نیست."))
    }
    return executeSafe {
      api.getCategoryById(id = id, poems = includePoems)
    }
  }

  suspend fun getPoemById(id: Int): Result<GanjoorPoemCompleteDto> {
    if (id <= 0) {
      return Result.failure(RemoteError.MalformedPayload("شناسهٔ شعر معتبر نیست."))
    }
    return executeSafe {
      api.getPoemById(id = id)
    }
  }

  private suspend fun <T> executeSafe(block: suspend () -> T): Result<T> {
    if (!connectivityChecker.isNetworkAvailable()) {
      return Result.failure(RemoteError.Offline())
    }
    return withContext(ioDispatcher) {
      try {
        Result.success(block())
      } catch (cancellation: CancellationException) {
        throw cancellation
      } catch (http: HttpException) {
        val code = http.code()
        val msg =
          when (code) {
            404 -> "مورد درخواست‌شده در گنجور پیدا نشد (کد ۴۰۴)."
            429 -> "تعداد درخواست‌ها زیاد است؛ کمی بعد دوباره تلاش کنید (کد ۴۲۹)."
            in 500..599 -> "سرور گنجور موقتاً در دسترس نیست (کد $code)."
            else -> "خطای سرور گنجور (کد $code)."
          }
        Result.failure(RemoteError.HttpError(code = code, message = msg, cause = http))
      } catch (timeout: SocketTimeoutException) {
        Result.failure(RemoteError.Timeout(cause = timeout))
      } catch (offline: UnknownHostException) {
        Result.failure(RemoteError.Offline(cause = offline))
      } catch (connect: ConnectException) {
        Result.failure(RemoteError.Offline(cause = connect))
      } catch (ssl: SSLException) {
        Result.failure(RemoteError.Unexpected("برقراری اتصال امن HTTPS با گنجور ناموفق بود.", ssl))
      } catch (jsonData: JsonDataException) {
        Result.failure(RemoteError.MalformedPayload(cause = jsonData))
      } catch (jsonEncoding: JsonEncodingException) {
        Result.failure(RemoteError.MalformedPayload(cause = jsonEncoding))
      } catch (eof: EOFException) {
        Result.failure(RemoteError.MalformedPayload("پاسخ سرور گنجور ناقص دریافت شد.", eof))
      } catch (io: IOException) {
        Result.failure(RemoteError.Offline("خطا در ارتباط شبکه با گنجور.", io))
      } catch (remote: RemoteError) {
        Result.failure(remote)
      } catch (unexpected: Throwable) {
        Result.failure(RemoteError.Unexpected(cause = unexpected))
      }
    }
  }
}
