package ir.chameh.app.data.remote

import ir.chameh.app.data.remote.GanjoorMappers.toCategoryTree
import ir.chameh.app.data.remote.GanjoorMappers.toPoemDetail
import ir.chameh.app.data.remote.GanjoorMappers.toPoetDetail
import ir.chameh.app.domain.model.RemoteCategoryTree
import ir.chameh.app.domain.model.RemoteError
import ir.chameh.app.domain.model.RemotePoemDetail
import ir.chameh.app.domain.model.RemotePoetDetail
import ir.chameh.app.domain.model.RemotePoetSummary
import ir.chameh.app.domain.repository.GanjoorRepository
import kotlinx.coroutines.CancellationException

/**
 * Remote repository implementation translating validated DTO payloads into domain models.
 */
class GanjoorRepositoryImpl(
  private val remoteDataSource: GanjoorRemoteDataSource,
) : GanjoorRepository {

  override suspend fun fetchPoets(): Result<List<RemotePoetSummary>> =
    remoteDataSource.getPoets().mapCatchingSafe { dtos ->
      GanjoorMappers.mapPoetsList(dtos)
    }

  override suspend fun fetchPoetDetail(ganjoorPoetId: Int): Result<RemotePoetDetail> =
    remoteDataSource.getPoetById(ganjoorPoetId).mapCatchingSafe { dto ->
      dto.toPoetDetail()
    }

  override suspend fun fetchCategory(
    ganjoorCatId: Int,
    includePoems: Boolean,
  ): Result<RemoteCategoryTree> =
    remoteDataSource.getCategoryById(ganjoorCatId, includePoems = includePoems).mapCatchingSafe { dto ->
      dto.toCategoryTree()
    }

  override suspend fun fetchPoem(ganjoorPoemId: Int): Result<RemotePoemDetail> =
    remoteDataSource.getPoemById(ganjoorPoemId).mapCatchingSafe { dto ->
      dto.toPoemDetail()
    }

  private inline fun <T, R> Result<T>.mapCatchingSafe(transform: (T) -> R): Result<R> {
    return fold(
      onSuccess = { value ->
        try {
          Result.success(transform(value))
        } catch (cancellation: CancellationException) {
          throw cancellation
        } catch (remote: RemoteError) {
          Result.failure(remote)
        } catch (throwable: Throwable) {
          Result.failure(RemoteError.MalformedPayload(cause = throwable))
        }
      },
      onFailure = { error -> Result.failure(error) },
    )
  }
}
