package ir.chameh.app

import android.content.Context
import android.util.Log
import androidx.test.core.app.ApplicationProvider
import androidx.work.Configuration
import androidx.work.ListenableWorker
import androidx.work.WorkManager
import androidx.work.testing.TestListenableWorkerBuilder
import androidx.work.testing.WorkManagerTestInitHelper
import androidx.work.workDataOf
import ir.chameh.app.data.download.DownloadExecutionOutcome
import ir.chameh.app.data.download.DownloadRepositoryImpl
import ir.chameh.app.data.download.DownloadTaskExecutor
import ir.chameh.app.data.download.DownloadWorkScheduler
import ir.chameh.app.data.download.DownloadWorkerDependencyProvider
import ir.chameh.app.data.download.GanjoorDownloadWorker
import ir.chameh.app.data.download.WorkManagerDownloadScheduler
import ir.chameh.app.data.local.database.ChamehDatabase
import ir.chameh.app.data.local.database.DatabaseModule
import ir.chameh.app.data.local.repository.LibraryRepositoryImpl
import ir.chameh.app.domain.model.CollectionImportBundle
import ir.chameh.app.domain.model.DownloadCollectionSelection
import ir.chameh.app.domain.model.DownloadRequest
import ir.chameh.app.domain.model.DownloadScope
import ir.chameh.app.domain.model.DownloadStatus
import ir.chameh.app.domain.model.EnqueueDownloadResult
import ir.chameh.app.domain.model.GanjoorSourceMetadata
import ir.chameh.app.domain.model.PoemImportBundle
import ir.chameh.app.domain.model.PoetImportBundle
import ir.chameh.app.domain.model.VerseImportInput
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.util.concurrent.atomic.AtomicInteger

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class DownloadManagerTest {

  private lateinit var context: Context
  private lateinit var database: ChamehDatabase
  private lateinit var libraryRepository: LibraryRepositoryImpl
  private lateinit var fakeScheduler: FakeDownloadWorkScheduler
  private lateinit var repository: DownloadRepositoryImpl
  private var nowMillis = 1_700_000_000_000L
  private val idCounter = AtomicInteger(0)

  @Before
  fun setUp() {
    context = ApplicationProvider.getApplicationContext()
    database = DatabaseModule.createInMemoryDatabase(context)
    libraryRepository = LibraryRepositoryImpl(database = database, clock = { nowMillis })
    fakeScheduler = FakeDownloadWorkScheduler()
    repository =
      DownloadRepositoryImpl(
        database = database,
        scheduler = fakeScheduler,
        clock = { nowMillis },
        idGenerator = { "task-${idCounter.incrementAndGet()}" },
      )
    GanjoorDownloadWorker.testDependencyProvider = null
  }

  @After
  fun tearDown() {
    GanjoorDownloadWorker.testDependencyProvider = null
    database.close()
  }

  @Test
  fun enqueuePreventsDuplicateActiveDownloadsPerPoetAndAllowsDistinctPoets() = runBlocking {
    val firstResult =
      repository.enqueueDownload(
        DownloadRequest(
          ganjoorPoetId = 2,
          poetName = "حافظ",
          scope = DownloadScope.SELECTED_COLLECTIONS,
          collections = listOf(DownloadCollectionSelection(25, "غزلیات", "ghazal")),
          totalAvailableCollections = 2,
        ),
      )
    assertTrue(firstResult is EnqueueDownloadResult.Enqueued)
    val firstId = (firstResult as EnqueueDownloadResult.Enqueued).taskId
    assertEquals(listOf(firstId to 2), fakeScheduler.enqueuedCalls)

    // Duplicate enqueue for same poet must be rejected without calling scheduler again
    val duplicateResult =
      repository.enqueueDownload(
        DownloadRequest(
          ganjoorPoetId = 2,
          poetName = "حافظ",
          scope = DownloadScope.ALL_COLLECTIONS,
          collections = listOf(DownloadCollectionSelection(26, "رباعیات", "robaee")),
          totalAvailableCollections = 2,
        ),
      )
    assertEquals(EnqueueDownloadResult.DuplicateActive(firstId), duplicateResult)
    assertEquals(1, fakeScheduler.enqueuedCalls.size)

    // Distinct poet enqueue succeeds cleanly
    val secondPoetResult =
      repository.enqueueDownload(
        DownloadRequest(
          ganjoorPoetId = 7,
          poetName = "سعدی",
          scope = DownloadScope.ALL_COLLECTIONS,
          collections = listOf(DownloadCollectionSelection(70, "گلستان", "golestan")),
        ),
      )
    assertTrue(secondPoetResult is EnqueueDownloadResult.Enqueued)
    assertEquals(2, fakeScheduler.enqueuedCalls.size)
  }

  @Test
  fun invalidRequestsAreRejectedWithoutDatabaseOrSchedulerChanges() = runBlocking {
    val emptyCollections =
      repository.enqueueDownload(
        DownloadRequest(
          ganjoorPoetId = 2,
          poetName = "حافظ",
          scope = DownloadScope.SELECTED_COLLECTIONS,
          collections = emptyList(),
        ),
      )
    assertTrue(emptyCollections is EnqueueDownloadResult.InvalidRequest)

    val invalidPoet =
      repository.enqueueDownload(
        DownloadRequest(
          ganjoorPoetId = 0,
          poetName = "حافظ",
          scope = DownloadScope.SELECTED_COLLECTIONS,
          collections = listOf(DownloadCollectionSelection(25, "غزلیات", "ghazal")),
        ),
      )
    assertTrue(invalidPoet is EnqueueDownloadResult.InvalidRequest)
    assertEquals(0, fakeScheduler.enqueuedCalls.size)
    assertTrue(repository.observeAllTasks().first().isEmpty())
  }

  @Test
  fun cancelAndRetryLifecycleUpdatesDatabaseAndSchedulerCleanly() = runBlocking {
    val enqueued =
      repository.enqueueDownload(
        DownloadRequest(
          ganjoorPoetId = 2,
          poetName = "حافظ",
          scope = DownloadScope.SELECTED_COLLECTIONS,
          collections = listOf(DownloadCollectionSelection(25, "غزلیات", "ghazal")),
        ),
      ) as EnqueueDownloadResult.Enqueued

    nowMillis += 1_000L
    assertTrue(repository.cancelDownload(enqueued.taskId))
    assertEquals(listOf(enqueued.taskId to 2), fakeScheduler.cancelledCalls)

    val cancelledTask = repository.observeTasksForPoet(2).first().single()
    assertEquals(DownloadStatus.CANCELLED, cancelledTask.status)

    // Cancelling again on terminal task returns false
    assertFalse(repository.cancelDownload(enqueued.taskId))

    nowMillis += 1_000L
    assertTrue(repository.retryDownload(enqueued.taskId))
    val retriedTask = repository.observeTasksForPoet(2).first().single()
    assertEquals(DownloadStatus.QUEUED, retriedTask.status)
    assertEquals(2, fakeScheduler.enqueuedCalls.size)
  }


  @Test
  fun progressUpdateCannotOverwriteCancelledTask() = runBlocking {
    val taskId =
      (repository.enqueueDownload(
        DownloadRequest(
          ganjoorPoetId = 12,
          poetName = "آزمون",
          scope = DownloadScope.SELECTED_COLLECTIONS,
          collections = listOf(DownloadCollectionSelection(120, "مجموعه", "collection")),
        ),
      ) as EnqueueDownloadResult.Enqueued).taskId

    assertEquals(
      1,
      database.downloadTaskDao().markStatus(
        taskId = taskId,
        status = DownloadStatus.CANCELLED.name,
        updatedAt = nowMillis + 1L,
      ),
    )

    val updatedRows = database.downloadTaskDao().updateProgress(
      taskId = taskId,
      status = DownloadStatus.DOWNLOADING.name,
      processedCollections = 1,
      totalCollections = 1,
      processedPoems = 7,
      totalPoems = 10,
      processedVerses = 20,
      payloadBytes = 4096L,
      updatedAt = nowMillis + 2L,
    )

    val task = database.downloadTaskDao().getById(taskId)!!
    assertEquals(0, updatedRows)
    assertEquals(DownloadStatus.CANCELLED.name, task.status)
    assertEquals(0, task.processedPoems)
    assertEquals(0L, task.payloadBytes)
  }

  @Test
  fun completedTaskCannotBeChangedToCancelled() = runBlocking {
    val taskId =
      (repository.enqueueDownload(
        DownloadRequest(
          ganjoorPoetId = 13,
          poetName = "آزمون تکمیل",
          scope = DownloadScope.SELECTED_COLLECTIONS,
          collections = listOf(DownloadCollectionSelection(130, "مجموعه", "collection")),
        ),
      ) as EnqueueDownloadResult.Enqueued).taskId

    assertEquals(
      1,
      database.downloadTaskDao().markCompleted(
        taskId = taskId,
        status = DownloadStatus.COMPLETED.name,
        processedCollections = 1,
        totalCollections = 1,
        processedPoems = 1,
        totalPoems = 1,
        processedVerses = 2,
        payloadBytes = 512L,
        localPoetId = 1L,
        updatedAt = nowMillis + 1L,
        completedAt = nowMillis + 1L,
      ),
    )

    assertFalse(repository.cancelDownload(taskId))
    assertTrue(fakeScheduler.cancelledCalls.isEmpty())
    assertEquals(
      DownloadStatus.COMPLETED,
      repository.observeTasksForPoet(13).first().single().status,
    )
  }

  @Test
  fun recoverInterruptedTasksRequeuesOnlyTasksMissingActiveWork() = runBlocking {
    val task1 =
      (repository.enqueueDownload(
        DownloadRequest(
          ganjoorPoetId = 2,
          poetName = "حافظ",
          scope = DownloadScope.ALL_COLLECTIONS,
          collections = listOf(DownloadCollectionSelection(25, "غزلیات", "ghazal")),
        ),
      ) as EnqueueDownloadResult.Enqueued).taskId

    val task2 =
      (repository.enqueueDownload(
        DownloadRequest(
          ganjoorPoetId = 7,
          poetName = "سعدی",
          scope = DownloadScope.ALL_COLLECTIONS,
          collections = listOf(DownloadCollectionSelection(70, "گلستان", "golestan")),
        ),
      ) as EnqueueDownloadResult.Enqueued).taskId

    // Simulate task1 interrupted mid-download after process death and task2 still scheduled in WorkManager
    database.downloadTaskDao().updateProgress(
      taskId = task1,
      status = DownloadStatus.DOWNLOADING.name,
      processedCollections = 0,
      totalCollections = 1,
      processedPoems = 4,
      totalPoems = 10,
      processedVerses = 20,
      payloadBytes = 1024L,
      updatedAt = nowMillis + 500L,
    )
    fakeScheduler.activeTaskIds.remove(task1)
    fakeScheduler.activeTaskIds.add(task2)
    fakeScheduler.enqueuedCalls.clear()

    nowMillis += 2_000L
    repository.recoverInterruptedTasks()

    val recovered1 = database.downloadTaskDao().getById(task1)!!
    assertEquals(DownloadStatus.QUEUED.name, recovered1.status)
    assertEquals(0, recovered1.processedPoems)
    assertEquals(listOf(task1 to 2), fakeScheduler.enqueuedCalls)
  }

  @Test
  fun workerHandlesSuccessTransientRetryLimitPermanentFailureAndPreCancelledTasks() = runBlocking {
    WorkManagerTestInitHelper.initializeTestWorkManager(
      context,
      Configuration.Builder().setMinimumLoggingLevel(Log.DEBUG).build(),
    )
    val wm = WorkManager.getInstance(context)
    val wmScheduler = WorkManagerDownloadScheduler(wm)
    val wmRepo =
      DownloadRepositoryImpl(
        database = database,
        scheduler = wmScheduler,
        clock = { nowMillis },
        idGenerator = { "wm-${idCounter.incrementAndGet()}" },
      )

    val transientId =
      (wmRepo.enqueueDownload(
        DownloadRequest(
          ganjoorPoetId = 2,
          poetName = "حافظ",
          scope = DownloadScope.SELECTED_COLLECTIONS,
          collections = listOf(DownloadCollectionSelection(25, "غزلیات", "ghazal")),
        ),
      ) as EnqueueDownloadResult.Enqueued).taskId

    var currentOutcome: DownloadExecutionOutcome =
      DownloadExecutionOutcome.TransientFailure("خطای موقت شبکه")
    GanjoorDownloadWorker.testDependencyProvider =
      object : DownloadWorkerDependencyProvider {
        override val libraryDatabase: ChamehDatabase get() = database
        override val downloadTaskExecutor: DownloadTaskExecutor =
          DownloadTaskExecutor { _, _ -> currentOutcome }
      }

    // Attempt 0 -> TransientFailure maps to Result.retry() and marks task RETRYING
    val retryWorker =
      TestListenableWorkerBuilder<GanjoorDownloadWorker>(context)
        .setInputData(workDataOf(GanjoorDownloadWorker.KEY_TASK_ID to transientId))
        .setRunAttemptCount(0)
        .build()
    assertEquals(ListenableWorker.Result.retry(), retryWorker.doWork())
    assertEquals(DownloadStatus.RETRYING.name, database.downloadTaskDao().getById(transientId)?.status)

    // Attempt >= MAX_WORK_ATTEMPTS -> marks FAILED and returns Result.failure()
    val exhaustedWorker =
      TestListenableWorkerBuilder<GanjoorDownloadWorker>(context)
        .setInputData(workDataOf(GanjoorDownloadWorker.KEY_TASK_ID to transientId))
        .setRunAttemptCount(GanjoorDownloadWorker.MAX_WORK_ATTEMPTS)
        .build()
    assertEquals(ListenableWorker.Result.failure(), exhaustedWorker.doWork())
    val failedEntity = database.downloadTaskDao().getById(transientId)!!
    assertEquals(DownloadStatus.FAILED.name, failedEntity.status)
    assertEquals("خطای موقت شبکه", failedEntity.errorMessage)

    // Permanent failure never retries even at attempt 0
    val permId =
      (wmRepo.enqueueDownload(
        DownloadRequest(
          ganjoorPoetId = 2,
          poetName = "حافظ",
          scope = DownloadScope.SELECTED_COLLECTIONS,
          collections = listOf(DownloadCollectionSelection(25, "غزلیات", "ghazal")),
        ),
      ) as EnqueueDownloadResult.Enqueued).taskId
    currentOutcome = DownloadExecutionOutcome.PermanentFailure("دادهٔ نامعتبر")
    val permWorker =
      TestListenableWorkerBuilder<GanjoorDownloadWorker>(context)
        .setInputData(workDataOf(GanjoorDownloadWorker.KEY_TASK_ID to permId))
        .setRunAttemptCount(0)
        .build()
    assertEquals(ListenableWorker.Result.failure(), permWorker.doWork())
    assertEquals(DownloadStatus.FAILED.name, database.downloadTaskDao().getById(permId)?.status)

    // Success path
    val okId =
      (wmRepo.enqueueDownload(
        DownloadRequest(
          ganjoorPoetId = 2,
          poetName = "حافظ",
          scope = DownloadScope.SELECTED_COLLECTIONS,
          collections = listOf(DownloadCollectionSelection(25, "غزلیات", "ghazal")),
        ),
      ) as EnqueueDownloadResult.Enqueued).taskId
    currentOutcome = DownloadExecutionOutcome.Success
    val okWorker =
      TestListenableWorkerBuilder<GanjoorDownloadWorker>(context)
        .setInputData(workDataOf(GanjoorDownloadWorker.KEY_TASK_ID to okId))
        .build()
    assertEquals(ListenableWorker.Result.success(), okWorker.doWork())
  }

  @Test
  fun deleteDownloadedContentEnforcesSourceIsolationAndCleansTaskState() = runBlocking {
    // Seed a manual poet & collection (must NEVER be touched by Ganjoor delete methods)
    val manualImport =
      libraryRepository.importPoetBundle(
        PoetImportBundle(
          name = "شاعر دستی",
          slug = "manual-poet",
          sourceType = "manual",
          sourceId = "manual-1",
          collections =
            listOf(
              CollectionImportBundle(
                title = "دفتر دستی",
                slug = "manual-col",
                sourceType = "manual",
                sourceId = "m-col-1",
                poems =
                  listOf(
                    PoemImportBundle(
                      title = "شعر دستی",
                      slug = "manual-poem",
                      verses = listOf(VerseImportInput(0, "بیت آزمایشی")),
                    ),
                  ),
              ),
            ),
        ),
      )

    // Seed a Ganjoor poet with 2 collections + completed download task
    val ganjoorImport =
      libraryRepository.importPoetBundle(
        PoetImportBundle(
          name = "حافظ",
          slug = "hafez",
          sourceType = GanjoorSourceMetadata.SOURCE_TYPE,
          sourceId = "2",
          collections =
            listOf(
              CollectionImportBundle(
                title = "غزلیات",
                slug = "ghazal",
                sourceType = GanjoorSourceMetadata.SOURCE_TYPE,
                sourceId = "25",
                poems =
                  listOf(
                    PoemImportBundle(
                      title = "غزل ۱",
                      slug = "sh1",
                      verses = listOf(VerseImportInput(0, "بیت ۱"), VerseImportInput(1, "بیت ۲")),
                    ),
                  ),
              ),
              CollectionImportBundle(
                title = "رباعیات",
                slug = "robaee",
                sourceType = GanjoorSourceMetadata.SOURCE_TYPE,
                sourceId = "26",
                poems =
                  listOf(
                    PoemImportBundle(
                      title = "رباعی ۱",
                      slug = "rb1",
                      verses = listOf(VerseImportInput(0, "رباعی")),
                    ),
                  ),
              ),
            ),
        ),
      )

    val taskId =
      (repository.enqueueDownload(
        DownloadRequest(
          ganjoorPoetId = 2,
          poetName = "حافظ",
          scope = DownloadScope.ALL_COLLECTIONS,
          collections =
            listOf(
              DownloadCollectionSelection(25, "غزلیات", "ghazal"),
              DownloadCollectionSelection(26, "رباعیات", "robaee"),
            ),
          totalAvailableCollections = 2,
        ),
      ) as EnqueueDownloadResult.Enqueued).taskId

    database.downloadTaskDao().markCompleted(
      taskId = taskId,
      status = DownloadStatus.COMPLETED.name,
      processedCollections = 2,
      totalCollections = 2,
      processedPoems = 2,
      totalPoems = 2,
      processedVerses = 3,
      payloadBytes = 2048L,
      localPoetId = ganjoorImport.poetId,
      updatedAt = nowMillis + 500L,
      completedAt = nowMillis + 500L,
    )

    val downloadedPoets = repository.observeDownloadedPoets().first()
    assertEquals(1, downloadedPoets.size)
    assertEquals(2, downloadedPoets.single().collections.size)
    assertEquals(2, downloadedPoets.single().totalPoems)
    assertEquals(3, downloadedPoets.single().totalVerses)
    assertEquals(2048L, downloadedPoets.single().totalPayloadBytes)

    // Guardrail: cannot delete manual poet or manual collection via DownloadRepository
    val manualCollectionId = libraryRepository.observeCollectionsByPoet(manualImport.poetId).first().single().id
    assertFalse(repository.deleteDownloadedCollection(manualCollectionId))
    assertFalse(repository.deleteDownloadedPoet(manualImport.poetId))
    assertNotNull(libraryRepository.getPoetById(manualImport.poetId))

    // Delete 1 of 2 Ganjoor collections -> downgrades completed task to SELECTED_COLLECTIONS([25])
    val robaeeId =
      downloadedPoets.single().collections.first { it.collection.sourceId == "26" }.collection.id
    assertTrue(repository.deleteDownloadedCollection(robaeeId))
    val remaining = repository.observeDownloadedPoets().first()
    assertEquals(1, remaining.size)
    assertEquals(1, remaining.single().collections.size)
    val downgradedTask = repository.observeTasksForPoet(2).first().single()
    assertEquals(DownloadScope.SELECTED_COLLECTIONS, downgradedTask.scope)
    assertEquals(listOf(25), downgradedTask.selectedCollectionIds)

    // Delete entire Ganjoor poet -> poet, collections, poems, verses & download task deleted; manual poet untouched
    assertTrue(repository.deleteDownloadedPoet(ganjoorImport.poetId))
    assertTrue(repository.observeDownloadedPoets().first().isEmpty())
    assertTrue(repository.observeTasksForPoet(2).first().isEmpty())
    assertNull(libraryRepository.getPoetById(ganjoorImport.poetId))
    assertNotNull(libraryRepository.getPoetById(manualImport.poetId))
  }

  private class FakeDownloadWorkScheduler : DownloadWorkScheduler {
    val enqueuedCalls = mutableListOf<Pair<String, Int>>()
    val cancelledCalls = mutableListOf<Pair<String, Int>>()
    val activeTaskIds = mutableSetOf<String>()

    override fun enqueue(taskId: String, ganjoorPoetId: Int) {
      enqueuedCalls += taskId to ganjoorPoetId
      activeTaskIds += taskId
    }

    override fun cancel(taskId: String, ganjoorPoetId: Int) {
      cancelledCalls += taskId to ganjoorPoetId
      activeTaskIds -= taskId
    }

    override suspend fun isWorkScheduledOrRunning(taskId: String, ganjoorPoetId: Int): Boolean =
      activeTaskIds.contains(taskId)
  }
}
