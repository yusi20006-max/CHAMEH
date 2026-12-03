package ir.chameh.app.domain.repository

import ir.chameh.app.domain.model.RemoteCategoryTree
import ir.chameh.app.domain.model.RemotePoemDetail
import ir.chameh.app.domain.model.RemotePoetDetail
import ir.chameh.app.domain.model.RemotePoetSummary

/**
 * Remote poetry catalog and content source contract independent of UI and Room persistence.
 */
interface GanjoorRepository {

  suspend fun fetchPoets(): Result<List<RemotePoetSummary>>

  suspend fun fetchPoetDetail(ganjoorPoetId: Int): Result<RemotePoetDetail>

  suspend fun fetchCategory(ganjoorCatId: Int, includePoems: Boolean = true): Result<RemoteCategoryTree>

  suspend fun fetchPoem(ganjoorPoemId: Int): Result<RemotePoemDetail>
}
