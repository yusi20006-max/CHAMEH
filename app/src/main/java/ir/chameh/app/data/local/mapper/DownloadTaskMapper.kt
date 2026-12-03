package ir.chameh.app.data.local.mapper

import ir.chameh.app.data.local.entity.DownloadTaskEntity
import ir.chameh.app.domain.model.DownloadCollectionSelection
import ir.chameh.app.domain.model.DownloadScope
import ir.chameh.app.domain.model.DownloadStatus
import ir.chameh.app.domain.model.DownloadTask
import org.json.JSONArray
import org.json.JSONObject

internal fun DownloadTaskEntity.toDomain(): DownloadTask {
  val selections = decodeCollectionSelections(selectedCollectionsJson)
  return DownloadTask(
    id = id,
    sourceType = sourceType,
    ganjoorPoetId = ganjoorPoetId,
    poetName = poetName,
    scope = parseScope(scope),
    selectedCollectionsLabel = selectedCollectionsLabel,
    selectedCollectionIds = selections.map { it.ganjoorCatId },
    totalAvailableCollections = totalAvailableCollections,
    status = parseStatus(status),
    processedCollections = processedCollections,
    totalCollections = totalCollections,
    processedPoems = processedPoems,
    totalPoems = totalPoems,
    processedVerses = processedVerses,
    payloadBytes = payloadBytes,
    errorMessage = errorMessage,
    localPoetId = localPoetId,
    createdAt = createdAt,
    updatedAt = updatedAt,
    completedAt = completedAt,
  )
}

internal fun encodeCollectionSelections(selections: List<DownloadCollectionSelection>): String {
  val array = JSONArray()
  selections.forEach { selection ->
    array.put(
      JSONObject().apply {
        put("id", selection.ganjoorCatId)
        put("title", selection.title)
        put("slug", selection.urlSlug)
        put("root", selection.isDirectRootPoems)
      },
    )
  }
  return array.toString()
}

internal fun decodeCollectionSelections(json: String): List<DownloadCollectionSelection> {
  val trimmed = json.trim()
  if (trimmed.isEmpty()) return emptyList()
  return try {
    val array = JSONArray(trimmed)
    buildList(array.length()) {
      for (index in 0 until array.length()) {
        val obj = array.optJSONObject(index) ?: continue
        val catId = obj.optInt("id", -1)
        val title = obj.optString("title", "")
        val slug = obj.optString("slug", "")
        val isRoot = obj.optBoolean("root", false)
        if (catId > 0 && title.isNotBlank() && slug.isNotBlank()) {
          add(
            DownloadCollectionSelection(
              ganjoorCatId = catId,
              title = title,
              urlSlug = slug,
              isDirectRootPoems = isRoot,
            ),
          )
        }
      }
    }
  } catch (_: Exception) {
    emptyList()
  }
}

private fun parseScope(raw: String): DownloadScope =
  DownloadScope.entries.firstOrNull { it.name == raw } ?: DownloadScope.SELECTED_COLLECTIONS

private fun parseStatus(raw: String): DownloadStatus =
  DownloadStatus.entries.firstOrNull { it.name == raw } ?: DownloadStatus.FAILED
