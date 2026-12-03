package ir.chameh.app.data.remote

import retrofit2.http.GET
import retrofit2.http.Path
import retrofit2.http.Query

/**
 * Retrofit contract for the official public Ganjoor REST API (`https://api.ganjoor.net`).
 */
interface GanjoorApi {

  @GET("api/ganjoor/poets")
  suspend fun getPoets(): List<GanjoorPoetDto>

  @GET("api/ganjoor/poet/{id}")
  suspend fun getPoetById(
    @Path("id") id: Int,
    @Query("catPoems") catPoems: Boolean = false,
  ): GanjoorPoetCompleteDto

  @GET("api/ganjoor/cat/{id}")
  suspend fun getCategoryById(
    @Path("id") id: Int,
    @Query("poems") poems: Boolean = true,
  ): GanjoorCatResponseDto

  @GET("api/ganjoor/poem/{id}")
  suspend fun getPoemById(
    @Path("id") id: Int,
  ): GanjoorPoemCompleteDto
}
